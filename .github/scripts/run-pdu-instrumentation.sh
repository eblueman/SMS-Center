#!/usr/bin/env bash
set -Eeuo pipefail

# android-emulator-runner executes its "script" input as one shell command.
# Keep this orchestration in a checked-in script so multiline control flow is
# interpreted by Bash rather than split into separate /bin/sh invocations.

mkdir -p artifacts
capture_failure_diagnostics() {
  local status=$?
  if (( status != 0 )); then
    adb logcat -d -b all > artifacts/emulator-logcat.txt 2>&1 || true
    adb shell dumpsys package > artifacts/package-manager-dumpsys.txt 2>&1 || true
    adb shell getprop > artifacts/emulator-getprop.txt 2>&1 || true
  fi
}
trap capture_failure_diagnostics EXIT

for attempt in {1..120}; do
  booted="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  package_service="$(adb shell service check package 2>/dev/null || true)"
  if [[ "$booted" == "1" ]] && grep -q "found" <<<"$package_service"; then
    break
  fi
  sleep 5
done

booted="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
package_service="$(adb shell service check package 2>/dev/null || true)"
[[ "$booted" == "1" ]] || { echo "Android emulator did not finish booting" >&2; exit 1; }
grep -q "found" <<<"$package_service" || { echo "Android Package Manager service is unavailable" >&2; exit 1; }
adb shell cmd package list packages >/dev/null

./gradlew --no-daemon :app:connectedDebugAndroidTest :core:mms-pdu:connectedDebugAndroidTest

# Persist the non-gating ART collection benchmark measurements in the CI artifact.
# The benchmark uses synthetic objects only; capture only its dedicated Logcat tag.
adb logcat -d -s PduStorageBenchmark:I > artifacts/pdu-storage-benchmark-logcat.txt 2>&1 || true

python3 - <<'PY'
import glob
import sys
import xml.etree.ElementTree as ET

def verify(module, pattern):
    paths = glob.glob(pattern, recursive=True)
    tests = failures = errors = 0
    for path in paths:
        try:
            root = ET.parse(path).getroot()
        except (ET.ParseError, OSError):
            continue
        tests += int(root.attrib.get("tests", "0"))
        failures += int(root.attrib.get("failures", "0"))
        errors += int(root.attrib.get("errors", "0"))
    if tests < 1:
        sys.exit(f"{module}: zero instrumentation tests executed")
    if failures or errors:
        sys.exit(f"{module}: {failures} failures and {errors} errors")
    print(f"{module}: {tests} instrumentation tests executed; no failures")

verify("app", "app/build/outputs/androidTest-results/connected/**/*.xml")
verify("core:mms-pdu", "core/mms-pdu/build/outputs/androidTest-results/connected/**/*.xml")
PY
