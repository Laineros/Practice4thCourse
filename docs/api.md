# Контракт HTTP API

Адрес по умолчанию — `http://localhost:8080`. Тела запросов и ответов в JSON. Время передаётся по ISO 8601 с зоной, например `2026-03-01T10:00:00Z`. Точность хранения — микросекунды. [Коллекция HTTP](../requests/support.http) · [Swagger UI](http://localhost:8080/swagger-ui/index.html) · [OpenAPI](http://localhost:8080/v3/api-docs).

| Метод и путь | Параметры или пример тела | Успех |
|---|---|---|
| GET `/api/categories` | — | 200 · массив категорий, например `[{"id":1,"name":"Доступы"},{"id":2,"name":"Оборудование"},{"id":3,"name":"Программы"}]` |
| POST `/api/tickets` | `{"title":"Не входит в почту","categoryId":1,"priority":"HIGH"}` | 201 · карточка, Location указывает на неё |
| GET `/api/tickets/42` | id в пути | 200 · карточка |
| PUT `/api/tickets/42` | `{"description":"Сбросить пароль","priority":"MEDIUM","dueAt":"2026-03-02T09:00:00Z"}` | 200 · карточка с новыми полями |
| PATCH `/api/tickets/42/status` | `{"status":"IN_PROGRESS"}` | 200 · карточка с новым статусом |
| GET `/api/tickets/42/history` | id в пути | 200 · `[{"fromStatus":"NEW","toStatus":"IN_PROGRESS","changedAt":"2026-03-01T11:00:00Z"}]` |
| GET `/api/tickets?priority=HIGH&overdue=true&page=0&size=10` | также status, categoryId | 200 · например `{"items":[],"page":0,"size":10,"total":0}` |
| GET `/api/reports/summary?from=2026-03-01T00:00:00Z&to=2026-04-01T00:00:00Z` | обе границы обязательны | 200 · сводка за март, пример ниже |

### Карточка после регистрации

```json
{
  "id": 42, "title": "Не входит в почту", "description": null, "categoryId": 1,
  "priority": "HIGH", "status": "NEW", "createdAt": "2026-03-01T10:00:00Z",
  "dueAt": null, "closedAt": null, "overdue": false
}
```

При создании обязательны title (1–200 символов после удаления крайних пробелов) и categoryId. Допустимы description до 5000 символов, dueAt, priority (LOW, MEDIUM по умолчанию, HIGH). PUT полностью заменяет три изменяемых поля. Приоритет обязателен, пропущенные description и dueAt очищаются. Статусы и переходы приведены в [спецификации](specification.md). Закрытие фиксируется и при отмене.

Страница отсчитывается от нуля, по умолчанию 20 записей, максимум 100. Сначала новые по createdAt, при равенстве — по убыванию id. `overdue=false` включает все непросроченные заявки, в том числе завершённые.

### Сводка

```json
{
  "total": 3,
  "byStatus": {"NEW": 1, "IN_PROGRESS": 0, "RESOLVED": 1, "CANCELLED": 1},
  "byPriority": {"LOW": 1, "MEDIUM": 0, "HIGH": 2},
  "overdue": 1, "averageResolutionSeconds": 3600.0
}
```

Выборка по createdAt в [from, to). Статусы и просрочки актуальны на момент запроса, даже если закрытие было за пределами периода. Среднее измеряется в секундах с дробной частью, только по RESOLVED. При пустой выборке все счётчики равны 0, среднее равно null.

### Ошибки

```json
{"status":409,"code":"CONFLICT","message":"Недопустимый переход RESOLVED → IN_PROGRESS","path":"/api/tickets/42/status"}
```

400 VALIDATION — ошибка полей, формата, страницы или периода. 404 NOT_FOUND — отсутствующая заявка. 409 CONFLICT — запрещённое изменение. Для обработки используйте статус и code, текст предназначен для человека.
