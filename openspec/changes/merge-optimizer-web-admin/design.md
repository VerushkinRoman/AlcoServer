# Design

## Context

См. `proposal.md` — Why. Текущее состояние:

- `AlcoServer` — один Gradle-модуль (Kotlin/JVM, Ktor + Netty, порт 3345), в нём уже есть Firebase Admin SDK и `FirebaseService.verifyIdTokenUid`. Конфиг — `application.conf` + внешний `application.local.conf` (читается из рабочей папки), деплой — за теневой jar (`shadowJar`).
- `AlcoSite` — статика (HTML/CSS/JS) с Firebase Web-конфигом проекта `alcocalendar`.
- `AlcoDbOptimizer` — KMP (Android + JVM), UI на Compose Multiplatform, MVI, domain и data в одном модуле `composeApp`. Data-слой уже использует Firebase Admin SDK, SQLite (SQLDelight + JDBC), локальные JSON-файлы; `java.io.File` встречается прямо в `commonMain`.
- Спеки OpenSpec и `AGENTS.MD` перенесены в `AlcoServer`.

## Goals / Non-Goals

**Goals:**
- Один процесс и один репозиторий: сайт AlcoSite, админка `/admin`, API `/admin/api/**`.
- Браузерный UI (Compose wasmJs), без установки на ПК.
- Сохранение поведения всех доменных операций и зеркальности с Firebase.
- Доступ только администраторам из внешнего файла рядом с jar; изменение файла без перепаковки jar.

**Non-Goals:**
- Многопользовательская работа с разными сессиями сканирования (как и раньше, состояние прохода одно).
- Хранение SQLite-кэша в браузере.
- Вход не-администраторов, роли и права.
- Сохранение истории git из старых репозиториев.

## Decisions

### 1. Web UI (wasmJs) + Ktor API в одном процессе

Браузер получает wasm-интерфейс, все данные запрашивает у `/admin/api/**`. Сервер держит Firebase Admin SDK, SQLite и файлы. Альтернатива «чистый браузер с Firebase Web SDK» отвергнута: нельзя безопасно хранить service account, недоступны `listUsers`/`deleteUser` Admin SDK, пришлось бы переписывать data-слой и правила доступа.

### 2. Структура репозитория AlcoServer

```
AlcoServer/
├── build.gradle.kts            корень: объявления плагинов
├── settings.gradle.kts         include(":optimizer-api", ":optimizer-web")
├── src/main/kotlin/ru/alcoserver/
│   ├── Application.kt          + adminRoute, siteRoute
│   ├── admin/                  сессии, проверка админов, страница входа
│   ├── optimizer/              перенесённые data-слои и репозитории оптимизатора
│   └── routes/AdminRoute.kt    REST API /admin/api/**
├── src/main/resources/
│   ├── site/                   статика AlcoSite
│   └── admin/                  страница входа (HTML/JS)
├── optimizer-api/              KMP (jvm + wasmJs): DTO API, kotlinx.serialization
└── optimizer-web/              KMP (wasmJs): Compose UI, presentation, domain, HTTP-data
```

- Корневой модуль остаётся сервером (без переноса `ru.alcoserver` в подпроект), чтобы не менять деплой и `shadowJar`. К нему добавляются плагины SQLDelight и KMP не нужны — только JVM.
- `optimizer-web` — KMP-таргет `wasmJs { browser() }`, подключает Compose Multiplatform, Kodein, lifecycle, Ktor Client JS, multiplatform-settings (localStorage). Веб-модуль собирает wasm-бандл, Gradle-задача копирует его в ресурсы сервера `admin/app/` перед `processResources`.
- `optimizer-api` — общие `@Serializable` DTO запросов/ответов. Domain-модели и ViewModel остаются в `optimizer-web`; сервер маппит свои модели в DTO.
- Альтернатива «два отдельных репозитория через includeBuild» отвергнута: деплой и версионирование усложняются, пользователь выбрал один репозиторий.

### 3. Перенос data-слоя на сервер

- `FirestoreDataSourceImpl`, SQLDelight-схема, `DatabaseDriver`/`DatabaseRestore` (JVM-версии), `DatabaseBackupService`, `BackupService`, роли `ScanRepositoryImpl` и др. переносятся в `ru.alcoserver.optimizer.*`. Плагин SQLDelight применяется к корневому модулю, `.sq`-файлы переезжают в `src/main/sqldelight/`.
- Каталог данных — `optimizer.data-dir` в `application.conf` (по умолчанию `optimizer` относительно рабочей папки): `optimizer.db`, `backups/`, `optimizer.db.auto.bak`, `optimizer.db.manual.bak`. Пути создаются при старте.
- `Settings` (прогресс, метаданные бэкапов) остаётся multiplatform-settings на JVM; при необходимости ключи переносятся в файл в каталоге данных.
- Временные загруженные файлы — в каталоге данных (`uploads/`), удаляются после операции.

### 4. REST API

- Все операции UI выражаются эндпоинтами `/admin/api/**` (state/progress сканирования, запуск/пауза/стоп, поиск, удаление, восстановление, бэкапы пользователей, бэкапы локальной базы, копирование, журнал, очистка реестра/Auth).
- Формат — JSON, ошибки — `{ "error": "<ScanError|DataError>" }` с HTTP-статусом. Web-слой реализует существующие domain-интерфейсы репозиториев поверх HTTP-клиента, поэтому ViewModel и экраны не меняются.
- Долгие операции (сканирование, массовое удаление) остаются на сервере, UI опрашивает статус (как сейчас кэш читается из локальной базы); прогресс отдаётся с сервера.
- Файлы: загрузка — `multipart/form-data` на `/admin/api/database/restore-file`, выгрузка — `GET` с `Content-Disposition: attachment`.

### 5. Вход и сессии

- `/admin` — статическая HTML-страница с Firebase JS SDK (Google provider, проект `alcocalendar`, публичный `firebaseConfig`). Пользователь входит через Google, получает ID-токен и отправляет `POST /admin/api/auth/session`.
- Сервер проверяет токен через Firebase Admin (уже есть) и email по списку администраторов. При успехе создаёт случайный идентификатор сессии в памяти (`ConcurrentHashMap`, TTL 7 суток) и ставит cookie `admin_session` с `HttpOnly`, `SameSite=Lax`, `Path=/admin`, `Secure` при HTTPS. Редирект на `/admin/app/`.
- Проверка доступа к `/admin/api/**` и `/admin/app/` — по cookie; при каждом обращении email сессии сверяется с актуальным списком администраторов.
- Альтернатива — подписанная JWT-cookie без памяти: не даёт мгновенно отозвать доступ при удалении из файла. Выбрана серверная сессия в памяти; минус — при перезапуске сервера нужно войти заново.
- Публичный `firebaseConfig` отдаётся страницей входа (он не секретный); `service account` остаётся только на сервере.

### 6. Список администраторов

- Файл `optimizer-admins.txt` в рабочей папке рядом с jar; путь настраивается `optimizer.admins-file`. Формат: по одному email в строке, `#` — комментарий; пустые строки игнорируются.
- Файл перечитывается при каждой проверке доступа, поэтому изменение применяется без перезапуска и перепаковки jar. Если файл отсутствует или пуст — используется значение по умолчанию `verushkinroman@gmail.com`.
- Сравнение email без учёта регистра.

### 7. Браузерные замены Desktop-действий

- Выбор файла базы — `<input type="file">` на странице входа/в UI и загрузка на сервер (multipart). `FilePicker` заменяется на expect/actual для wasmJs.
- «Сохранить бэкап в Downloads» — ответ сервера с файлом и `Content-Disposition: attachment`; браузер сам сохраняет файл.
- Буфер обмена — через браузерный Clipboard API (wasmJs actual), без JVM/AWT.
- Копирование журнала/выделение текста сохраняются.

### 8. Удаление платформенных частей

- Удаляются `androidApp/`, `androidMain/`, `jvmMain/`, `jvmSharedMain/`, `jvmTest/`; `commonMain` переезжает в `optimizer-web/src/wasmJsMain` + `commonMain` без `java.*`.
- `composeApp/build.gradle.kts` удаляется; Desktop-зависимости Compose и Android-плагины удаляются из `gradle/libs.versions.toml`.
- `PlatformConfiguration`, `PlatformSDK` упрощаются до нужного UI (базовый URL API), серверная инициализация DI остаётся в серверном модуле.
- Старые репозитории `AlcoDbOptimizer` и `AlcoSite` не изменяются.

### 9. Документация и спеки

- `AGENTS.MD` переписывается: убрать Android/Desktop, описать модули `optimizer-web`/`optimizer-api`, серверный `ru.alcoserver.optimizer`, правила API, входа и конфига.
- Спеки OpenSpec перенесены в `AlcoServer/openspec/specs`; это изменение обновляет `app-runtime`, `app-shell`, `local-database-backup` и добавляет `admin-access`.

## Risks / Trade-offs

- [Поддержка библиотек в wasmJs: Kodein-Compose, lifecycle-viewmodel, multiplatform-settings] → проверить сборку на раннем шаге; при отсутствии поддержки заменить на минимальные аналоги (свой провайдер ViewModel, localStorage через expect/actual).
- [Wasm-бандл и время загрузки] → статика с кэширующими заголовками; при проблемах Compose Web допускает JS-таргет, но был выбран wasm.
- [Сессии в памяти теряются при перезапуске] → приемлемо для одного администратора; повторный вход через Google.
- [Cookie без HTTPS на локальном запуске] → `Secure` выставляется только при HTTPS/`X-Forwarded-Proto: https`.
- [Одновременное состояние прохода на сервере] → интерфейс по-прежнему один администратор, как раньше; конфликты команд управляются существующей логикой репозитория.
- [Загрузка больших файлов базы] → ограничить размер, читать потоком, временный файл удалять в `finally`.
- [Сломать существующие маршруты AlcoServer] → статические маршруты и `/admin/**` добавляются отдельно, тесты существующих маршрутов должны остаться зелёными.

## Migration Plan

1. Перенести в `AlcoServer` data-слой, UI, ресурсы и тесты оптимизатора; удалить Android/Desktop-цели.
2. Добавить модули `optimizer-api`, `optimizer-web`, серверные маршруты и статику; собрать `shadowJar` и проверить локальный запуск.
3. Развернуть jar с внешним `optimizer-admins.txt` и каталогом `optimizer/` на сервере; переключить трафик сайта на AlcoServer.
4. Откат: вернуть прежнюю версию AlcoServer/сайта на nginx и запустить старый Desktop-клиент; данные сервера при этом не удаляются.
