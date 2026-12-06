#!/usr/bin/env python3
"""Fail CI if Issue #66 advisories remain or dependency lock coverage is incomplete."""

from __future__ import annotations

import json
import os
from pathlib import Path
import sys

ROOT = Path(".")
OSV_RUNTIME = ROOT / "supply-chain-output/osv-runtime-results.json"
OSV_FULL = ROOT / "supply-chain-output/osv-full-results.json"
ROOT_PROJECT_LOCKFILE = ROOT / "gradle.lockfile"
BUILDSCRIPT_LOCKFILE = ROOT / "buildscript-gradle.lockfile"
MODULE_LOCKFILES = (
    "app/gradle.lockfile",
    "core/data/gradle.lockfile",
    "core/domain/gradle.lockfile",
    "core/mms-pdu/gradle.lockfile",
    "core/mms-pdu-host-jvm/gradle.lockfile",
)
TRACKED_ADVISORIES = {
    "GHSA-xxph-c9ww-hj94",  # Guava
    "GHSA-j288-q9x7-2f5v",  # Commons Lang
    "GHSA-7r82-7xv7-xcpj",  # Apache HttpClient
    "GHSA-wg6q-6289-32hp",  # Bouncy Castle bcpkix
    "GHSA-9pwp-9qqc-pr26",  # Bouncy Castle bcprov
    "GHSA-qp49-qgx5-5m26",  # Bouncy Castle bcprov
    "GHSA-2363-cqg2-863c",  # JDOM2
    "GHSA-3677-xxcr-wjqv",  # jose4j
}


def lock_entries(path: Path) -> list[str]:
    if not path.is_file() or path.stat().st_size == 0:
        raise SystemExit(f"Missing or empty Gradle lockfile: {path}")
    lines = path.read_text(encoding="utf-8").splitlines()
    return [
        line.strip()
        for line in lines
        if line.strip()
        and not line.lstrip().startswith("#")
        and not line.lstrip().startswith("empty=")
        and "=" in line
    ]


def read_advisories(path: Path, scope: str) -> set[str]:
    outcome = os.environ.get(f"OSV_{scope.upper()}_OUTCOME")
    if outcome != "success":
        raise SystemExit(f"OSV-Scanner {scope} step did not succeed: {outcome!r}")
    if not path.is_file() or path.stat().st_size == 0:
        raise SystemExit(f"Missing or empty OSV result: {path}")
    data = json.loads(path.read_text(encoding="utf-8"))
    results = data.get("results")
    if not isinstance(results, list):
        raise SystemExit(f"OSV result has no results array: {path}")

    found: set[str] = set()
    for result in results:
        for package in result.get("packages", []):
            for vulnerability in package.get("vulnerabilities", []):
                advisory_id = vulnerability.get("id")
                if isinstance(advisory_id, str):
                    found.add(advisory_id)
    return found


def main() -> int:
    # The root project's CycloneDX configuration is intentionally empty; the
    # root script/plugin classpath has a separate Gradle lockfile.
    root_entries = lock_entries(ROOT_PROJECT_LOCKFILE)
    if not root_entries:
        root_lines = ROOT_PROJECT_LOCKFILE.read_text(encoding="utf-8").splitlines()
        if not any(line.strip().startswith("empty=") for line in root_lines):
            raise SystemExit(
                "Root gradle.lockfile has neither dependency entries nor an explicit empty configuration"
            )

    module_counts: dict[str, int] = {}
    for relative in MODULE_LOCKFILES:
        entries = lock_entries(ROOT / relative)
        if not entries:
            raise SystemExit(f"Module lockfile has no resolved dependency entries: {relative}")
        module_counts[relative] = len(entries)

    buildscript_entries = lock_entries(BUILDSCRIPT_LOCKFILE)
    if not buildscript_entries:
        raise SystemExit(
            "Root buildscript-gradle.lockfile has no resolved classpath entries; "
            "root buildscript/plugin dependencies are not locked"
        )

    runtime_advisories = read_advisories(OSV_RUNTIME, "runtime")
    full_advisories = read_advisories(OSV_FULL, "full")

    if runtime_advisories:
        raise SystemExit(
            "Runtime SBOM has OSV advisories: " + ", ".join(sorted(runtime_advisories))
        )

    remaining = TRACKED_ADVISORIES & full_advisories
    if remaining:
        raise SystemExit(
            "Issue #66 advisories remain in the full scan: " + ", ".join(sorted(remaining))
        )

    print(
        "Issue #66 validation passed: root buildscript lock contains "
        f"{len(buildscript_entries)} entries; five module lockfiles contain "
        f"{sum(module_counts.values())} entries; root project lock explicitly "
        "records its empty CycloneDX configuration; both OSV scans succeeded, "
        "runtime has no advisories, and all eight tracked advisories are absent "
        "from the full scan."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
