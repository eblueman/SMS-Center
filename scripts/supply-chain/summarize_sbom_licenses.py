#!/usr/bin/env python3
"""Create a reviewable license inventory from a CycloneDX JSON SBOM.

This is report-only: unknown or missing license metadata is surfaced and never
silently treated as an approved license.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any


def license_values(component: dict[str, Any]) -> list[str]:
    values: list[str] = []
    for entry in component.get("licenses") or []:
        if not isinstance(entry, dict):
            continue
        if isinstance(entry.get("expression"), str):
            values.append(entry["expression"])
            continue
        license_data = entry.get("license")
        if isinstance(license_data, dict):
            identifier = license_data.get("id")
            name = license_data.get("name")
            url = license_data.get("url")
            rendered = identifier or name or url
            if rendered:
                values.append(str(rendered))
    return sorted(set(values))


def components_from_bom(bom: dict[str, Any]) -> list[dict[str, Any]]:
    """Return the metadata root and actual SBOM components, not metadata.tools."""
    found: list[dict[str, Any]] = []

    root = bom.get("metadata", {}).get("component")
    if isinstance(root, dict):
        found.append(root)

    def visit_component(component: Any) -> None:
        if not isinstance(component, dict):
            return
        if isinstance(component.get("type"), str) and (
            "name" in component or "purl" in component
        ):
            found.append(component)
        for child in component.get("components") or []:
            visit_component(child)

    for component in bom.get("components") or []:
        visit_component(component)

    unique: dict[tuple[str, str, str], dict[str, Any]] = {}
    for component in found:
        key = (
            str(component.get("purl") or ""),
            str(component.get("name") or ""),
            str(component.get("version") or ""),
        )
        unique[key] = component
    return list(unique.values())


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--bom", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()

    if not args.bom.is_file():
        raise SystemExit(f"SBOM not found: {args.bom}")

    bom = json.loads(args.bom.read_text(encoding="utf-8"))
    if bom.get("bomFormat") != "CycloneDX":
        raise SystemExit("Input is not a CycloneDX SBOM")
    if not isinstance(bom.get("components"), list):
        raise SystemExit("CycloneDX SBOM has no components array")

    rows: list[dict[str, Any]] = []
    unknown: list[dict[str, Any]] = []
    for component in components_from_bom(bom):
        row = {
            "type": component.get("type"),
            "group": component.get("group"),
            "name": component.get("name"),
            "version": component.get("version"),
            "purl": component.get("purl"),
            "licenses": license_values(component),
        }
        rows.append(row)
        if not row["licenses"]:
            unknown.append(row)

    rows.sort(key=lambda row: (str(row["name"]), str(row["version"]), str(row["purl"])))
    report = {
        "bom_file": str(args.bom),
        "component_count": len(rows),
        "components_without_license_metadata_count": len(unknown),
        "components": rows,
        "components_without_license_metadata": unknown,
        "policy": "report-only; no license is implicitly approved",
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    print(
        f"SBOM components: {len(rows)}; components without license metadata: "
        f"{len(unknown)}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
