#!/usr/bin/env bash
# Generates the Chaty baseline profile (cold start plus the auth journey) and tells you
# where it landed.
#
# Why this is a script and not a CI job: a baseline profile is a property of a particular
# build of the app, generated once by running that build on a device and then committed. It
# is not something to regenerate on every run, and a shared CI emulator with a software
# renderer produces a profile whose shape is right but whose timing is nobody's phone.
#
# Usage:
#   bash ci/generate-baseline-profile.sh            # uses the attached device/emulator
#   SERIAL=emulator-5554 bash ci/generate-baseline-profile.sh
#
# Then:
#   cp <printed path> app/src/main/baseline-prof.txt
#   git add app/src/main/baseline-prof.txt
# and measure cold start before and after (audit metric M1). Commit the profile only with
# that measurement next to it, so the file stops being a hand-written guess.
#
# Requires: one device or emulator on API 28 or newer, and adb on PATH. Below API 33 the
# generator needs a rooted device, so an emulator with a writable system image is the normal
# path; a physical phone on API 33+ works unrooted.
set -uo pipefail
cd "$(dirname "$0")/.."

if ! command -v adb >/dev/null 2>&1; then
  echo "adb not found on PATH; install Android platform-tools first" >&2
  exit 1
fi

if [ -n "${SERIAL:-}" ]; then
  export ANDROID_SERIAL="$SERIAL"
fi

if ! adb devices | grep -qE '[[:space:]]device$'; then
  echo "no device or emulator attached (adb devices shows none)" >&2
  exit 1
fi

echo "generating baseline profile on:"
adb devices | grep -E '[[:space:]]device$'

bash ci/gradle-retry.sh --no-daemon :app:generateReleaseBaselineProfile || exit $?

echo
echo "candidate profile files:"
found=0
for candidate in \
  app/src/release/generated/baselineProfiles/baseline-prof.txt \
  app/build/outputs/baselineProfiles/baseline-prof.txt \
  app/src/main/generated/baselineProfiles/baseline-prof.txt
do
  if [ -f "$candidate" ]; then
    echo "  $candidate ($(wc -l < "$candidate") lines)"
    found=1
  fi
done
if [ "$found" -eq 0 ]; then
  echo "  none found in the usual locations; search app/ for baseline-prof.txt" >&2
fi
echo
echo "next: copy the generated file over app/src/main/baseline-prof.txt, rebuild, and"
echo "record cold start before and after. Do not commit it without that measurement."
