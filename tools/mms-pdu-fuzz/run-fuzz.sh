#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
WORK_DIR="${MMS_FUZZ_WORK_DIR:-$ROOT_DIR/build/mms-pdu-fuzz}"
DOWNLOAD_DIR="$WORK_DIR/downloads"
PARSER_CLASSES="$WORK_DIR/parser-classes"
TARGET_CLASSES="$WORK_DIR/target-classes"
ARTIFACT_DIR="${MMS_FUZZ_ARTIFACT_DIR:-$ROOT_DIR/artifacts/mms-pdu-fuzz}"
CORPUS_DIR="$ARTIFACT_DIR/corpus"

JAZZER_VERSION="0.30.0"
JAZZER_ARCHIVE="jazzer-linux-x86-64.tar.gz"
JAZZER_SHA256="6eeaf0026d75599b07527d93b576593ce847cfca8b337a579971a5a9cdf792d0"
ANDROID_ALL_VERSION="14-robolectric-10818077"
ANDROID_ALL_JAR="android-all-$ANDROID_ALL_VERSION.jar"
ANDROID_ALL_SHA256="6be2218c6a53fe3c57bc22ebdc723edcb7270a8a6f187545708aa5c0ed813977"

mkdir -p "$DOWNLOAD_DIR"
rm -rf "$PARSER_CLASSES" "$TARGET_CLASSES" "$ARTIFACT_DIR"
mkdir -p "$PARSER_CLASSES" "$TARGET_CLASSES" "$CORPUS_DIR"

case "$(uname -s):$(uname -m)" in
  Linux:x86_64) ;;
  *) echo "This prototype currently supports Linux x86_64 only." >&2; exit 2 ;;
esac

ANDROID_ALL_PATH="$DOWNLOAD_DIR/$ANDROID_ALL_JAR"
JAZZER_PATH="$DOWNLOAD_DIR/$JAZZER_ARCHIVE"

curl --fail --location --retry 3 --silent --show-error \
  "https://repo.maven.apache.org/maven2/org/robolectric/android-all/$ANDROID_ALL_VERSION/$ANDROID_ALL_JAR" \
  --output "$ANDROID_ALL_PATH"
echo "$ANDROID_ALL_SHA256  $ANDROID_ALL_PATH" | sha256sum --check

curl --fail --location --retry 3 --silent --show-error \
  "https://github.com/CodeIntelligenceTesting/jazzer/releases/download/v$JAZZER_VERSION/$JAZZER_ARCHIVE" \
  --output "$JAZZER_PATH"
echo "$JAZZER_SHA256  $JAZZER_PATH" | sha256sum --check

JAZZER_DIR="$DOWNLOAD_DIR/jazzer"
rm -rf "$JAZZER_DIR"
mkdir -p "$JAZZER_DIR"
tar -xzf "$JAZZER_PATH" -C "$JAZZER_DIR"
JAZZER_BIN="$(find "$JAZZER_DIR" -type f -name jazzer -perm -u+x -print -quit)"
if [[ -z "$JAZZER_BIN" ]]; then
  echo "Pinned Jazzer archive did not contain an executable jazzer binary." >&2
  exit 3
fi

# Compile the module's actual source files; no parser copy, shim, mockable
# android.jar, or test-only replacement classes are used.
find "$ROOT_DIR/core/mms-pdu/src/main/java" -type f -name '*.java' -print0 \
  | xargs -0 javac --release 17 -cp "$ANDROID_ALL_PATH" -d "$PARSER_CLASSES"

javac --release 17 -cp "$PARSER_CLASSES:$ANDROID_ALL_PATH" \
  -d "$TARGET_CLASSES" \
  "$ROOT_DIR/tools/mms-pdu-fuzz/src/com/eblueman/smscenter/mms/pdu/fuzz/MmsPduFuzzTarget.java"

test -f "$PARSER_CLASSES/com/eblueman/smscenter/mms/pdu/MmsPduParser.class"
test -f "$PARSER_CLASSES/com/eblueman/smscenter/mms/pdu/PduParser.class"
test -f "$TARGET_CLASSES/com/eblueman/smscenter/mms/pdu/fuzz/MmsPduFuzzTarget.class"

for seed in "$ROOT_DIR"/tools/mms-pdu-fuzz/corpus/*.hex; do
  [[ -f "$seed" ]] || continue
  name="$(basename "$seed" .hex)"
  python3 - "$seed" "$CORPUS_DIR/$name" <<'PY'
import pathlib
import sys
source = pathlib.Path(sys.argv[1]).read_text(encoding="ascii")
pathlib.Path(sys.argv[2]).write_bytes(bytes.fromhex(source))
PY
done

RUNS="${MMS_FUZZ_RUNS:-10000}"
MAX_LEN="${MMS_FUZZ_MAX_LEN:-1048576}"
TIMEOUT_SECONDS="${MMS_FUZZ_TIMEOUT_SECONDS:-10}"
RSS_LIMIT_MB="${MMS_FUZZ_RSS_LIMIT_MB:-2048}"

"$JAZZER_BIN" \
  --cp="$TARGET_CLASSES:$PARSER_CLASSES:$ANDROID_ALL_PATH" \
  --target_class=com.eblueman.smscenter.mms.pdu.fuzz.MmsPduFuzzTarget \
  --instrumentation_includes=com.eblueman.smscenter.mms.pdu.** \
  --coverage_report="$ARTIFACT_DIR/coverage.txt" \
  --jvm_args=-Xmx1024m \
  -max_len="$MAX_LEN" \
  -timeout="$TIMEOUT_SECONDS" \
  -rss_limit_mb="$RSS_LIMIT_MB" \
  -runs="$RUNS" \
  -print_final_stats=1 \
  -artifact_prefix="$ARTIFACT_DIR/" \
  "$CORPUS_DIR"
