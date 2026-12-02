#!/usr/bin/env python3
"""Fail CI when Android instrumentation reports are missing, empty, or failing."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

MODULES = {
    "app": Path("app/build/outputs/androidTest-results/connected"),
    "core:data": Path("core/data/build/outputs/androidTest-results/connected"),
}
REQUIRED_DATA_TESTS = {
    "AndroidKeystoreInboundMmsTransactionIdHasherTest",
    "InboundMmsOperationDaoTest",
    "RoomInboundMmsOperationRepositoryTest",
    "SmsCenterDatabaseMigrationTest",
}


def main() -> int:
    failures: list[str] = []
    seen_data_tests: set[str] = set()

    for module, result_dir in MODULES.items():
        reports = sorted(result_dir.rglob("TEST-*.xml")) if result_dir.exists() else []
        if not reports:
            failures.append(f"{module}: no instrumentation XML report found")
            continue

        test_count = failure_count = error_count = 0
        for report in reports:
            try:
                root = ET.parse(report).getroot()
            except ET.ParseError as error:
                failures.append(f"{module}: invalid XML report {report}: {error}")
                continue

            cases = root.findall(".//testcase")
            test_count += len(cases)
            failure_count += sum(len(case.findall("failure")) for case in cases)
            error_count += sum(len(case.findall("error")) for case in cases)
            if module == "core:data":
                for case in cases:
                    classname = case.attrib.get("classname", "")
                    for required in REQUIRED_DATA_TESTS:
                        if required in classname:
                            seen_data_tests.add(required)

        print(
            f"{module} instrumentation: tests={test_count}, "
            f"failures={failure_count}, errors={error_count}"
        )
        if test_count == 0:
            failures.append(f"{module}: zero test cases executed")
        if failure_count:
            failures.append(f"{module}: {failure_count} instrumentation test failure(s)")
        if error_count:
            failures.append(f"{module}: {error_count} instrumentation test error(s)")

    missing = REQUIRED_DATA_TESTS - seen_data_tests
    if missing:
        failures.append(
            "core:data: required instrumentation classes did not execute: "
            + ", ".join(sorted(missing))
        )

    if failures:
        print("Instrumentation acceptance gate FAILED:", file=sys.stderr)
        for failure in failures:
            print(f" - {failure}", file=sys.stderr)
        return 1

    print("Instrumentation acceptance gate: PASS")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
