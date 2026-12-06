# Contributing to Nico

Thanks for considering a contribution. Nico is small and opinionated; a few notes will keep your PR moving.

## Fork & pull request flow

1. Fork the repo on GitHub.
2. Clone your fork and create a branch off `main`:
   ```bash
   git clone git@github.com:<your-username>/nico.git
   cd nico
   git checkout -b my-change
   ```
3. Make your change. Run a debug build locally to confirm it compiles:
   ```bash
   cd android
   ./gradlew assembleDebug
   ./gradlew :app:testDebugUnitTest
   ```
4. Commit with a clear message describing **why**, not just **what**. Push to your fork.
5. Open a PR against `main`. Link any related issue. Describe what you changed, how you tested it, and any caveats.

GitHub Actions runs `assembleDebug` and the unit tests on every PR. Get those green before requesting review.

## Adding a new tool

The router is a fine-tuned model that has memorised Nico's tool set, so a new tool means new training data and a retrained router, not just new code. `search_maps` (commit `46d622f`) is a complete example.

1. **Declare it** in `finetune/tools.json`, the single source of truth for tool names and arguments. Keep arguments to spans copied from the utterance or small enums; do arithmetic in code, not in the model.
2. **Write training templates** for it in every language under `finetune/gen/locales/` (`en`, `es`, `pt`, `fr`, `de`, `it`), and any slot values it needs. Every 5th template and slot value is held out for eval automatically.
3. **Implement it** as a method in a class under `android/app/src/main/kotlin/com/nico/assistant/data/tool/`. It returns the sentence Nico says, from `strings.xml` in all six languages. Never throw: return a spoken sentence on failure.
4. **Wire it** into the `handlers` map in `ToolDispatcher.kt`. `ToolDispatcherTest` fails if the dispatcher and `tools.json` drift apart.
5. **Retrain, export and evaluate** the router from `finetune/` (`gen/build.py`, `train.py`, `export.sh`, `eval.py`). `eval.py` scores the exported `.litertlm` exactly as the phone runs it and enforces per-language gates.
6. **Declare any permission** in `AndroidManifest.xml` and request it at runtime when needed.

Do not add a tool whose only effect is opening a chooser the user must then drive.

## Code style

- **Kotlin**, official Kotlin style. No reformatting just-because; only touch lines you have a reason to touch.
- **Compose** for any UI. No XML layouts for new screens (`res/layout/` only contains the system-assistant overlay shell).
- **Hilt** for DI. New singletons go through `@Inject` constructors and are scoped at `SingletonComponent` unless they are explicitly per-ViewModel.
- **Timber** for logging. No `println`, no `Log.d` directly.
- **No comments that restate the code.** Comments should explain *why* a non-obvious decision was made, not what the code does. Match the existing tone in `RouterModel.kt` for reference.
- **No new dependencies** without justification in the PR description. Nico's dependency list is intentionally small.

## Reporting bugs

File issues on GitHub. Useful bug reports include:

- **Phone model** (e.g. "Samsung Galaxy S22").
- **Android version** (Settings → About phone → Android version).
- **Nico version** (read `versionName` from the app, or from `app/build.gradle.kts`).
- **Steps to reproduce.** What did you say or type? What happened? What did you expect?
- **Logcat** if relevant: `adb logcat -d | grep -iE "nico|router|litert|SpeechToText" > nico.log` and attach.
- **Whether the models finished downloading** (Settings shows the model status).

For security-relevant issues, please open a private security advisory on GitHub instead of a public issue.

## License

By contributing you agree that your contribution is licensed under GPL-3.0-or-later (the project's license).
