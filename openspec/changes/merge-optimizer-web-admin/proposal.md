# Proposal

## Why

Оптимизатор базы AlcoDbOptimizer сейчас поставляется как Android-приложение и JVM Desktop-приложение, то есть его нужно ставить на каждый компьютер. Его уже использует один администратор, а доступ к Firebase Admin SDK и локальной SQLite всё равно нужен на одном хосте. Удобнее держать оптимизатор на уже работающем сервере AlcoServer и открывать его в браузере.

## What Changes

- **BREAKING**: удаляются Android-цель и Android-приложение (`androidApp/`, `androidMain/`), Desktop-окно, трей и JVM-таргет (`jvmMain/`).
- Интерфейс оптимизатора собирается под браузер (Compose Multiplatform wasmJs) и открывается по пути `/admin` на сервере AlcoServer.
- Все три проекта объединяются в одном репозитории `AlcoServer`: data-слой оптимизатора (Firebase Admin, SQLite, файловые бэкапы) переносится в серверный модуль, статика AlcoSite — в ресурсы сервера, а UI и domain оптимизатора — в Gradle-модули `optimizer-api` и `optimizer-web`.
- Сервер AlcoServer отдаёт `/` (статику AlcoSite), `/admin` (вход), `/admin/app/` (wasm-интерфейс) и `/admin/api/**` (REST API оптимизатора).
- Доступ к `/admin` закрывается Google-входом через Firebase. Сервер проверяет ID-токен и сверяет email со списком администраторов.
- Список администраторов читается из внешнего файла рядом с jar (например `optimizer-admins.txt`), чтобы менять его на сервере без перепаковки jar. По умолчанию в списке `verushkinroman@gmail.com`.
- Сессия администратора хранится в httpOnly-cookie; API проверяет cookie и возвращает 401/403 без доступа.
- Каталог данных оптимизатора (SQLite-кэш, бэкапы пользователей, бэкапы локальной базы) задаётся в конфиге сервера и лежит на диске сервера. Старт с пустым кэшем; старую базу можно загрузить через интерфейс восстановления.
- «Сохранить бэкап в Downloads» и выбор файла базы заменяются браузерными действиями: скачивание файла из ответа сервера и загрузка файла на сервер.
- Спеки OpenSpec и `AGENTS.MD` переносятся в репозиторий `AlcoServer`; репозитории `AlcoDbOptimizer` и `AlcoSite` остаются архивом и больше не меняются.

## Capabilities

### New Capabilities

- `admin-access`: вход в `/admin` через Google (Firebase), список администраторов в файле рядом с jar, cookie-сессия, отдача wasm-интерфейса и защита `/admin/api/**`.

### Modified Capabilities

- `app-runtime`: запуск теперь один сервер Ktor и браузерный интерфейс вместо Android и Desktop; инициализация Firebase и service account на сервере; отдача статики AlcoSite и `/admin`; локализация и название приложения в браузерной вкладке; удалены требования окна Desktop и Android splash.
- `app-shell`: удалены требования к системным панелям Android и к окну Desktop; выбор файла в браузере, адаптация навигации к ширине окна браузера.
- `local-database-backup`: каталог данных и бэкапов на сервере; скачивание бэкапа в браузере вместо каталога Downloads; восстановление из загруженного на сервер файла.

## Impact

- Новый репозиторий-владелец: `AlcoServer` (Gradle-модули `optimizer-api`, `optimizer-web`, серверные пакеты `ru.alcoserver.optimizer.*`).
- Удаляются: `androidApp/`, `composeApp/src/androidMain/`, `composeApp/src/jvmMain/`, `composeApp/src/jvmTest/` (тесты переносятся), Desktop-зависимости Compose и Android-зависимости.
- Сервер: новые зависимости Ktor static content и multipart, Ktor-клиент для web, SQLDelight + JDBC SQLite, Firebase Admin, multiplatform-settings (серверная версия), Ktor client JS в wasm-модуле.
- Внешние файлы на сервере: `optimizer-admins.txt` (список администраторов) и каталог данных `optimizer/` (конфигурируются в `application.conf` / `application.local.conf`).
- UI: экраны, MVI и тексты почти без изменений; меняется слой data в веб-модуле (HTTP-клиент к `/admin/api`) и файловые действия (скачать/загрузить файл).
- Безопасность: service account и доступ к Admin SDK остаются только на сервере, в браузер не попадают.
