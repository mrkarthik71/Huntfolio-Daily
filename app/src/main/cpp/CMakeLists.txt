# Apex on-device AI: llama.cpp (pinned submodule) plus a small JNI bridge. CPU only, arm64.
cmake_minimum_required(VERSION 3.22.1)
project(apex_llm C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Only the library: no tools, servers, tests, network or common helpers.
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_CPU_KLEIDIAI OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
# Phones that can run a model (6 GB+ RAM) have ARMv8.2 dot-product and fp16; the app checks the CPU before loading.
if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+fp16" CACHE STRING "" FORCE)
endif()

add_subdirectory(llama.cpp build-llama)

add_library(apex_llm SHARED apex_llm.cpp)
target_include_directories(apex_llm PRIVATE llama.cpp/include llama.cpp/ggml/include)
target_compile_options(apex_llm PRIVATE -Wno-deprecated-declarations)
target_link_libraries(apex_llm llama android log)
