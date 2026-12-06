#!/usr/bin/env python3
"""Fail CI if the known Issue #66 advisories remain in the full OSV scan."""

from __future__ import annotations

import json
from pathlib import Path
import sys

ROOT = Path(".")
OSV_RUNTIME = ROOT / "supply-chain-output/osv-runtime-results.json"
OSV_FULL = ROOT / "supply-chain-output/osv-full-results.json"
EXPECTED_LOCKFILES = (
    "gradle.lockfile",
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


def read_advisories(path: Path) -> set[str]:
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
    missing = [
        str(ROOT / lockfile)
        for lockfile in EXPECTED_LOCKFILES
        if not (ROOT / lockfile).is_file() or (ROOT / lockfile).stat().st_size == 0
    ]
    if missing:
        raise SystemExit("Missing or empty generated Gradle lockfiles: " + ", ".join(missing))

    runtime_advisories = read_advisories(OSV_RUNTIME)
    full_advisories = read_advisories(OSV_FULL)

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
        "Issue #66 validation passed: six generated lockfiles are present, "
        "runtime scan is clean, and all eight tracked advisories are absent "
        "from the full OSV scan."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
