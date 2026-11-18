# CLAUDE.md

Guidance for agents working in this repo. Keep it accurate: it drifted badly once already.

## What this project is

Vela is a private, on-device Google Assistant alternative for Android. The user triggers the
assistant (push-to-talk in the app, or the system assist gesture), speaks, and Gemma 4 E2B running
locally either answers or calls a tool (timer, alarm, calendar, contacts, music, flashlight,
volume, app launch, web search, Obsidian notes). No cloud, no telemetry, one outbound request ever
(the model download).

The app is fully implemented. There is no "Phase 0 stub" any more; do not re-add one.

## Repository layout

- `android/` — the entire app. Single Gradle module (`:app`), package `com.vela.assistant`.

## Commands

From `android/`:

```bash
./gradlew assembleDebug
./gradlew test
./gradlew :app:testDebugUnitTest --tests "com.vela.assistant.data.local.SilenceTrackerTest"
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat | grep -iE "vela|gemma|litert"
```

Toolchain: **JDK 21**, Kotlin 2.2.21, AGP 8.7.3, Gradle 8.9, compileSdk 35, targetSdk 34,
minSdk 26, `arm64-v8a` only. Hilt uses `kapt`. If the host's `JAVA_HOME` points at a non-21 JDK,
point it at Android Studio's bundled JBR. JDK 25 breaks this build.

## Architecture

Clean-ish three layers under `app/src/main/kotlin/com/vela/assistant/`:

- `domain/` — pure Kotlin: models, repository interfaces, use cases.
- `data/` — `local/` (inference, audio, TTS, model files, Room), `repository/`, `tool/`, `system/`.
  Hilt-injected.
- `presentation/` — Compose + MVVM (`ChatScreen`/`ChatViewModel`), onboarding, voice services.
- `di/` — `DatabaseModule`, `RepositoryModule`, `ToolModule`.

A text/voice turn flows: `ChatViewModel` or `VelaVoiceInteractionSession` →
`ModelRepository.runInference` → `Gemma4ModelWrapper.generate` → LiteRT-LM `Conversation` (which
executes registered tools automatically) → streaming results back to the UI/TTS.

## Inference (`data/local/Gemma4ModelWrapper.kt`)

- `litertlm-android:0.16.1` + `litert:2.1.4`. Backend cascade GPU → CPU, chosen once at engine
  init. NPU was investigated and dropped (`docs/NPU_INVESTIGATION.md`).
- One `Engine` and one **persistent** `Conversation` live for the process lifetime. Rebuilding the
  conversation re-prefills the system prompt + tool schemas, which costs minutes on CPU. Keep it.
- `generationLock` serializes whole turns across the chat screen, voice overlay and benchmark.
  Never call `sendMessageAsync` without it.
- Time grounding is a per-turn `[Now: day=N month=N ...]` prefix, not part of the system prompt
  (so the cached prefix stays stable and the model can copy day/month integers literally).
- Audio is raw 16 kHz mono PCM 16-bit LE; it is wrapped in a WAV header before being sent because
  the runtime sniffs by header.
- The conversation auto-resets every 20 successful turns. Gemma 4 E2B's KV cache degrades into
  one-token nonsense after enough context; the reset keeps the engine warm and only rebuilds
  dialogue. `resetConversation()` does the same on demand.
- Cancellation is special: `cancel()` aborts the native decode and cancellation keeps the
  conversation. Other failures drop it.
- `MAX_TOKENS = 4096` is the prompt + tool schemas + reply budget. Adding many tools or long
  attachments can trip "Input token ids are too long"; raise it deliberately.

## Voice (`presentation/voice/`)

- `VelaVoiceInteractionService` is a marker; `VelaVoiceInteractionSession` is the overlay
  (`res/layout/voice_overlay.xml`). `StubRecognitionService` exists only because the
  voice-interaction XML requires one - Gemma ingests audio directly, no separate STT.
- The session loops: listen → answer → reopen the mic briefly for a follow-up (up to 4 turns).
  Silence after a reply closes it. First turn speaks an "OK" ack; follow-ups use a chime.
- `AudioRecorder.recordUntilStop` returns `Recording(pcm, speechMs)`. VAD is RMS-based
  (`SilenceTracker`); `speechMs == 0` means the user said nothing, not that the buffer is empty.
- `AndroidTtsEngine` initializes lazily. Init failure or a 5 s timeout marks TTS unavailable and
  releases waiting coroutines; every await has a 60 s ceiling. Never make a caller hang on TTS.

## Tools

Add `@Tool`/`@ToolParam` functions on a class in `data/tool/`, then add its `tool(...)` provider to
the core list in `di/ToolModule.kt` (Obsidian is a separate provider, opt-in via `ToolPreferences`). LiteRT-LM reflects over the annotations. Tool results are short
status strings (`ok: ...`, `matches: 1`); the system prompt tells the model to always follow a tool
call with a natural-language reply. Do not add a tool whose only effect is opening a chooser the
user must then drive.

## Model download

`ModelFileManager` points at `litert-community/gemma-4-E2B-it-litert-lm` on HuggingFace
(`gemma-4-E2B-it.litertlm`, ~2.5 GB). `ModelDownloader` streams it into the app's external files
dir with HTTP Range resume; a `.ok` sentinel marks completion. The sentinel is the only integrity
check today - there is no checksum, so a corrupted file fails at `Engine.initialize()`.

## Known sharp edges

- **Room conversation history is write-only.** `ChatViewModel` creates a conversation and persists
  messages, but never reads them back; the chat UI starts empty every launch. Either wire it up or
  delete it.
- UI strings are hardcoded English (only the suggestion chips live in `strings.xml`), while the
  model replies in the user's language. Adding a language means adding `values-xx` and replacing
  literals.
- Obsidian note access needs `MANAGE_EXTERNAL_STORAGE` (sideload only; blocks Play). SAF would be
  the portable fix.
- App icon is a placeholder (`@android:drawable/ic_dialog_info`).

## Testing

JVM unit tests live in `app/src/test/`. There is no Robolectric; Android-bound classes are mocked.
Pure logic that deserves tests should be extracted (see `SilenceTracker`). CI
(`.github/workflows/build.yml`) builds debug, runs unit tests and uploads the APK.
