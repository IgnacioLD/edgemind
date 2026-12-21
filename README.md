<div align="center">

# Nico

**An on-device voice assistant for Android.**

Speech recognition, request routing and the spoken reply run on the phone.<br>
No accounts and no telemetry.

![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)
![Languages](https://img.shields.io/badge/languages-EN%20%C2%B7%20ES%20%C2%B7%20PT%20%C2%B7%20FR%20%C2%B7%20DE%20%C2%B7%20IT-informational)
![License](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)

</div>

---

## How it works

Type or hold the mic in the app, use the system assist gesture, or say "Nico" (opt-in wake word). Requests can be in any of six languages; Nico replies in the one you spoke.

```mermaid
flowchart LR
    A([You speak]) --> B[Parakeet TDT v3<br/><sub>speech-to-text</sub>]
    B --> C[FunctionGemma 270M<br/><sub>fine-tuned router</sub>]
    C -->|one tool call| D[Tool<br/><sub>timer, music, calendar...</sub>]
    D -->|sentence to say| E[Supertonic 3<br/><sub>text-to-speech</sub>]
    E --> F([Nico replies])
```

| Stage | Model | Runs on |
|---|---|---|
| **Hear** | [Parakeet TDT v3](https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8), int8, one model for all six languages | sherpa-onnx, CPU |
| **Understand** | [FunctionGemma 270M](https://huggingface.co/google/functiongemma-270m-it), fine-tuned on Nico's tools in [`finetune/`](finetune) | LiteRT-LM, CPU |
| **Speak** | [Supertonic 3](https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11), int8, one model with ten voices for all six languages; a [Piper](https://github.com/rhasspy/piper) voice and the platform TTS as fallbacks | sherpa-onnx, CPU |

The router turns each utterance into one tool call and never writes prose. The sentence you hear is written by the tool, from the app's translated strings. A request the router doesn't map to a tool goes to the Wikipedia lookup (when enabled).

## What it can do

| | |
|---|---|
| **Time** | Set or cancel a timer or an alarm, say the time or date |
| **Reminders** | Remind you of something after a delay or at a time of day, today, tomorrow or on a weekday. Stored as a calendar event with an alert, so the calendar app shows the notification |
| **Calendar** | Read or create events for today, tomorrow or a weekday name (no other dates yet) |
| **Music** | Play or search a song, artist or album; pause, resume, next, previous; say what's playing on the phone (needs notification access), or, when nothing is, recognise the song playing around you (Shazam, opt-out) |
| **Phone** | Set or nudge the media volume, flashlight, do not disturb, battery level, open an installed app by name, read your latest notifications aloud |
| **Contacts** | Say a contact's phone number, call a contact, or write a text message to one (it opens in the messaging app; you tap send) |
| **Weather** | Now, today, tomorrow or a weekday, where you are (approximate location) or in a named place, from Open-Meteo |
| **Sums** | Add, subtract, multiply, divide, percentages and square roots, worked out in code from what you said |
| **Maps** | Open a place search in the maps app |
| **Questions** | Read the first two sentences of the best-matching Wikipedia article. It is a lookup, not a general question answerer |
| **Notes** | Read a note aloud or append to one, in an Obsidian vault at `/sdcard/Obsidian` (opt-in) |

Nico registers as a `VoiceInteractionService`, so it can be set as the default assistant: the assist gesture opens its overlay, which listens, answers, and listens again briefly for up to three more requests. If a request leaves out something a tool needs ("set an alarm", "text Ana"), Nico asks for it ("At what time?", "What should it say?"). A request that comes within two minutes of the previous one is routed with it as context, so "and tomorrow?" after "what do I have today" or "what's the weather", or "call her" after looking up a number, work. That one previous request is all the memory there is.

### Accuracy

The current router (`multi-v6`) does not yet pass its own eval gates (`finetune/eval.py`: right tool >= 97%, right call >= 92%, an action fired on a non-tool request <= 1%). On held-out transcribed speech it picks the right tool 91-96% of the time depending on the language and gets the whole call right 84-93% of the time, but fires an action on up to 6.5% of requests that should have gone to the web answer (Italian and Portuguese are the worst). On human-written MASSIVE requests it picks the right tool 91-96% of the time; most misses are music requests sent to the web answer. Requests that depend on the previous one are right 63-100% of the time depending on the kind and the language. Expect some misheard or misrouted requests.

## Privacy

- **Audio and transcripts stay on the phone.** Speech-to-text, routing and speech synthesis run locally.
- **No analytics, crash SDKs or accounts.** The dependency list in [`android/app/build.gradle.kts`](android/app/build.gradle.kts) is AndroidX, Compose, Hilt, kotlinx, Room, DataStore, Timber (logcat only), LiteRT-LM, LiteRT and sherpa-onnx.
- **Outbound requests:**
  - **Model downloads** on first launch, from pinned Hugging Face commits, each verified against its size and SHA-256 ([`models.manifest`](android/app/src/main/assets/models.manifest), [`ModelDownloader.kt`](android/app/src/main/kotlin/com/nico/assistant/data/local/ModelDownloader.kt)).
  - **Wikipedia** for requests that match no tool, and **Open-Meteo** for the weather, while "Internet answers" is on (the default). Wikipedia gets the request text; Open-Meteo gets the named place, or the phone's approximate coordinates.
  - **Shazam**, only when you ask what song is playing and the phone itself is not playing it, while "Recognise songs" is on (the default). Nico listens for up to 10 seconds and sends an audio fingerprint (spectral peaks, computed on the phone, as [SongRec](https://github.com/marin-m/SongRec) does), never the audio. Shazam's API is unofficial and may stop working.
- **GPL-3.0-or-later.**

## Requirements

| | |
|---|---|
| **Tested on** | Samsung Galaxy S22 (8 GB RAM) |
| **Android** | 8.0+ (API 26), `arm64-v8a` only |
| **Storage** | ~1.2 GB: Parakeet (~670 MB), router (~290 MB), Supertonic (~145 MB), one Piper voice (~63 MB) |

## Building

```bash
cd android
./gradlew assembleDebug
./gradlew test
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Requires **JDK 21**; JDK 25 breaks the build. If Gradle picks the wrong one, use Android Studio's:

```bash
export JAVA_HOME=/Applications/Android\ Studio.app/Contents/jbr/Contents/Home
```

> [!IMPORTANT]
> **The router model is not downloadable yet.** Parakeet and the voices download from inside the app, but the fine-tuned router has no public URL. Build it with [`finetune/`](finetune) (train, `export.sh`, `eval.py`), open the app once so it creates its folders, then push it:
> ```bash
> adb push finetune/out/<run>/model.litertlm \
>   /sdcard/Android/data/com.nico.assistant/files/models/nico-router.litertlm
> ```

## Repository

```
android/    the app: single Gradle module, package com.nico.assistant
finetune/   the router: tool list, six-language data generator, training, export, eval
wakeword/   work in progress: a dedicated "Nico" wake word model
```

## Known limitations

- **The wake word costs battery.** It keeps the microphone open and the CPU awake. Measured on a Galaxy S22 with the screen off: about +1% battery per hour just for the open microphone, and up to about +3% per hour with people talking nearby, because every utterance is transcribed. It's off by default. A small dedicated wake word model ([`wakeword/`](wakeword)) is in progress to try to reduce this.
- **Memory is one request deep.** Only the previous request, and only within two minutes, is used as context.
- **Obsidian needs `MANAGE_EXTERNAL_STORAGE`**, fine for sideloaded builds but a blocker for the Play Store.

## Contributing

See [`CONTRIBUTING.md`](CONTRIBUTING.md).

## License

GPL-3.0-or-later. See [`LICENSE`](LICENSE). The song fingerprinting is ported from [SongRec](https://github.com/marin-m/SongRec) (GPL-3.0). The models are downloaded at runtime under their own licenses; the Supertonic 3 weights, for instance, are OpenRAIL-M.
