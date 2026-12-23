#!/usr/bin/env bash
# Every check, in one command. Needs Rust, a JDK and ANDROID_HOME.
set -euo pipefail
cd "$(dirname "$0")"
python3 scripts/site.py
cd core
cargo fmt --all --check
cargo clippy --locked --all-targets -- -D warnings
cargo test --locked --quiet
cd ../android
./gradlew --quiet lintDebug testDebugUnitTest assembleDebug assembleRelease bundleRelease
cd ..
for f in android/app/build/outputs/apk/release/*.apk android/app/build/outputs/bundle/release/*.aab; do
  python3 scripts/check_apk.py "$f"
done
echo "All checks passed."
