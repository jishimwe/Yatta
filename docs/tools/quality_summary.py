#!/usr/bin/env python3
"""Emit a GitHub-Flavored Markdown quality scorecard from Gradle reports.

Reads (gracefully skipping anything absent):
  - app/build/reports/detekt/detekt.xml         (Checkstyle XML)
  - config/detekt/baseline.xml                  (SmellBaseline XML)
  - app/build/reports/lint-results-debug.xml    (Android Lint XML)
  - app/build/test-results/testDebugUnitTest/TEST-*.xml (JUnit XML)
  - app/build/reports/kover/report.xml          (JaCoCo-format XML)

Usage:
    python3 docs/tools/quality_summary.py
    python3 docs/tools/quality_summary.py --root /path/to/repo
"""

from __future__ import annotations

import argparse
from collections import Counter
from pathlib import Path
import xml.etree.ElementTree as ET

LAYERS = ("reader", "data", "domain", "model", "ui")
BASE_PKG = "com/jpishimwe/yatta/"


def _parse_xml(path: Path) -> ET.Element | None:
    if not path.is_file():
        return None
    try:
        return ET.parse(path).getroot()
    except ET.ParseError:
        return None


def _detekt_section(root: Path) -> list[str]:
    detekt_root = _parse_xml(root / "app/build/reports/detekt/detekt.xml")
    baseline_root = _parse_xml(root / "config/detekt/baseline.xml")

    baseline_ids: list[str] = []
    if baseline_root is not None:
        for node in baseline_root.findall(".//CurrentIssues/ID"):
            if node.text and node.text.strip():
                baseline_ids.append(node.text.strip())

    baseline_rules: Counter[str] = Counter()
    for item in baseline_ids:
        rule = item.split(":", 1)[0]
        baseline_rules[rule] += 1

    lines = ["### Detekt & Baseline Burn-Down", ""]
    if detekt_root is None and baseline_root is None:
        lines.append("_No Detekt report or baseline found._")
        return lines

    if detekt_root is not None:
        live_errors = detekt_root.findall(".//file/error")
        live_count = len(live_errors)
        live_rules = Counter(
            err.attrib.get("source", "unknown").removeprefix("detekt.") for err in live_errors
        )
        lines.append(
            f"- **Unbaselined (new) findings:** {live_count}"
            f" | **Baselined debt:** {len(baseline_ids)}"
        )
        if live_rules:
            lines.append("")
            lines.append("| Unbaselined Rule | Count |")
            lines.append("| :--- | ---: |")
            for rule, count in live_rules.most_common(5):
                lines.append(f"| `{rule}` | {count} |")
    else:
        lines.append(
            f"- **Unbaselined report:** _missing_ | **Baselined debt:** {len(baseline_ids)}"
        )

    if baseline_rules:
        lines.append("")
        lines.append("| Top Baselined Rule Buckets | Count |")
        lines.append("| :--- | ---: |")
        for rule, count in baseline_rules.most_common(5):
            lines.append(f"| `{rule}` | {count} |")

    return lines


def _lint_section(root: Path) -> list[str]:
    lint_root = _parse_xml(root / "app/build/reports/lint-results-debug.xml")
    lines = ["### Android Lint", ""]
    if lint_root is None:
        lines.append("_No Android Lint report found._")
        return lines

    counts: Counter[str] = Counter()
    for issue in lint_root.findall("issue"):
        sev = issue.attrib.get("severity", "Unknown")
        counts[sev] += 1

    errors = counts.get("Error", 0) + counts.get("Fatal", 0)
    warnings = counts.get("Warning", 0)
    hints = counts.get("Hint", 0) + counts.get("Information", 0)
    lines.append(
        f"- **Errors:** {errors} | **Warnings:** {warnings} | **Hints / Info:** {hints}"
    )
    return lines


def _tests_section(root: Path) -> list[str]:
    results_dir = root / "app/build/test-results/testDebugUnitTest"
    lines = ["### Unit Tests & Architecture (Konsist)", ""]
    if not results_dir.is_dir():
        lines.append("_No unit test results found._")
        return lines

    xml_files = sorted(results_dir.glob("TEST-*.xml"))
    if not xml_files:
        lines.append("_No JUnit XML files found._")
        return lines

    total = failures = errors = skipped = 0
    arch_total = arch_passed = arch_failed = 0

    for path in xml_files:
        suite = _parse_xml(path)
        if suite is None:
            continue
        t = int(suite.attrib.get("tests", 0))
        f = int(suite.attrib.get("failures", 0))
        e = int(suite.attrib.get("errors", 0))
        s = int(suite.attrib.get("skipped", 0))
        total += t
        failures += f
        errors += e
        skipped += s
        suite_name = suite.attrib.get("name", path.stem)
        if "YattaArchitectureTest" in suite_name:
            arch_total += t
            arch_failed += f + e
            arch_passed += max(0, t - f - e - s)

    passed = max(0, total - failures - errors - skipped)
    lines.append(
        f"- **Unit tests:** {passed}/{total} passed"
        f" ({failures + errors} failed, {skipped} skipped)"
    )
    if arch_total > 0:
        lines.append(
            f"- **Konsist (`YattaArchitectureTest`):** {arch_passed}/{arch_total} passed"
            f" ({arch_failed} failed)"
        )
    else:
        lines.append("- **Konsist (`YattaArchitectureTest`):** _not found in results_")
    return lines


def _pct(covered: int, missed: int) -> str:
    total = covered + missed
    if total == 0:
        return "—"
    return f"{(covered * 100.0 / total):.1f}%"


def _extract_counters(elem: ET.Element, *, direct_only: bool) -> dict[str, tuple[int, int]]:
    nodes = elem.findall("counter") if direct_only else elem.findall(".//counter")
    out: dict[str, tuple[int, int]] = {}
    for c in nodes:
        ctype = c.attrib.get("type", "")
        missed = int(c.attrib.get("missed", 0))
        covered = int(c.attrib.get("covered", 0))
        prev_c, prev_m = out.get(ctype, (0, 0))
        out[ctype] = (prev_c + covered, prev_m + missed)
    return out


def _layer_for_package(pkg_name: str) -> str | None:
    if not pkg_name.startswith(BASE_PKG):
        return None
    rel = pkg_name[len(BASE_PKG) :]
    top = rel.split("/", 1)[0]
    if top in LAYERS:
        return top
    return None


def _kover_section(root: Path) -> list[str]:
    kover_root = _parse_xml(root / "app/build/reports/kover/report.xml")
    lines = ["### Coverage (Kover)", ""]
    if kover_root is None:
        lines.append("_No Kover XML report found._")
        return lines

    overall = _extract_counters(kover_root, direct_only=True)
    line_c, line_m = overall.get("LINE", (0, 0))
    br_c, br_m = overall.get("BRANCH", (0, 0))
    lines.append(
        f"- **Overall Line:** {_pct(line_c, line_m)} ({line_c}/{line_c + line_m})"
        f" | **Overall Branch:** {_pct(br_c, br_m)} ({br_c}/{br_c + br_m})"
    )

    layer_stats: dict[str, list[int]] = {layer: [0, 0, 0, 0] for layer in LAYERS}
    zero_classes: list[tuple[int, int, str]] = []

    for pkg in kover_root.findall("package"):
        pkg_name = pkg.attrib.get("name", "")
        layer = _layer_for_package(pkg_name)
        if layer is not None:
            counters = _extract_counters(pkg, direct_only=True)
            lc, lm = counters.get("LINE", (0, 0))
            bc, bm = counters.get("BRANCH", (0, 0))
            layer_stats[layer][0] += lc
            layer_stats[layer][1] += lm
            layer_stats[layer][2] += bc
            layer_stats[layer][3] += bm

        for cls in pkg.findall("class"):
            cls_name = cls.attrib.get("name", "")
            # Skip anonymous lambdas / inner synthetic classes to keep hotspot list readable.
            if "$" in cls_name and cls_name.split("$")[-1].isdigit():
                continue
            cc = _extract_counters(cls, direct_only=True)
            cl_c, cl_m = cc.get("LINE", (0, 0))
            if cl_c == 0 and cl_m > 0:
                priority = 0 if layer in ("reader", "data") else 1
                display = cls_name.replace("/", ".")
                zero_classes.append((priority, -cl_m, display))

    lines.append("")
    lines.append("| Layer | Line % | Lines | Branch % | Branches |")
    lines.append("| :--- | ---: | ---: | ---: | ---: |")
    for layer in LAYERS:
        lc, lm, bc, bm = layer_stats[layer]
        lines.append(
            f"| `{layer}` | {_pct(lc, lm)} | {lc}/{lc + lm} | {_pct(bc, bm)} | {bc}/{bc + bm} |"
        )

    if zero_classes:
        zero_classes.sort()
        lines.append("")
        lines.append("| Top 0%-Covered Classes (`reader/` & `data/` first) | Missed Lines |")
        lines.append("| :--- | ---: |")
        for _, neg_missed, display in zero_classes[:10]:
            lines.append(f"| `{display}` | {-neg_missed} |")

    return lines


def build_summary(root: Path) -> str:
    sections = [
        "## Quality Scorecard",
        "",
        *_detekt_section(root),
        "",
        *_lint_section(root),
        "",
        *_tests_section(root),
        "",
        *_kover_section(root),
        "",
    ]
    return "\n".join(sections)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--root",
        type=Path,
        default=Path(__file__).resolve().parents[2],
        help="Repository root directory (defaults to two levels above this script).",
    )
    args = parser.parse_args()
    print(build_summary(args.root), end="")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
