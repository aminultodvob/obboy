#!/usr/bin/env bash
# Every check, in one command. Needs Rust, a JDK and ANDROID_HOME.
set -euo pipefail
cd "$(dirname "$0")/core"
cargo fmt --all --check
cargo clippy --locked --all-targets -- -D warnings
cargo test --locked --quiet
cd ../android
./gradlew --quiet lintDebug testDebugUnitTest assembleDebug assembleRelease
cd ..
python3 scripts/check_apk.py android/app/build/outputs/apk/release/app-release-unsigned.apk
echo "All checks passed."
