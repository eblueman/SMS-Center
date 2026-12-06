#!/usr/bin/env python3
"""Validate CycloneDX graph integrity and enforce scope-specific SBOM boundaries."""
from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--bom", required=True, type=Path)
    parser.add_argument("--scope", choices=("runtime", "full"), required=True)
    args = parser.parse_args()

    if not args.bom.is_file():
        raise SystemExit(f"SBOM not found: {args.bom}")
    bom = json.loads(args.bom.read_text(encoding="utf-8"))
    if bom.get("bomFormat") != "CycloneDX":
        raise SystemExit("Input is not a CycloneDX SBOM")

    metadata_component = bom.get("metadata", {}).get("component")
    if not isinstance(metadata_component, dict):
        raise SystemExit("SBOM metadata.component is missing")
    root_ref = metadata_component.get("bom-ref")
    if not isinstance(root_ref, str) or not root_ref:
        raise SystemExit("SBOM metadata.component.bom-ref is missing")
    if metadata_component.get("version") in (None, "", "unspecified"):
        raise SystemExit("SBOM root component has no concrete project version")
    if metadata_component.get("group") in (None, ""):
        raise SystemExit("SBOM root component has no project group")

    components = bom.get("components")
    dependency_nodes = bom.get("dependencies")
    if not isinstance(components, list) or not isinstance(dependency_nodes, list):
        raise SystemExit("SBOM components/dependencies arrays are missing")

    component_refs: set[str] = set()
    for component in components:
        if not isinstance(component, dict):
            raise SystemExit("SBOM contains a non-object component")
        ref = component.get("bom-ref")
        if not isinstance(ref, str) or not ref:
            raise SystemExit(f"Component has no bom-ref: {component.get('name')}")
        if ref in component_refs:
            raise SystemExit(f"Duplicate component bom-ref: {ref}")
        component_refs.add(ref)

    dependency_map: dict[str, list[str]] = {}
    for node in dependency_nodes:
        if not isinstance(node, dict):
            raise SystemExit("SBOM contains a non-object dependency node")
        ref = node.get("ref")
        targets = node.get("dependsOn", [])
        if not isinstance(ref, str) or not ref:
            raise SystemExit("Dependency node has no ref")
        if ref in dependency_map:
            raise SystemExit(f"Duplicate dependency node: {ref}")
        if not isinstance(targets, list) or not all(isinstance(item, str) for item in targets):
            raise SystemExit(f"Invalid dependsOn list for {ref}")
        dependency_map[ref] = targets

    if root_ref not in dependency_map:
        raise SystemExit("SBOM root component has no dependency graph node")

    orphan_nodes = sorted(set(dependency_map) - component_refs - {root_ref})
    if orphan_nodes:
        raise SystemExit(
            f"Dependency graph contains nodes without component records: {orphan_nodes[:10]}"
        )

    known_refs = component_refs | {root_ref}
    missing_refs = sorted(
        {target for targets in dependency_map.values() for target in targets} - known_refs
    )
    if missing_refs:
        raise SystemExit(f"Dependency edges reference missing components: {missing_refs[:10]}")

    incoming_refs = {
        target for targets in dependency_map.values() for target in targets
    }
    secondary_roots = sorted((set(dependency_map) - incoming_refs) - {root_ref})
    if args.scope == "runtime" and secondary_roots:
        raise SystemExit(
            f"Release-runtime SBOM has unexpected secondary graph roots: {secondary_roots[:10]}"
        )

    graph_roots = [root_ref, *secondary_roots]
    visited_all_roots: set[str] = set()
    pending = list(graph_roots)
    while pending:
        ref = pending.pop()
        if ref in visited_all_roots:
            continue
        visited_all_roots.add(ref)
        pending.extend(dependency_map.get(ref, []))

    unreachable_components = sorted(component_refs - visited_all_roots)
    if unreachable_components:
        raise SystemExit(
            "SBOM contains components unreachable from every declared graph root: "
            f"{unreachable_components[:10]}"
        )

    visited_from_app_root: set[str] = set()
    pending = [root_ref]
    while pending:
        ref = pending.pop()
        if ref in visited_from_app_root:
            continue
        visited_from_app_root.add(ref)
        pending.extend(dependency_map.get(ref, []))

    app_unreachable_components = sorted(component_refs - visited_from_app_root)
    if args.scope == "runtime" and app_unreachable_components:
        raise SystemExit(
            "Release-runtime SBOM contains components outside the app dependency closure: "
            f"{app_unreachable_components[:10]}"
        )

    if args.scope == "runtime":
        test_components = []
        build_tool_components = []
        for component in components:
            properties = component.get("properties") or []
            if any(
                p.get("name") == "cdx:maven:package:test" and str(p.get("value")).lower() == "true"
                for p in properties if isinstance(p, dict)
            ):
                test_components.append(component.get("purl") or component.get("name"))
            group = str(component.get("group") or "").lower()
            name = str(component.get("name") or "").lower()
            if group.startswith("org.cyclonedx") or name in {
                "cyclonedx-gradle-plugin",
                "org.cyclonedx.bom.gradle.plugin",
            }:
                build_tool_components.append(component.get("purl") or component.get("name"))
        if test_components:
            raise SystemExit(f"Release-runtime SBOM contains test components: {test_components[:10]}")
        if build_tool_components:
            raise SystemExit(
                f"Release-runtime SBOM contains CycloneDX build-tool components: {build_tool_components[:10]}"
            )

    report: dict[str, Any] = {
        "scope": args.scope,
        "root_component": root_ref,
        "component_count": len(components),
        "dependency_node_count": len(dependency_nodes),
        "reachable_component_count": len(component_refs & visited),
        "unreachable_component_count": len(unreachable_components),
        "secondary_graph_roots": secondary_roots,
        "components_reachable_from_app_root": len(component_refs & visited_from_app_root),
        "graph_integrity": "passed",
    }
    print(json.dumps(report, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
