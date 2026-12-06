#!/usr/bin/env bash
set -euo pipefail

# Capture exact resolved dependency paths for the tool configurations implicated
# by Issue #66. This is diagnostic evidence only: it does not change versions,
# force substitutions, or suppress OSV findings.
output_dir="${1:-build/reports/supply-chain/dependency-attribution}"
mkdir -p "$output_dir"

targets=(
  ":core:data|kspDebugKotlinProcessorClasspath"
  ":core:data|kspReleaseKotlinProcessorClasspath"
  ":core:data|_agp_internal_debug_kspClasspath"
  ":core:data|_agp_internal_release_kspClasspath"
  ":core:data|androidLintTool"
  ":app|androidLintTool"
  ":core:mms-pdu|androidLintTool"
  ":core:domain|androidLintTool"
)

for target in "${targets[@]}"; do
  project="${target%%|*}"
  configuration="${target#*|}"
  safe_project="${project#:}"
  safe_project="${safe_project//:/_}"
  report="$output_dir/${safe_project}__${configuration}.txt"

  printf 'Resolving %s / %s\n' "$project" "$configuration"
  {
    printf 'Project: %s\nConfiguration: %s\n\n' "$project" "$configuration"
    ./gradlew --no-daemon --console=plain "${project}:dependencies" \
      --configuration "$configuration"
  } > "$report" 2>&1
done

# Produce a compact index of all affected coordinates while preserving the
# complete dependency trees above as the primary evidence.
grep -n -E \
  'com\\.google\\.guava:guava|org\\.apache\\.commons:commons-lang3|org\\.apache\\.httpcomponents:httpclient|org\\.bouncycastle:(bcpkix-jdk18on|bcprov-jdk18on)|org\\.jdom:jdom2|org\\.bitbucket\\.b_c:jose4j' \
  "$output_dir"/*.txt > "$output_dir/affected-coordinates.txt" || true

printf 'Dependency attribution reports written to %s\n' "$output_dir"
