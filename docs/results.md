# Протокол автоматических проверок

Начало прогона по JUnit XML — 2026-12-20T15:47:22.419Z (UTC). Сборка Gradle с JaCoCo 0.8.13.

| Набор | Запущено | Сбоев | Пропущено | Время, с |
|---|---:|---:|---:|---:|
| TicketApiIT | 11 | 0 | 0 | 5.209 |
| WorkflowE2E | 2 | 0 | 0 | 0.187 |
| SummaryTest | 5 | 0 | 0 | 0.493 |
| InputTest | 5 | 0 | 0 | 0.568 |
| StatusTest | 10 | 0 | 0 | 0.055 |
| TicketServiceTest | 5 | 0 | 0 | 0.529 |
| **Итого** | **38** | **0** | **0** | — |

## Покрытие

| Группа | Строки | Ветви | Инструкции JVM |
|---|---:|---:|---:|
| Бизнес-логика Java | 47/47 (100.0%) | 40/41 (97.6%) | 321/321 (100.0%) |
| Бизнес-логика Kotlin | 23/23 (100.0%) | 17/18 (94.4%) | 184/186 (98.9%) |
| Все классы Java | 203/205 (99.0%) | 72/73 (98.6%) | 1068/1073 (99.5%) |
| Все классы Kotlin | 29/29 (100.0%) | 17/18 (94.4%) | 217/219 (99.1%) |
| Весь сервис | 232/234 (99.1%) | 89/91 (97.8%) | 1285/1292 (99.5%) |

Бизнес-логика Java включает Status, Ticket, TicketService, TicketData.Filter и TicketData.Create. Для Kotlin выделен SummaryService. Строки групп пересекаются, их нельзя складывать. Проценты округлены до десятых. Ветви, созданные компилятором, также могут влиять на метрику.

[Исходная таблица JaCoCo](coverage.csv) · [Тест-план и дефекты](testing.md)

Для обновления снимка выполните чистую сборку и передайте путь из buildPath в скрипт scripts/report.py. Полные интерактивные отчёты находятся в каталоге сборки.

## Состав прогона

### TicketApiIT

- OK · `failedHistoryInsertRollsBackStatus()`
- OK · `deadlineIsStrictAndCanBeCleared()`
- OK · `unknownTicketIsNotAnEmptyHistory()`
- OK · `emptyAndInvalidPeriods()`
- OK · `concurrentStartsWriteOnlyOneHistoryEntry()`
- OK · `invalidRequestsCreateNothing()`
- OK · `migrationsSeedCategoriesAndExposeOpenApi()`
- OK · `filtersIntersectAndPagesUseStableIdOrder()`
- OK · `noDeadlineBelongsToNonOverdueFilter()`
- OK · `cancellationFromBothOpenStatesIsFinal()`
- OK · `reportUsesOnlyCreationTimeWithExclusiveUpperBound()`

### WorkflowE2E

- OK · `rejectedReopeningAndEditLeaveTicketAndHistoryUntouched()`
- OK · `registerEditWorkResolveAndReport()`

### SummaryTest

- OK · `invalidPeriodDoesNotReadDatabase()`
- OK · `javaOverdueRuleIsStrict()`
- OK · `cancelledAndUnfinishedDoNotContributeToAverage()`
- OK · `emptyPeriodKeepsAllGroupsAndNullAverage()`
- OK · `usesFractionalSecondsEvenWhenResolvedOutsidePeriod()`

### InputTest

- OK · `lengthLimitsAreInclusive()`
- OK · `rejectsUnboundedAndNegativePagination()`
- OK · `editsAndTransitionsRequireValues()`
- OK · `missingTitleAndCategoryRejected()`
- OK · `normalizesTitleAndSetsDefaultPriority()`

### StatusTest

- OK · `[1] status=NEW`
- OK · `[2] status=IN_PROGRESS`
- OK · `[3] status=RESOLVED`
- OK · `[4] status=CANCELLED`
- OK · `missingAndFutureDeadlinesAreOnTime()`
- OK · `[1] from=NEW`
- OK · `[2] from=IN_PROGRESS`
- OK · `[3] from=RESOLVED`
- OK · `[4] from=CANCELLED`
- OK · `exactDeadlineIsStillOnTime()`

### TicketServiceTest

- OK · `historyUsesSameTimestampAsStatus()`
- OK · `cannotSkipInProgress()`
- OK · `[1] status=RESOLVED`
- OK · `[2] status=CANCELLED`
- OK · `unknownCategoryPreventsInsert()`
