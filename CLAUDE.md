# CLAUDE.md

Guidance for agents working in this repo. Keep it accurate: it has drifted badly twice already
(it described a Gemma 4 E2B conversation long after that was replaced).

## What this project is

Nico is an on-device voice assistant for Android. A request is typed, held-to-talk in the app, said
through the system assist gesture, or said after "Nico" (opt-in wake word). Three local models
handle it: Parakeet TDT v3 (speech-to-text) → a fine-tuned FunctionGemma 270M router (one tool call
per utterance) → Supertonic 3 (speech). Six languages: en, es, pt, fr, de, it. Outbound network:
model downloads; Wikipedia (`answer_web`) and Open-Meteo (`get_weather`) while "Internet answers" is
on; Shazam (`now_playing`, a fingerprint, not audio) while "Recognise songs" is on.

## Repository layout

- `android/` - the app. Single Gradle module (`:app`), package `com.nico.assistant`.
- `finetune/` - the router: `tools.json` (source of truth for tools), `gen/` (six-language data
  generator), `train.py`, `export.sh` (to `.litertlm`), `eval.py` (scores the exported bundle the
  way the phone runs it, with per-language gates).
- `wakeword/` - in progress: a microWakeWord model for "Nico" (data and vendored repos gitignored).

## Commands

From `android/`:

```bash
./gradlew assembleDebug
./gradlew test
./gradlew :app:testDebugUnitTest --tests "com.nico.assistant.data.local.SilenceTrackerTest"
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat | grep -iE "nico|router|SpeechToText|WakeWord|TOOL "
```

Toolchain: **JDK 21** (JDK 25 breaks the build), Kotlin 2.4.0, AGP 8.7.3, Gradle 8.9, compileSdk 35,
targetSdk 34, minSdk 26, `arm64-v8a` only. Hilt uses `kapt`.

## Architecture

Three layers under `app/src/main/kotlin/com/nico/assistant/`: `domain/` (pure Kotlin), `data/`
(`local/` models, audio, TTS, downloads; `tool/`; `repository/`), `presentation/` (Compose + MVVM,
onboarding, voice services), `di/`.

A turn: `ChatViewModel` / `NicoVoiceInteractionSession` / `WakeWordService` →
`ModelRepositoryImpl.runInference` (transcribes audio with `SpeechToText`, strips a leading "Nico",
sets the reply language with `AppLanguage.follow`) → `RouterModel.generate` → `ToolDispatcher.run`
→ the tool's sentence → `AndroidTtsEngine` (`PiperVoice`: Supertonic, else Piper, else platform TTS).

## Router (`data/local/RouterModel.kt`)

- LiteRT-LM on **CPU only**: 270M bundles emit `<pad>` on the GPU backend.
- A fresh `Conversation` per utterance, greedy sampling. The only memory: a request within 2 min of
  the previous one is sent as `previous\nnew` (`routerInput`); the data teaches both following it and
  ignoring an unrelated line. Routed alone first, again with the previous line only when needed
  (`needsContext`). A call may omit required args; `ToolDispatcher` then asks (`ask_*`).
- The prompt carries **no tool declarations**: the fine-tune memorised the tool set, which keeps a
  request near 50 tokens. The developer text must match training exactly (`routerInstruction`,
  `finetune/train.py` `render`), or accuracy collapses.
- Anything that is not a call goes to `answer_web` with the raw utterance; `calculate` also gets the
  raw utterance (`Calculator.kt` does the sum), never model output.
- `generationLock` serializes turns across chat, overlay, wake word and benchmark.
- Current bundle `multi-v6` fails the `eval.py` gates: on transcribed speech tool 91-96%, call
  84-93%, false actions up to 6.5% (it, pt); on MASSIVE tool 91-96%, mostly play_music sent to
  answer_web. Logs in `finetune/runs/eval6-*.log`. The STT labels copy arguments verbatim from the
  transcript (`stt_pass.recase`); lowercase labels made it garble names ("José" -> "joé").

## Voice (`presentation/voice/`, `data/local/`)

- `SpeechToText`: Parakeet through sherpa-onnx, one model for all languages, 4 threads.
- Overlay (`NicoVoiceInteractionSession`): first turn plus up to 3 follow-ups, closes on silence.
- `WakeWordService`: foreground mic service. Energy gate → Silero VAD → `SpeechSegmenter` →
  Parakeet on the first 3 s → `wakeCommand`. Holds a partial wake lock while enabled.
  **Battery** (Galaxy S22, screen off, 30 min runs): Nico stopped 77.5 mAh; microphone open with the
  wake lock but no models 94.4 mAh (~+1%/h, the floor any always-on listener pays); full wake word
  131 mAh (~+3%/h), but that run had people talking and a Bluetooth spike, so the models' share is
  somewhere between ~0 and ~2%/h depending on how much speech is around. The CPU never suspends and
  Parakeet transcribes nearby conversations. Off by default.
- Supertonic (`PiperVoice`): sentence by sentence, the next one synthesized while one plays; 4 steps
  by default, 5 with "more natural voice". It reads characters, so `spokenNumbers` spells digits,
  times, decimals and signs in the reply language first.
- `AndroidTtsEngine` initializes lazily; init failure or a 5 s timeout marks TTS unavailable and
  releases waiters. Never make a caller hang on TTS.

## Tools

Adding one means data + retraining, not just code: `finetune/tools.json`, templates in every
`finetune/gen/locales/*.py`, a method in `data/tool/`, an entry in `ToolDispatcher.handlers`, strings
in all six `values*/strings.xml`, then rebuild data, train, export, eval. `ToolDispatcherTest` fails
if the dispatcher and `tools.json` drift. See `CONTRIBUTING.md`. Do not add a tool whose only effect
is opening a chooser the user must then drive.

## Models on the phone

- Downloaded by the app: Parakeet, Supertonic and the Piper voice for the app language, from pinned Hugging Face
  commits in `assets/models.manifest`, verified by size and SHA-256, written as `.part` and renamed.
- **The router has no public URL**: push `finetune/out/<run>/model.litertlm` to
  `/sdcard/Android/data/com.nico.assistant/files/models/nico-router.litertlm`. Open the app first so
  it creates `models/` itself: a directory made by `adb shell mkdir` belongs to the shell user and the
  downloader then fails with EACCES. Presence is `exists()`, so the app will try to load a router that
  is still being pushed; restart the app after the push.

## Measuring battery

Wireless adb (not USB-powered) on the device, then `dumpsys batterystats --reset`, screen off,
wait 30 min, `dumpsys batterystats`: compare "Computed drain" and per-UID lines against a control run
with the app force-stopped. Bluetooth wearables add noise; keep conditions identical across runs.

## Known sharp edges

- Room conversation history is persisted but never read back by the UI.
- Obsidian access needs `MANAGE_EXTERNAL_STORAGE` (sideload only; blocks Play). SAF would fix it.

## Testing

JVM unit tests in `app/src/test/`. No Robolectric; Android-bound classes are mocked. Extract pure
logic that deserves tests (see `SilenceTracker`, `SpeechSegmenter`, `RouterCall`). CI
(`.github/workflows/build.yml`) builds debug, runs unit tests and uploads the APK.
