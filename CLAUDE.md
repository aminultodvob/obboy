# Obboy (অব্যয়) keyboard

A Bangla + English keyboard for Android and iOS. Full requirements: @docs/SPEC.md

## Structure
- `core/` Rust. All typing logic: layouts, Avro parser, suggestions, learning. No UI, no network.
- `android/` Kotlin. An InputMethodService plus the settings app.
- `ios/` Swift. A keyboard extension plus the settings app.
- `data/` word lists and the scripts that build them.
- `testdata/` golden files. `docs/` SPEC, PROGRESS, DECISIONS, LICENSES.

## Rules that must never break
1. No typed text leaves the phone. The Android app does not declare the INTERNET permission. The iOS keyboard works fully with Full Access off.
2. Never learn from, suggest in, or log password, OTP and incognito fields. Never write typed text to any log, even in debug builds.
3. Typing logic lives only in `core/`. Do not reimplement a rule in Kotlin or Swift.
4. Nothing blocks the main thread between touch and character. Suggestions run off it and stale results are dropped.
5. `testdata/golden_avro_strict.tsv` is the law for strict mode. Never edit a row to make a test pass. If a row looks wrong, stop and ask me.
6. Never hard-code rows of `golden_casual.tsv` into the engine or dictionary. It measures the engine.
7. No GPL or LGPL code or data. Before adding any dependency, word list, font, sound or icon, write its source and licence in `docs/LICENSES.md`.
8. Do not include Bijoy or UniBijoy. Do not copy Ridmik's or Avro's names, logos, art or themes.

## How to work
- Do only the phase I gave you. Good ideas for later go in `docs/PROGRESS.md` under "Later".
- Write the failing test first for anything in `core/`.
- Check platform facts (API levels, store rules, extension limits) in official docs before relying on them. Your memory may be old.
- For any UI change: run it, take a screenshot, look at it, fix what is wrong, then show me.
- "Done" means you ran the check and show me its output. If you could not run something, say so plainly.
- If the same fix fails twice, stop, explain what you know, and give me two options.
- Commit after each working step with a clear message. Never commit signing keys.
- At the end of a phase, update `docs/PROGRESS.md` (done, not done, how to test) and `docs/DECISIONS.md` (choice, reason).
- Explain trade-offs to me in plain language.

## Commands
Needs Rust with the targets `aarch64-linux-android armv7-linux-androideabi x86_64-linux-android`, JDK 21, `ANDROID_HOME` with NDK 28.2.13676358.

| What | Command |
|---|---|
| **Every check** | `./check.sh` |
| Build core | `cd core && cargo build --release` |
| Test core | `cd core && cargo test` |
| Bench core | `cd core && cargo run --release --example bench` |
| Measure suggestions | `cd core && cargo run --release --example measure -- ../android/app/src/main/assets/bn.dict ../testdata/golden_casual.tsv show` |
| Count letter pairs again (after a new word file) | `cd core && cargo run --release --example tables -- BN.dict EN.dict engine/src/pairs.bin` |
| Try typing in a terminal | `cd core && cargo run --bin obboy-type` (add `probhat` or `english`) |
| Build Android (builds the core too) | `cd android && ./gradlew assembleDebug` |
| Install on a phone | `cd android && ./gradlew installDebug` |
| Android tests and screenshots, no phone (`android/app/build/shots`) | `cd android && ./gradlew testDebugUnitTest` |
| Android tests on a phone or emulator | `./scripts/phone_test.sh` |
| Build for Google Play, signed (see `docs/store/RELEASE.md`) | `cd android && OBBOY_SIGNING=/outside/signing.properties ./gradlew bundleRelease` |
| Build iOS, iOS tests | not started, needs a Mac |
