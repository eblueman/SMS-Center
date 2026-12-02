#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
PROJECT_DIR="$ROOT_DIR/tools/mms-pdu-fuzz"
ARTIFACT_DIR="${MMS_FUZZ_ARTIFACT_DIR:-$ROOT_DIR/artifacts/mms-pdu-fuzz}"
CONFIG_DIR="$PROJECT_DIR/build/generated/junit-config"

RUNS="${MMS_FUZZ_RUNS:-10000}"
MAX_LEN="${MMS_FUZZ_MAX_LEN:-1048576}"
TIMEOUT_SECONDS="${MMS_FUZZ_TIMEOUT_SECONDS:-10}"
RSS_LIMIT_MB="${MMS_FUZZ_RSS_LIMIT_MB:-2048}"
MAX_DURATION="${MMS_FUZZ_MAX_DURATION:-10m}"

rm -rf "$ARTIFACT_DIR" "$CONFIG_DIR"
mkdir -p "$ARTIFACT_DIR/corpus" "$CONFIG_DIR"

# Jazzer's JUnit 5 integration reads these values from junit-platform.properties.
# The first corpus directory is writable by libFuzzer; the test setup adds valid
# synthetic Notification-Ind and Retrieve-Conf fixtures before fuzzing begins.
cat > "$CONFIG_DIR/junit-platform.properties" <<EOF
jazzer.max_executions=$RUNS
jazzer.max_duration=$MAX_DURATION
jazzer.internal.basedir=$ARTIFACT_DIR
jazzer.internal.arg.0=jazzer
jazzer.internal.arg.1=$ARTIFACT_DIR/corpus
jazzer.internal.arg.2=-max_len=$MAX_LEN
jazzer.internal.arg.3=-timeout=$TIMEOUT_SECONDS
jazzer.internal.arg.4=-rss_limit_mb=$RSS_LIMIT_MB
jazzer.internal.arg.5=-print_final_stats=1
jazzer.instrumentation_includes=com.eblueman.smscenter.mms.pdu.**
jazzer.instrumentation_excludes=com.eblueman.smscenter.mms.pdu.MmsPduFuzzTest,com.eblueman.smscenter.mms.pdu.HexCorpusArgumentsProvider
jazzer.coverage_report=$ARTIFACT_DIR/coverage.txt
jazzer.coverage_dump=$ARTIFACT_DIR/coverage.exec
EOF

cd "$ROOT_DIR"
JAZZER_FUZZ=1 MMS_FUZZ_ARTIFACT_DIR="$ARTIFACT_DIR" \
  ./gradlew --no-daemon -p "$PROJECT_DIR" test

if [[ ! -s "$ARTIFACT_DIR/coverage.txt" ]]; then
  echo "Jazzer did not produce a coverage report." >&2
  exit 4
fi

if ! grep -q "PduParser.java" "$ARTIFACT_DIR/coverage.txt"; then
  echo "Coverage report does not include PduParser.java." >&2
  exit 5
fi

python3 - "$ARTIFACT_DIR/coverage.txt" <<'PY'
import re
import sys
from pathlib import Path

report = Path(sys.argv[1]).read_text(encoding="utf-8")
sections = report.split("Line coverage:")
if len(sections) != 2:
    raise SystemExit("Coverage report is missing branch or line coverage sections")

branch_section, line_section = sections
for source in ("MmsPduParser.java", "PduParser.java"):
    for label, section in (("branch", branch_section), ("line", line_section)):
        match = re.search(
            rf"^{re.escape(source)}: (\d+)/(\d+) \(([\d.]+)%\)$",
            section,
            re.MULTILINE,
        )
        if not match:
            raise SystemExit(f"Coverage report has no {label} coverage for {source}")
        covered, total = int(match.group(1)), int(match.group(2))
        if total == 0 or covered == 0:
            raise SystemExit(f"{source} has no measured {label} coverage ({covered}/{total})")
        print(f"{source} {label} coverage: {covered}/{total} ({match.group(3)}%)")
PY
