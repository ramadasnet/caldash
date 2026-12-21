#!/usr/bin/env bash
# Runs the Android screenshot tests (app/src/androidTest) on the emulator that
# reactivecircus/android-emulator-runner booted. Run from android/.
# SCREEN_SIZE (WIDTHxHEIGHT, optional) overrides the display size, so the
# screenshots get an aspect ratio Google Play accepts.
set -euo pipefail

# Keeps the device log for the failure report, whatever happens below.
trap 'adb logcat -d > app/build/outputs/logcat.txt 2>/dev/null || true' EXIT

# The demo puts today's events at fixed hours. At 16:00 some are over and one
# is still ahead. google_apis images allow root, which setting the clock needs.
if adb root && adb wait-for-device && adb shell settings put global auto_time 0 &&
  adb shell date "$(date +%m%d)1600$(date +%Y).00"; then
  echo "Emulator clock: $(adb shell date)"
else
  echo "::warning::Could not set the emulator clock; screenshots use the current time."
fi

if [ -n "${SCREEN_SIZE:-}" ]; then
  adb shell wm size "$SCREEN_SIZE"
fi
# No "Viewing full screen" hint over the full-screen dashboard.
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell wm size

./gradlew :app:connectedDebugAndroidTest
