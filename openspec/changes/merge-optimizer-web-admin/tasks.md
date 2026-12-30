# Tasks

## 1. Подготовка репозитория AlcoServer

- [x] 1.1 Добавить в `settings.gradle.kts` модули `:optimizer-api` и `:optimizer-web`, вынести общие объявления плагинов в корневой `build.gradle.kts`; проверить, что `./gradlew projects` показывает все модули без ошибок.
- [x] 1.2 В корневой модуль сервера добавить плагин SQLDelight и зависимости (JDBC SQLite, Firebase Admin, multiplatform-settings, Ktor static content и multipart); проверить, что `./gradlew compileKotlin` проходит.
- [x] 1.3 Создать модуль `optimizer-api` (KMP: JVM + wasmJs, kotlinx.serialization) с базовым DTO и проверить сборку обоих таргетов.
- [x] 1.4 Создать модуль `optimizer-web` (KMP wasmJs с Compose, Kodein, lifecycle, Ktor Client JS, multiplatform-settings) и проверить, что пустой wasm-таргет компилируется.
- [x] 1.5 Добавить Gradle-задачу копирования wasm-бандла `optimizer-web` в ресурсы сервера `admin/app/` перед `processResources`; проверить, что после сборки файлы бандла оказываются в jar.

## 2. Перенос data-слоя оптимизатора на сервер

- [x] 2.1 Перенести `FirestoreDataSource` с реализацией (Firebase Admin) в `ru.alcoserver.optimizer`, переиспользовать существующий `FirebaseService`/service account; проверить тестами сервиса и запуском сервера с конфигом ключа.
- [x] 2.2 Перенести `.sq`-схему SQLDelight и JVM-драйвер (`DatabaseDriver`, `DatabaseRestore`) в серверный модуль с путём к каталогу данных из конфига; проверить, что при пустом каталоге создаётся `optimizer.db`, а миграции применяются.
- [x] 2.3 Перенести `ScanRepositoryImpl` и его роли (`ScanDataSources`, кэш, `BackupService`, `UserDeletionService`, `LostDataSearchService`, очистка реестра/Auth, копирование документов) в `ru.alcoserver.optimizer` без изменения поведения; проверить перенесённые JVM-тесты (`CacheDatabaseTest`, `CachePassControlTest`, `DatabaseBackupServiceTest`) в `src/test`.
- [x] 2.4 Перенести настройки прогресса сканирования и метаданные бэкапов в каталог данных сервера; проверить, что после перезапуска сервера состояние прохода и время бэкапов сохраняются.
- [x] 2.5 Добавить раздел `optimizer` в `application.conf` (`data-dir` по умолчанию `optimizer`, `admins-file` по умолчанию `optimizer-admins.txt`); проверить запуск с каталогом по умолчанию и с переопределённым путём.

## 3. Вход и доступ к админке

- [x] 3.1 Реализовать чтение списка администраторов из внешнего файла рядом с jar (пустой/отсутствующий файл → `verushkinroman@gmail.com`, перечитывание при каждой проверке, сравнение без учёта регистра) и покрыть это unit-тестами.
- [x] 3.2 Реализовать проверку Firebase ID-токена через Admin SDK и выдачу cookie-сессии (`HttpOnly`, `SameSite=Lax`, TTL 7 суток, `Secure` при HTTPS) в `POST /admin/api/auth/session`; проверить сценарии: админ — 302/200, чужой email — 403, плохой токен — 401.
- [x] 3.3 Закрыть `/admin/api/**` и `/admin/app/` проверкой cookie и актуального списка администраторов; проверить: без сессии API отвечает 401, `/admin/app/` перенаправляет на `/admin`.
- [x] 3.4 Добавить выход (`POST /admin/api/auth/logout`) и удаление cookie; проверить, что после выхода API отвечает 401.
- [ ] 3.5 Создать статическую страницу входа `/admin` с Firebase JS SDK (Google-провайдер, публичный конфиг `alcocalendar`, без секретов) и проверить вход в браузере.

## 4. REST API оптимизатора

- [x] 4.1 Описать DTO запросов/ответов всех операций оптимизатора в `optimizer-api` и реализовать маршруты `/admin/api/**` в `AdminRoute`; проверить их unit-тестами Ktor test host.
- [x] 4.2 Реализовать эндпоинт загрузки файла базы (multipart, проверка SQLite-заголовка и таблицы кэша, временный файл удаляется в `finally`) и восстановление с опциональной синхронизацией; проверить сценарии корректного и некорректного файла.
- [x] 4.3 Реализовать эндпоинт скачивания бэкапа (`Content-Disposition: attachment`) и проверить, что файл приходит с ожидаемым именем `optimizer_backup_<timestamp>.db`.
- [x] 4.4 Проверить, что существующие маршруты AlcoServer не сломаны: пройти существующие тесты `src/test`.

## 5. Перенос веб-интерфейса

- [x] 5.1 Перенести `commonMain` оптимизатора (compose, presentation, domain) в `optimizer-web/src/commonMain` и убрать из него `java.*`; проверить компиляцию wasmJs.
- [x] 5.2 Перенести `commonTest` (тесты ViewModel и координаторов) в `optimizer-web` и проверить, что они проходят.
- [x] 5.3 Заменить data-слой в `optimizer-web` на HTTP-клиент к `/admin/api/**` с проверкой маппинга DTO ↔ domain-моделей; проверить тестами клиента на MockEngine.
- [x] 5.4 Заменить выбор файла базы на браузерный выбор и загрузку на сервер, а сохранение бэкапа — на скачивание файла из ответа сервера; проверить компиляцию wasmJs.
- [x] 5.5 Заменить буфер обмена и удалить `PlatformConfiguration`/Desktop-специфику, перенести точку входа Compose для браузера и заголовок/иконку вкладки (`index.html`, локализованный title); проверить сборку wasm-бандла.
- [x] 5.6 Проверить, что в `AlcoServer` и новых модулях нет плагинов Android и зависимостей Compose Desktop/Android; поиск по build-файлам и `libs.versions.toml`.

## 6. Статика сайта и объединение

- [x] 6.1 Перенести файлы AlcoSite `web/` в ресурсы сервера `site/` и добавить маршруты отдачи `/`, `/privacy.html`, `/terms.html` и их английских версий; проверить ответы 200 и совпадение содержимого.
- [x] 6.2 Настроить маршруты `/admin`, `/admin/app/` и `/admin/api/**` в общем `routing`; проверить отсутствие конфликтов с существующими маршрутами.
- [ ] 6.3 Собрать `shadowJar` и проверить локальный запуск: сайт, вход администратора, интерфейс и основные API-операции работают в браузере.

## 7. Документация и проверки

- [x] 7.1 Обновить `AGENTS.MD`: убрать Android/Desktop, описать модули `optimizer-web`/`optimizer-api`, серверный `ru.alcoserver.optimizer`, правила API, входа и конфига; проверить чтением, что нет устаревших путей.
- [x] 7.2 Запустить `openspec validate merge-optimizer-web-admin --strict` и убедиться, что замечаний нет.
- [x] 7.3 Запустить полную сборку сервера и `optimizer-web` (`./gradlew build`) и убедиться, что все тесты проходят.

## Workflow follow-up

- Заархивировать изменение после проверки на сервере и переноса спек.
