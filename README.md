# Support Desk

Сервис учёта обращений в техническую поддержку. Оператор регистрирует заявку, специалист меняет статус, руководитель получает сводку по дате создания. В одном приложении работают Java REST API, Kotlin-сервис статистики и JDBC-репозиторий для PostgreSQL.

[Спецификация и диаграммы](docs/specification.md) · [API](docs/api.md) · [HTTP-коллекция](requests/support.http) · [Тест-план](docs/testing.md) · [Результаты](docs/results.md) · [Отчёт](docs/report.pdf) · [Защита](docs/defense.md)

## Демонстрация

[Успешный запуск CI/CD](https://github.com/Laineros/Practice4thCourse/actions/runs/50776862456) · [История запусков](https://github.com/Laineros/Practice4thCourse/actions/workflows/delivery.yml) · [Идентификаторы образа и проверка API](docs/verification.md)

После доставки приложение работает на учебном компьютере на [порту 8081](http://127.0.0.1:8081/swagger-ui/index.html). Для запуска на компьютере проверяющего предназначена инструкция ниже. По умолчанию локальная копия использует порт 8080.

## Запуск в Docker

Нужны Docker с Linux-контейнерами и Compose v2 с поддержкой `--wait`. Проверено с Docker 28.2.2 и Compose 2.37.1. Команды выполняются из корня проекта. Для служебных скриптов нужен Python 3.10+ без сторонних пакетов. В Linux заменяйте `py` на `python3`.

**Windows PowerShell**. При первом запуске команда создаёт пароль, существующий `.env` останется без изменений.

```powershell
if (!(Test-Path .env)) {
    $secret = [guid]::NewGuid().ToString('N')
    "POSTGRES_PASSWORD=$secret" | Set-Content -Encoding ascii .env
}
docker compose up -d --build --wait --wait-timeout 150
docker compose ps
py scripts/ops.py smoke
```

**Linux** с OpenSSL.

```bash
test -f .env || (umask 077 && printf 'POSTGRES_PASSWORD=%s\n' "$(openssl rand -hex 24)" > .env)
docker compose up -d --build --wait --wait-timeout 150
docker compose ps
python3 scripts/ops.py smoke
```

При первой сборке Docker скачивает Gradle и зависимости. Flyway создаёт таблицы и три категории. Приложение доступно на loopback, порт БД на хост не публикуется.

- [Swagger UI](http://127.0.0.1:8080/swagger-ui/index.html) позволяет отправлять запросы через **Try it out**.
- [OpenAPI JSON](http://127.0.0.1:8080/v3/api-docs) содержит контракт. [Readiness](http://127.0.0.1:8080/actuator/health/readiness) проверяет приложение и БД.
- `py scripts/ops.py demo` загрузит четыре примера с разными статусами. Повторный запуск пропускает уже добавленные заголовки. [Сводка](http://127.0.0.1:8080/api/reports/summary?from=2020-01-01T00:00:00Z&to=2100-01-01T00:00:00Z) учитывает и другие заявки.
- `docker compose logs -f app db` показывает логи. `docker compose stop` останавливает сервис. `docker compose up -d --wait` запускает его снова.

Параметры окружения приведены в [.env.example](.env.example). Для нового тома задайте `POSTGRES_PASSWORD`. По умолчанию `POSTGRES_DB=support`, `POSTGRES_USER=support`, `APP_PORT=8080`, `APP_IMAGE=support-desk:local`. Для смены порта добавьте `APP_PORT=8081` в `.env` и используйте этот порт в URL. Пароль инициализирует новую БД только один раз. Смена файла сама по себе не меняет пароль в существующей базе. Не публикуйте `.env`, дампы и состояние отката.

## Проверки и сборка

Воспроизводимая сборка использует JDK 17, Gradle Wrapper 8.14.3, Spring Boot 3.5.16, Kotlin 2.2.21 и PostgreSQL 17.6. Версии остальных зависимостей зафиксированы в [сборке](build.gradle) через плагины и BOM. Тесты интеграции запускают свою БД через Testcontainers, доступ к рабочей базе им не нужен.

```powershell
.\gradlew.bat test
.\gradlew.bat clean build
.\gradlew.bat -q buildPath
```

Для Linux используйте `./gradlew`. `test` запускает модульные тесты. `build` также выполняет Spotless для Java и Kotlin, интеграционные и сквозные тесты, создаёт JAR и отчёт JaCoCo. Для полного прогона Docker должен быть запущен. Для автоформатирования предусмотрен `spotlessApply`.

В каталоге из `buildPath` находятся `libs/support-desk.jar`, `reports/tests/test/index.html`, `reports/tests/integrationTest/index.html` и `reports/jacoco/test/html/index.html`. Обычно это `build/`. На Windows внутри OneDrive или в пути с кириллицей сборка пишет в отдельный каталог под `%TEMP%`, чтобы избежать блокировок и ошибок чтения путей в JDK 17.

## Резервное копирование и откат

```powershell
py scripts/ops.py backup
py scripts/ops.py restore backups/ИМЯ_ФАЙЛА.dump restore_check
```

Замените имя файла на путь из вывода первой команды. Восстановление допускается только в новую базу с префиксом `restore_`. На изолированном локальном стенде `py scripts/ops.py verify-data` создаёт контрольную заявку, пересоздаёт контейнеры с тем же томом, делает дамп и сравнивает содержимое восстановленной БД с оригиналом. Скрипт оставляет контрольную запись, дамп и отдельную базу для осмотра.

Для обновления используйте отдельный тег образа и `py scripts/ops.py deploy support-desk:v2` после `docker build -t support-desk:v2 .`. Если до обновления работал другой образ, `py scripts/ops.py rollback` вернёт его и проверит API. Сохраняйте оба образа и каталог `.deployment`. Не используйте `docker compose down -v` для рабочего стенда, команда удаляет том.

[Инструкция по эксплуатации](docs/operations.md) содержит команды диагностики, настройки GitHub Actions, доставки и возврата версии. В [протоколе](docs/verification.md) приведены результаты доставки на стенд и локальных проверок.

## Структура

| Путь | Назначение |
|---|---|
| `src/main/java/ru/ithub/desk/ticket` | REST, бизнес-правила, SQL и транзакции |
| `src/main/java/ru/ithub/desk/report` | Контроллер отчёта и интерфейс чтения данных |
| `src/main/kotlin/ru/ithub/desk/report` | Агрегация, модель сводки и nullable-среднее |
| `src/main/resources/db/migration` | Схема, ограничения, индексы и справочник |
| `src/test` | JUnit, Mockito и Testcontainers |
| `requests` | Сценарий HTTP Client и необязательные демонстрационные данные |
| `scripts`, `.github` | Эксплуатация, CI/CD и шаблон pull request |
