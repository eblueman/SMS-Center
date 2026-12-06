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

# The SBOM also includes build/plugin classpaths that are not exposed through
# androidLintTool or KSP configurations. Capture Gradle buildscript dependency
# trees separately so every OSV finding can be traced to its owning plugin.
build_environment_projects=("" ":app" ":core:data" ":core:mms-pdu")
for project in "${build_environment_projects[@]}"; do
  safe_project="${project#:}"
  safe_project="${safe_project//:/_}"
  safe_project="${safe_project:-root}"
  report="$output_dir/${safe_project}__buildEnvironment.txt"
  task="${project:+$project:}buildEnvironment"

  printf 'Resolving build environment for %s\n' "${project:-root}"
  {
    printf 'Project: %s\nConfiguration: buildEnvironment\n\n' "${project:-root}"
    ./gradlew --no-daemon --console=plain "$task"
  } > "$report" 2>&1
done

# Produce a compact index of all affected coordinates while preserving the
# complete dependency trees above as the primary evidence.
grep -n -E \
  'com[.]google[.]guava:guava|org[.]apache[.]commons:commons-lang3|org[.]apache[.]httpcomponents:httpclient|org[.]bouncycastle:(bcpkix-jdk18on|bcprov-jdk18on)|org[.]jdom:jdom2|org[.]bitbucket[.]b_c:jose4j' \
  "$output_dir"/*.txt > "$output_dir/affected-coordinates.txt" || true

printf 'Dependency attribution reports written to %s\n' "$output_dir"
