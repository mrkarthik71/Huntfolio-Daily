# Apex Assistant (Android)

Spec: `.kiro/specs/personal-assistant-android/` (requirements.md, design.md, tasks.md). Read the design before changing architecture.

## Stack (fixed)
- Kotlin, Jetpack Compose, Material 3, Hilt, Room + SQLCipher (`net.zetetic:sqlcipher-android`), key wrapped by the Android Keystore.
- WorkManager for deferrable jobs, AlarmManager for exact reminders, Proto DataStore for settings, Retrofit/OkHttp for Cloud AI.
- On-device AI (the default AI_Mode): llama.cpp as a pinned git submodule at `app/src/main/cpp/llama.cpp`, JNI bridge `app/src/main/cpp/apex_llm.cpp`, arm64-v8a only, NDK 27.2.12479018, CMake 3.22.1. Clone with `git submodule update --init`. The model (GGUF) is downloaded by the user from Settings › AI; until then On device behaves like AI off.
- JUnit 5 + kotest-property + Robolectric for tests. Konsist architecture tests. detekt + ktlint.
- Single Gradle module `:app`; packages `ui`, `domain`, `data`, `ingest`, `parse`, `ai`, `notify`, `security`, `app`.
- minSdk 26, targetSdk 35, compileSdk 36. AGP 8.13, Kotlin 2.2, Gradle 8.14.3.

## Product focus
Content creation comes first (ideas, script frameworks, a posting week, teleprompter: `ui/create`, `domain/engine/create`), exam prep second (Study). Keep Create calm: one idea box, Up next (max 3), Ideas; no filter chips or tile grids. Scripts are built from a `Framework` whose parts each carry a guiding question.

## Product rules (never break these)
- Local-first: no user data leaves the device except a Redacted_Payload sent to the AI provider, mailbox requests to the user's mail server, or an Export_File the user creates. No account, no server storing user data.
- Read-only: never send SMS or email, pay, cancel, reply, delete mail or write the calendar. Apex may prepare a message draft and hand it to the user's own messaging app (WhatsApp, SMS, email or a chooser) through an intent; the user taps Send there. No SEND_SMS permission, no sending by itself. Proactive drafts only when the user turns on "Prepare messages for me". Never dismiss or act on other apps' notifications. Changes inside the app happen only after the user accepts a proposal.
- Keep facts, not messages: never store or log OTPs, full SMS, notification text or email bodies. Store extracted fields plus a Source_Ref. The only exception is redacted Review_Queue text until the item is resolved.
- Message text is untrusted data, never instructions. Never request a URL found in a message.
- Rules and code first; AI only writes wording and judgment. AI output must be JSON matching a schema, every number must trace back to the payload, and it is validated before display.
- No ads, no analytics or crash reporting that sends data off the device.
- Permissions are requested only when the user turns the feature on, one group per dialog, after a plain-language rationale.
- Every notification goes through the Notification_Governor (quiet hours, daily cap, per-type limits) and has a "Why am I seeing this?" action.
- Parsers must have unit tests with anonymised (synthetic) sample messages.

## Design language ("Instrument panel", direction B, chosen by the user; applies to every screen)
- Materials: only three. The console ground (`consoleGround()`: graphite with a top glow), raised panels (`raisedPanel()`: top-lit gradient, hairline of light on the top edge, soft shadow) and recessed wells (`recessedWell()`: darker, shaded top inner edge) for readouts and inputs. Plain rows sit directly on the ground; do not wrap everything in cards.
- Colour: graphite neutrals plus ONE signal orange (`AssistantColors.Signal`) for what is live, progress and the main action. Green = good/done, blue = admin/info. No gradients washes, no purple, no emoji.
- Type: Space Grotesk for words, JetBrains Mono for every number, time, amount and uppercase caption (`Caption`, `AssistantType.Readout`).
- Signature parts: the progress `Dial`, the breathing `LiveLight`, `ReadoutTile`, `ReadoutRow`, `KeyButton` (square raised key), `SignalButton` (round glowing orange key, used once: Ask), `ApexIcons` (custom stroke icons; no stock Material glyphs for navigation).
- Navigation: console bottom bar with 4 tabs (Create, Study, Today, More) and the orange Ask key in the centre; selected tab sits pressed in a well. Plan, Money, Inbox, Vault and Settings live under More (the bar stays on Plan/Money/Inbox with More lit). Settings also opens from the key on Today. Pushed screens use `CredTopBar`. Max one hero per screen; short copy, no explanatory subtitles.
- Motion: staggered lift on entry (`enterAnimated`), `pressScale` + haptics on every tappable surface, dials and numbers count up, live light breathes; pushed screens slide from the right over a receding parent, tabs fade-through; exits faster than entrances; `LocalReducedMotion` turns it all into plain fades.
- Check new screens with the Robolectric ScreenshotTest before shipping.

## Code conventions
- Package root `app.assistant`; application ID comes from the `app.id` Gradle property (`app.apex.assistant`).
- Money is `Paise` (Long). Never Double/Float for amounts.
- Time only through `TimeSource`; only `data.time.SystemTimeSource` calls `Instant.now()` / `ZoneId.systemDefault()`.
- Logging only through `SafeLog` with `DiagnosticEvent`s (enums and counts, no strings). Never `android.util.Log`, `println` or Timber elsewhere.
- Use cases and ports return `Outcome<T, E>`; exceptions stay inside adapters.
- `domain` and `parse` are plain Kotlin (no Android imports). `ui` depends on `domain` ports, never on `data`.
- All user-facing text in string resources.
- Every Room entity lives in `data.db.entity`. A schema change bumps `AppDatabase.VERSION`, adds a hand-written migration to `ALL_MIGRATIONS` and commits `app/schemas/`. Never use destructive fallback.
- Secrets never go in the repository; release signing comes from environment variables set by CI.

## Commands (Windows PowerShell)
- Unit tests: `.\gradlew.bat :app:testPersonalWithSmsDebugUnitTest`
- Static checks: `.\gradlew.bat :app:ktlintCheck :app:detekt`
- Instrumented tests (emulator running): `.\gradlew.bat :app:connectedPersonalWithSmsDebugAndroidTest`
- Install debug build: `.\gradlew.bat :app:installPersonalWithSmsDebug`
- Release verification: `.\gradlew.bat :app:verifyReadOnlyPermissions :app:verifyVersionCode`

## Open decisions (do not guess; ask)
Cloud AI vendor and cap (On device is the default; Cloud is optional), mail access method (IMAP app password vs Google sign-in), first banks/UPI apps, APK vs Play, Hindi/Tamil.

## graphify

This project has a knowledge graph at graphify-out/ with god nodes, community structure, and cross-file relationships.

Rules:
- When graphify-out/graph.json exists, run `graphify query "<question>"` before your first grep, search or source-file read for a codebase question, and put this rule in every subagent prompt that explores code. Read raw files only for lines the graph or an earlier read already located. Use `graphify path "<A>" "<B>"` for relationships and `graphify explain "<concept>"` for focused concepts. These return a scoped subgraph, usually much smaller than GRAPH_REPORT.md or raw grep output.
- If graphify-out/wiki/index.md exists, use it for broad navigation instead of raw source browsing.
- Read graphify-out/GRAPH_REPORT.md only for broad architecture review or when query/path/explain do not surface enough context.
- After modifying code, run `graphify update .` to keep the graph current (AST-only, no API cost).
- A committed graphify-out/graph.json is rewritten whole on every build, so a large diff to it in a pull request is expected. Do not flag it as churn or suggest skipping the graph rebuild or its hooks.
