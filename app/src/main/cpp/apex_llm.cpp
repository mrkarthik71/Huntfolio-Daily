// Apex on-device AI bridge: load a GGUF model, answer one prompt, unload. CPU only.
// Text in and out is plain UTF-8 bytes; nothing is logged.
#include <jni.h>
#include <atomic>
#include <mutex>
#include <string>
#include <vector>
#include "llama.h"

namespace {

// llama.cpp's JSON grammar: every answer Apex asks for is one JSON object.
const char *JSON_GRAMMAR = R"GBNF(
root   ::= object
value  ::= object | array | string | number | ("true" | "false" | "null") ws
object ::= "{" ws ( string ":" ws value ("," ws string ":" ws value)* )? "}" ws
array  ::= "[" ws ( value ("," ws value)* )? "]" ws
string ::= "\"" ( [^"\\\x7F\x00-\x1F] | "\\" (["\\bfnrt] | "u" [0-9a-fA-F]{4}) )* "\"" ws
number ::= ("-"? ([0-9] | [1-9] [0-9]{0,15})) ("." [0-9]+)? ([eE] [-+]? [0-9] [1-9]{0,15})? ws
ws ::= | " " | "\n" [ \t]{0,20}
)GBNF";

struct Engine {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
};

std::mutex g_mutex;
std::atomic<bool> g_cancel{false};
bool g_backend = false;

std::string str(JNIEnv *env, jbyteArray bytes) {
    jsize n = env->GetArrayLength(bytes);
    std::string s(static_cast<size_t>(n), '\0');
    env->GetByteArrayRegion(bytes, 0, n, reinterpret_cast<jbyte *>(&s[0]));
    return s;
}

jbyteArray bytes(JNIEnv *env, const std::string &s) {
    jbyteArray out = env->NewByteArray(static_cast<jsize>(s.size()));
    env->SetByteArrayRegion(out, 0, static_cast<jsize>(s.size()), reinterpret_cast<const jbyte *>(s.data()));
    return out;
}

void fail(JNIEnv *env, const char *why) {
    jclass ex = env->FindClass("java/lang/IllegalStateException");
    env->ThrowNew(ex, why);
}

// Feeds tokens [from, to) at positions starting at pos; logits only for the very last token.
bool feed(llama_context *ctx, const std::vector<llama_token> &tokens, size_t from, size_t to, llama_pos pos, bool lastHasLogits) {
    const size_t chunk = llama_n_batch(ctx);
    for (size_t i = from; i < to; i += chunk) {
        llama_batch_ext *b = llama_batch_ext_init(ctx);
        const size_t end = std::min(to, i + chunk);
        for (size_t j = i; j < end; ++j) {
            const int32_t idx = llama_batch_ext_add_token(b, 0, tokens[j]);
            if (idx < 0) { llama_batch_ext_free(b); return false; }
            const llama_pos p = pos + static_cast<llama_pos>(j - from);
            llama_batch_ext_set_pos(b, idx, &p);
            if (lastHasLogits && j == to - 1) llama_batch_ext_set_output_logits(b, idx, true);
        }
        const int32_t rc = llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, b);
        llama_batch_ext_free(b);
        if (rc != 0) return false;
    }
    return true;
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_app_assistant_ai_ondevice_LlamaNative_load(JNIEnv *env, jobject, jbyteArray jpath, jint nCtx, jint nThreads) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_backend) {
        llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr);  // keep model text out of logcat
        llama_backend_init();
        g_backend = true;
    }
    const std::string path = str(env, jpath);
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    llama_model *model = llama_model_load_from_file(path.c_str(), mp);
    if (!model) return 0;
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = static_cast<uint32_t>(nCtx);
    cp.n_batch = 512;
    cp.n_ubatch = 512;
    cp.n_threads = nThreads;
    cp.n_threads_batch = nThreads;
    llama_context *ctx = llama_init_from_model(model, cp);
    if (!ctx) {
        llama_model_free(model);
        return 0;
    }
    return reinterpret_cast<jlong>(new Engine{model, ctx});
}

extern "C" JNIEXPORT void JNICALL
Java_app_assistant_ai_ondevice_LlamaNative_unload(JNIEnv *, jobject, jlong handle) {
    std::lock_guard<std::mutex> lock(g_mutex);
    auto *e = reinterpret_cast<Engine *>(handle);
    if (!e) return;
    llama_free(e->ctx);
    llama_model_free(e->model);
    delete e;
}

extern "C" JNIEXPORT void JNICALL
Java_app_assistant_ai_ondevice_LlamaNative_cancel(JNIEnv *, jobject) {
    g_cancel = true;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_app_assistant_ai_ondevice_LlamaNative_generate(JNIEnv *env, jobject, jlong handle, jbyteArray jsystem, jbyteArray juser, jint maxTokens, jboolean json) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_cancel = false;
    auto *e = reinterpret_cast<Engine *>(handle);
    if (!e) { fail(env, "no model"); return nullptr; }
    const llama_vocab *vocab = llama_model_get_vocab(e->model);

    // The model's own chat template (Qwen, Llama and Gemma ship one).
    const std::string system = str(env, jsystem);
    const std::string user = str(env, juser);
    llama_chat_message msgs[2] = {{"system", system.c_str()}, {"user", user.c_str()}};
    const char *tmpl = llama_model_chat_template(e->model, nullptr);
    std::vector<char> buf(system.size() * 2 + user.size() * 2 + 512);
    int32_t n = llama_chat_apply_template(tmpl, msgs, 2, true, buf.data(), static_cast<int32_t>(buf.size()));
    if (n > static_cast<int32_t>(buf.size())) {
        buf.resize(static_cast<size_t>(n));
        n = llama_chat_apply_template(tmpl, msgs, 2, true, buf.data(), static_cast<int32_t>(buf.size()));
    }
    if (n < 0) { fail(env, "chat template"); return nullptr; }
    const std::string prompt(buf.data(), static_cast<size_t>(n));

    const int32_t nTok = -llama_tokenize(vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()), nullptr, 0, true, true);
    std::vector<llama_token> tokens(static_cast<size_t>(nTok));
    if (llama_tokenize(vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()), tokens.data(), nTok, true, true) < 0) {
        fail(env, "tokenize");
        return nullptr;
    }
    const uint32_t nCtx = llama_n_ctx(e->ctx);
    if (tokens.size() + static_cast<size_t>(maxTokens) > nCtx) { fail(env, "prompt too long"); return nullptr; }

    llama_memory_clear(llama_get_memory(e->ctx), true);
    if (!feed(e->ctx, tokens, 0, tokens.size(), 0, true)) { fail(env, "decode prompt"); return nullptr; }

    llama_sampler *chain = llama_sampler_chain_init(llama_sampler_chain_default_params());
    if (json) llama_sampler_chain_add(chain, llama_sampler_init_grammar(vocab, JSON_GRAMMAR, "root"));
    llama_sampler_chain_add(chain, llama_sampler_init_top_p(0.9f, 1));
    llama_sampler_chain_add(chain, llama_sampler_init_temp(0.2f));
    llama_sampler_chain_add(chain, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    std::string out;
    llama_pos pos = static_cast<llama_pos>(tokens.size());
    char piece[256];
    for (int i = 0; i < maxTokens && !g_cancel; ++i) {
        const llama_token t = llama_sampler_sample(chain, e->ctx, -1);
        if (llama_vocab_is_eog(vocab, t)) break;
        const int32_t len = llama_token_to_piece(vocab, t, piece, sizeof(piece), 0, false);
        if (len > 0) out.append(piece, static_cast<size_t>(len));
        std::vector<llama_token> one{t};
        if (!feed(e->ctx, one, 0, 1, pos++, true)) break;
    }
    llama_sampler_free(chain);
    if (g_cancel) { fail(env, "cancelled"); return nullptr; }
    return bytes(env, out);
}
