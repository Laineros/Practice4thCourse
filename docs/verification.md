# Проверка развёртывания через GitHub Actions

[Репозиторий](https://github.com/Laineros/Practice4thCourse) · [Pull request № 1](https://github.com/Laineros/Practice4thCourse/pull/1) · [Проверка PR](https://github.com/Laineros/Practice4thCourse/actions/runs/50775398363) · [Успешная доставка](https://github.com/Laineros/Practice4thCourse/actions/runs/50776862456)

21 декабря 2026 года GitHub Actions проверил форматирование, собрал JAR и образ, опубликовал образ по SHA коммита и развернул его в окружении training. На учебном компьютере приложение доступно через [Swagger UI](http://127.0.0.1:8081/swagger-ui/index.html). Локальный URL открывается на машине с Docker Desktop. Ссылки на Actions открываются на GitHub.

| Параметр первого успешного развёртывания | Значение |
|---|---|
| Запуск | [Support Desk CI/CD · 50776862456](https://github.com/Laineros/Practice4thCourse/actions/runs/50776862456) |
| Тег образа | `ghcr.io/laineros/practice4thcourse:9eccdead7637ea1f25d83bdf2aec2d6ed3d71818` |
| ID работающего образа | `sha256:af421a0da01e0f89de3568687394aec169e165db548eddece457c906630c4ad8` |
| Время проверки API в UTC | 2026-12-21T10:11:49.897707+00:00 |
| Исполнитель | Одноразовый Linux x64 runner, Docker Desktop, Compose-проект support-training |
| Проверки GitHub | 25 модульных, 11 интеграционных, 2 сквозных. Без сбоев и пропусков. |
| Состояние | Readiness UP, Swagger HTTP 200, OpenAPI 1.0 |

После доставки через REST зарегистрирована заявка «Восстановить доступ к учебному порталу». Проверены редактирование, просрочка, фильтрация, переходы NEW → IN_PROGRESS → RESOLVED и расчёт отчёта. У карточки `/api/tickets/1` осталось два перехода после отклонения повторного открытия с HTTP 409. Пустой заголовок вернул 400, обращение к неизвестному номеру вернуло 404.

В артефакте `deployment` находится автоматически сформированный файл deployment.md, а в `tests-and-coverage` доступны JUnit и JaCoCo. Для проверки последующих доставок откройте [историю workflow](https://github.com/Laineros/Practice4thCourse/actions/workflows/delivery.yml). У каждого запуска свои SHA и ID.

## Локальная проверка Docker Compose

Проверка 20.12.2026. Windows, Temurin 17.0.19, Gradle Wrapper 8.14.3, Docker Desktop с движком 28.2.2, Compose 2.37.1 и PostgreSQL 17.6. Обе версии запущены на одном именованном томе.

| Действие | Наблюдаемый результат |
|---|---|
| `gradlew.bat clean build` | BUILD SUCCESSFUL, 38 проверок без ошибок и пропусков. [Подробности](results.md) |
| `docker compose config -q`, сборка двух образов | Конфигурация принята. JAR собран внутри первого слоя, в финальном образе JRE и приложение. |
| `py scripts/ops.py deploy support-desk:baseline` | Оба контейнера healthy. Readiness UP, три категории, ноль заявок. |
| `py scripts/ops.py demo` | Четыре заявки. По одной в каждом статусе, один открытый просроченный запрос, среднее время решения 7200 секунд. |
| `py scripts/ops.py deploy support-desk:local` | Работает версия с исправленным фильтром и контрактом. Количество заявок сохранилось. |
| `py scripts/ops.py verify-data` | Создана заявка № 5 и записан переход NEW → IN_PROGRESS. После пересоздания контейнеров карточка и история совпали с исходными, в сводке пять обращений. |
| `pg_dump` и `pg_restore` внутри verify-data | Дамп объёмом 11 450 байт восстановлен в отдельную БД `restore_support_20261220_154859_525447`. Все строки categories, tickets и status_history совпали. |
| `py scripts/ops.py rollback` | Восстановлен baseline, readiness UP, 3 категории, 5 заявок. |
| Повторный `deploy support-desk:local` | Вернулась текущая версия. Обе службы healthy, Swagger UI отвечает 200, OpenAPI объявляет 201 для POST. Непросроченных заявок четыре. |
| `actionlint` 1.7.9 с конфигурацией .github/actionlint.yaml | Проверка синтаксиса workflow и shell-команд прошла без замечаний. |

## Идентификаторы локальных образов

```text
support-desk:baseline
sha256:63f9d5fa3bb2462ff4f501472c4d5b4cd54cbb8a7efe128386b79ec621b9b438

support-desk:local
sha256:a105da187e7ca167819687f403221a7ebbb2f21ce18571ea7649b39406cc9363
```

Baseline — промежуточный образ с прежней реализацией фильтра, использованный для проверки отката. На момент завершения проверки активен local. Новый билд может иметь иной ID.
