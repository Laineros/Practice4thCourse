"""Make a compact Markdown report from the JUnit XML and JaCoCo CSV from one clean build."""
import csv
from pathlib import Path
import shutil
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "docs"


def coverage(rows, counter):
    hit = sum(int(r[counter + "_COVERED"]) for r in rows)
    total = hit + sum(int(r[counter + "_MISSED"]) for r in rows)
    return f"{hit}/{total} ({hit / total:.1%})" if total else "—"


def generate(build):
    suites = [ET.parse(file).getroot() for file in sorted(build.glob("test-results/*/TEST-*.xml"))]
    if not any(s.get("name", "").endswith("E2E") for s in suites):
        raise SystemExit("Run clean build first (including integrationTest)")
    source = build / "reports/jacoco/test/jacocoTestReport.csv"
    with source.open(encoding="utf-8", newline="") as stream:
        metrics = list(csv.DictReader(stream))
    shutil.copyfile(source, OUT / "coverage.csv")
    started = min(s.attrib["timestamp"] for s in suites)
    lines = ["# Протокол автоматических проверок", "",
             f"Начало прогона по JUnit XML — {started} (UTC). Сборка Gradle с JaCoCo 0.8.13.", "",
             "| Набор | Запущено | Сбоев | Пропущено | Время, с |",
             "|---|---:|---:|---:|---:|"]
    totals = [0, 0, 0]
    for suite in suites:
        name = suite.attrib["name"].split(".")[-1]
        failed = int(suite.attrib["failures"]) + int(suite.attrib["errors"])
        counts = [int(suite.attrib["tests"]), failed, int(suite.attrib["skipped"])]
        totals = [a + b for a, b in zip(totals, counts)]
        lines.append(f"| {name} | {counts[0]} | {failed} | {counts[2]} | {suite.attrib['time']} |")
    lines += [f"| **Итого** | **{totals[0]}** | **{totals[1]}** | **{totals[2]}** | — |", "",
              "## Покрытие", "", "| Группа | Строки | Ветви | Инструкции JVM |",
              "|---|---:|---:|---:|"]
    kotlin = {"Summary", "SummaryService"}
    groups = {
        "Бизнес-логика Java": {"Status", "Ticket", "TicketService", "TicketData.Filter", "TicketData.Create"},
        "Бизнес-логика Kotlin": {"SummaryService"},
        "Все классы Java": {r["CLASS"] for r in metrics} - kotlin,
        "Все классы Kotlin": kotlin,
        "Весь сервис": {r["CLASS"] for r in metrics},
    }
    for name, classes in groups.items():
        subset = [r for r in metrics if r["CLASS"] in classes]
        cells = [coverage(subset, counter) for counter in ("LINE", "BRANCH", "INSTRUCTION")]
        lines.append("| " + " | ".join([name, *cells]) + " |")
    lines += ["", "Бизнес-логика Java включает Status, Ticket, TicketService, TicketData.Filter и "
              "TicketData.Create. Для Kotlin выделен SummaryService. Строки групп пересекаются, "
              "их нельзя складывать. Проценты округлены до десятых. Ветви, созданные компилятором, "
              "также могут влиять на метрику.", "",
              "[Исходная таблица JaCoCo](coverage.csv) · [Тест-план и дефекты](testing.md)", "",
              "Для обновления снимка выполните чистую сборку и передайте путь из buildPath "
              "в скрипт scripts/report.py. Полные интерактивные отчёты находятся в каталоге сборки.", "",
              "## Состав прогона"]
    for suite in suites:
        lines.extend(["", "### " + suite.attrib["name"].split(".")[-1], ""])
        for case in suite.findall("testcase"):
            status = "FAIL" if case.find("failure") is not None or case.find("error") is not None else (
                "SKIP" if case.find("skipped") is not None else "OK")
            lines.append(f"- {status} · " + chr(96) + case.attrib["name"] + chr(96))
    (OUT / "results.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Tests: {totals[0]}, failures: {totals[1]}, skipped: {totals[2]}")


if __name__ == "__main__":
    generate(Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "build")
