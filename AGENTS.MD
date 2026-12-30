# Архитектурный шаблон AlcoServer (Clean Architecture + MVI)

Обязательный гайд для ВСЕХ фич в этом репозитории. Содержит описание слоев, паттернов, соглашений и полные примеры кода. **Любая новая фича или доработка существующей обязана следовать этому шаблону**, чтобы весь код был консистентным.

Проект состоит из трёх Gradle-модулей:

- корневой модуль `AlcoServer` — Ktor-сервер: сайт `/`, страница входа `/admin`, REST API `/admin/api/**`, серверный оптимизатор `ru.alcoserver.optimizer`;
- `optimizer-api` — общие DTO REST API (Kotlin Multiplatform: JVM + wasmJs, `kotlinx.serialization`);
- `optimizer-web` — веб-интерфейс обслуживания `/admin/app/` (Kotlin Multiplatform wasmJs, Compose Multiplatform, Kodein).

Базовые пакеты: сервер и API — `ru.alcoserver` (`ru.alcoserver.admin`, `ru.alcoserver.routes`, `ru.alcoserver.optimizer`, `ru.alcoserver.optimizer.api`); веб-интерфейс — `com.alcodb.optimizer` (сохранён для перенесённого UI-кода).

Android- и Desktop-таргетов нет.

---

## 0. Железные правила (нарушения блокируют merge)

1. **Вся логика UI — в ViewModel.** Композитные экраны НЕ содержат бизнес-состояния и НЕ принимают решений. Любой диалог, выбор, фильтр, загрузка, флаг видимости живут в `State` и меняются только через `obtainEvent(Event)`.
2. **Запрещено** использовать `remember { mutableStateOf(...) }` / `var x by remember` для состояния, влияющего на бизнес-логику. Допустимо только для чисто декоративных вещей (например, `SnackbarHostState`, высота баннера, фокус).
3. **Запрещено** вызывать `Inject.instance()` из `@Composable` и из компонентов. ViewModel получает зависимости через DI-конструктор; compose получает ViewModel через `rememberViewModel()`/`rememberInstance()`, платформенные сервисы — через `rememberInstance()`. В `optimizer-web` DI построен на Kodein; сервер собирает зависимости вручную в `OptimizerEngine`.
4. **Компоненты stateless.** Все `@Composable` ниже уровня экрана принимают `state` + `onEvent: (XxxEvent) -> Unit` (или конкретные лямбды). Никакого доступа к ViewModel, никаких собственных корутин в компонентах.
5. **Одноразовые действия** — через `viewAction = XxxAction(...)` + `LaunchedEffect(action)` + `obtainEvent(ClearAction)`.
6. **Один файл — одна ответственность.** Экран разбивается на `XxxScreen.kt` (ViewModel + подписки) и `components/XxxScreenContent.kt` (контент) + отдельные компоненты; файлы не разрастаются.
7. **Вложенные фичи разрешены** (feature может содержать дочерние feature), если диалог/флоу относится только к родителю.
8. **Минимальная видимость (MANDATORY):** функции, свойства и классы — `private`, если используются только в одном файле; `internal`, если используются только в пределах своей фичи; `public` — только для реального кросс-фичевого публичного API. Никаких `public`-членов «на всякий случай».
9. **Дизайн-система — в Theme.kt.** Все цвета, шейпы и размеры, используемые в нескольких местах, ОБЯЗАНЫ быть объявлены в `Color.kt` / `Theme.kt` и использоваться через `MaterialTheme.colorScheme.xxx` / `MaterialTheme.shapes.xxx` / `MaterialTheme.spacing.xxx`. Запрещено:
   - `Color(0xFF...)` / `Color.Gray` / `Color.Black` / `Color.White` в composable-функциях (кроме vector path);
   - `RoundedCornerShape(N.dp)` в composable-функциях (кроме уникальных форм, используемых в одном месте);
   - захардкоженные `Spacer(Modifier.height(N.dp))` для размеров, повторяющихся ≥2 раз.
   - **Отступы — только токены `MaterialTheme.spacing` (MANDATORY).** Любое значение отступа (поле контейнера, `PaddingValues`, `Arrangement.spacedBy`, `Spacer(width/height)`) берётся из `MaterialTheme.spacing` (`xs = 4.dp`, `sm = 8.dp`, `md = 12.dp`, `lg = 16.dp`, `xxl = 32.dp`). Число вне шкалы токенов (2, 6, 14, 18, 24 и т.п.) в отступе — нарушение. Если нужного шага нет — добавляется токеном в `Spacing` (`Theme.kt`), а не числом на месте. Литералы допустимы только для не-отступов (например, ширина/высота компонента, форма иконки) и для нулевого поля у кромки окна.
10. **@Composable — только в compose-пакете (MANDATORY).** ВСЕ `@Composable`-функции ОБЯЗАНЫ быть объявлены в пакете, оканчивающемся на `.compose` — `feature_<name>/compose/` (включая вложенные sub-features) или `common/compose/`. Запрещено объявлять `@Composable` в пакетах `presentation/`, `domain/`, `data/`; каталог `components/` внутри `presentation/` — грубое нарушение.
11. **Запрещены полностью квалифицированные обращения к типам и функциям (MANDATORY).** Все классы, функции, enum-значения и константы из других пакетов в коде вызываются ТОЛЬКО через `import` + короткое имя. Запрещено писать полный путь пакета внутри выражений, например `com.alcodb.optimizer.common.domain.utils.Result.Success` — нужно `import com.alcodb.optimizer.common.domain.utils.Result` и `Result.Success`. То же касается типов в сигнатурах, `is`-проверок, вызовов top-level функций. Исключение — строковые литералы, где полное имя встречается как текст.
12. **Язык — русский (MANDATORY).** Все ответы агента пользователю, планы, отчёты, комментарии и ВСЕ артефакты OpenSpec (`proposal.md`, `design.md`, `tasks.md`, delta-спеки и main-спеки `openspec/specs/**/spec.md`) пишутся на русском языке. Требования и сценарии формулируются по-русски (`### Requirement: <русский текст>`, `#### Scenario: <русский текст>`). На английском остаются только структурные маркеры OpenSpec (`## Requirements`, `## ADDED/MODIFIED/REMOVED Requirements`, `### Requirement:`, `#### Scenario:`, `**WHEN**`/`**THEN**`, `**Reason**:`, `**Migration**:`, `FROM:`/`TO:`), ключевые слова SHALL/MUST, код, идентификаторы, имена файлов/путей, API и библиотек.
13. **Зеркальность операций с базой (MANDATORY).** Любая запись, удаление и восстановление данных в базе MUST выполняться одновременно в локальной базе и в удалённой Firebase, чтобы оба хранилища оставались согласованны. Исключение — полное восстановление базы из бэкапа: синхронизация с Firebase для него выполняется только если отмечен специальный чекбокс (по умолчанию выключен).

Подробности и примеры — ниже.

---

## 1. Общая архитектура

Проект построен на **Clean Architecture** с **MVI (Model-View-Intent)** в слое презентации.

```
┌─────────────────────────────────────────────────────┐
│                  Presentation (UI)                   │
│  ViewModel / State / Event / Action / @Composable    │
├─────────────────────────────────────────────────────┤
│                    Domain (Бизнес-логика)             │
│  Repository (интерфейсы) / Model / UseCase / Error   │
├─────────────────────────────────────────────────────┤
│                   Data (Реализации)                  │
│  RepositoryImpl / DataSource / DTO / Mappers         │
├─────────────────────────────────────────────────────┤
│                Common / Core (Инфраструктура)        │
│  DI / Platform / Utils / Compose-компоненты          │
└─────────────────────────────────────────────────────┘
```

### Слои (сверху вниз)

**1. Presentation (UI)** — `feature_xxx/compose/` + `feature_xxx/presentation/`
- Компоненты: `BaseSharedViewModel<State, Action, Event>`, `State` (data class), `Event` (sealed interface), `Action` (sealed interface), `@Composable` функции.
- Содержит только логику UI. Взаимодействует с Domain через репозитории или Use Case'ы.
- Зависит только от Domain (через интерфейсы).

**2. Domain (Бизнес-логика)** — `feature_xxx/domain/`
- Компоненты: `Repository` (интерфейсы), `UseCase`, `Model`, `Error`, `Dispatchers`.
- Не зависит от Presentation и Data слоев. Не имеет зависимостей на JVM/браузерные фреймворки/Ktor/Firebase.

**3. Data** — `feature_xxx/data/`
- Компоненты: `RepositoryImpl`, `DataSource`, `DTO`, мапперы.
- Реализует интерфейсы из Domain. Маппит DTO <-> Model.
- В `optimizer-web` data-слой — HTTP-клиент к `/admin/api/**` (`common/data/network/ApiClient.kt`, `Http*Repository`, `HttpFirestoreDataSource`) и мапперы `feature_scan/data/network/ApiMappers.kt`.
- В корневом модуле сервера data-слой оптимизатора (`ru.alcoserver.optimizer.feature_scan.data.*`, `ru.alcoserver.optimizer.common.data.*`) работает с Firebase Admin, SQLDelight и файлами каталога данных.

**4. Common / Core** — `common/`
- `core/di/` (Inject), `core/platform/` (PlatformConfiguration для веб-интерфейса), `presentation/utils/` (BaseSharedViewModel), `domain/utils/` (Result, Error, Dispatchers), `compose/` (общие UI).

### Взаимодействие модулей

```
Браузер (/admin/app/)
    │  HTTP + cookie admin_session
    ▼
optimizer-web (wasmJs Compose) ── DTO ──► optimizer-api
    │  /admin/api/** (JSON, multipart)
    ▼
AlcoServer (Ktor): AdminRoute → OptimizerEngine → Firebase Admin / SQLDelight / файлы data-dir
    │
    └── сайт `/` и статика из src/main/resources/site, вход `/admin` из src/main/resources/admin/index.html
```

---

## 2. Иерархия пакетов (Feature-first)

Каждая фича содержит все слои внутри одного пакета. `compose/`, `presentation/`, `domain/`, `data/` — на одном уровне. **ВСЕ `@Composable`-функции — только в `compose/`** (см. §0.10): в `presentation/` нет ни composable-функций, ни каталога `components/`.

```
feature_<name>/
├── compose/                    # @Composable экраны и UI-компоненты
│   ├── <Name>Screen.kt         # ТОЛЬКО ViewModel + подписки + диалоги
│   ├── components/             # <Name>ScreenContent.kt + отдельные компоненты
│   └── dialogs/                # диалоги экрана (если их несколько)
├── presentation/               # MVI компоненты
│   ├── <Name>ViewModel.kt
│   ├── coordinators/           # координаторы под-флоу (state + Result)
│   ├── di/                     # <Name>ViewModelModule
│   └── models/
│       ├── <Name>State.kt
│       ├── <Name>Event.kt
│       └── <Name>Action.kt (если требуется)
├── domain/                     # Domain слой
│   ├── di/                     # <Name>DomainModule
│   ├── repository/             # <Name>Repository.kt (композитный) + узкие контракты
│   ├── models/
│   ├── use_cases/
│   └── utils/                  # <Name>Error.kt
└── data/                       # Data слой
    ├── di/                     # <Name>DataModule
    ├── datasource/
    │   ├── <Name>DataSource.kt (композитный интерфейс)
    │   └── <Name>DataSourceImpl.kt
    ├── repository/             # <Name>RepositoryImpl (фасад) + роли
    └── models/                 # DTO фичи
```

### Вложенные фичи (sub-features)

Разрешены и поощряются, если дочерний флоу/диалог относится только к родителю:

- `feature_scan/feature_user_details/`
- `feature_scan/feature_lost_data_search/`

Каждая вложенная фича имеет собственную структуру `compose/presentation/domain/data` и собственные DI-модули.

Вложенная фича может не иметь UI: тогда в ней только `presentation/` (координатор машины состояний и его модели) и DI-модуль, а каталога `compose/` нет.

### Общий код (не привязанный к фичам)

```
common/
├── compose/
│   ├── components/              # общие UI-компоненты
│   ├── utils/                   # общие composable-утилиты
│   └── theme/                   # Color.kt, Theme.kt, дизайн-токены
├── core/
│   ├── di/Inject.kt
│   └── platform/                # PlatformConfiguration веб-интерфейса
├── data/
│   ├── datasource/              # контракты FirestoreDataSource/Auth/Registry + Http* в web
│   ├── network/                 # ApiClient (только optimizer-web)
│   └── models/                  # модели данных
├── domain/
│   ├── models/
│   ├── repository/
│   └── utils/                   # Result.kt, Error.kt, DataError.kt, Dispatchers.kt
├── presentation/utils/          # BaseSharedViewModel
└── compose/                     # общие UI-компоненты и тема
```

---

## 3. Ключевые компоненты

### 3.1. Result и Error — система обработки ошибок

`common/domain/utils/`

```kotlin
interface Error

sealed interface Result<out D, out E : Error> {
    data class Success<out D>(val data: D) : Result<D, Nothing>
    data class Error<out E : DomainError>(val error: E) : Result<Nothing, E>
}

inline fun <T, E : Error, R> Result<T, E>.map(map: (T) -> R): Result<R, E>
inline fun <T, E : Error> Result<T, E>.onSuccess(action: (T) -> Unit): Result<T, E>
inline fun <T, E : Error> Result<T, E>.onError(action: (E) -> Unit): Result<T, E>
fun <T> Result<T, Error>.getOrNull(): T?

typealias DomainError = Error
val EmptySuccessResult = Result.Success(Unit)
typealias EmptyResult<E> = Result<Unit, E>
```

Ошибки фичи — `enum`:

```kotlin
package com.alcodb.optimizer.feature_settings.domain.utils

enum class SettingsError : Error {
    ClearDataError,
    SaveNameError,
    FetchSettingsError,
}
```

Общие ошибки data-слоя живут в `common/domain/utils/DataError.kt`:

```kotlin
enum class DataError : Error {
    NotInitialized,
    InitializationError,
    ReadError,
    WriteError,
    DeleteError,
}
```

**Правила:**
- Все методы Domain, Data и DataSource возвращают `Result<T, Error>` или `EmptyResult<Error>`.
- Исключение — синхронные методы без I/O и без бизнес-результата (`isInitialized()`, `getReadCount()`, `resetReadCount()`): они остаются прямыми.
- DataSource оборачивает платформенные исключения в `DataError`; фича маппит их в свой `<Name>Error`.
- В ViewModel/координаторе результат обрабатывается через `.onSuccess { }` / `.onError { }`, трансформируется через `.map { }`.
- Для игнорирования данных — `.asEmptyDataResult()`; для чтения с fallback — `.getOrNull()`.

### 3.2. Dispatchers

```kotlin
interface Dispatchers {
    val main: CoroutineDispatcher
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
    val unconfined: CoroutineDispatcher
}
```

- Внедряется в репозитории, датасурсы и Use Case'ы через конструктор.
- Все IO-операции оборачиваются в `withContext(dispatchers.io) { ... }`.
- Регистрируется как `bindSingleton` в `commonDomainModule`.

### 3.3. BaseSharedViewModel

`common/presentation/utils/BaseSharedViewModel.kt`:

```kotlin
abstract class BaseSharedViewModel<State : Any, Action, Event>(initialState: State) : ViewModel() {
    fun viewStates(): StateFlow<State>                 // постоянное состояние экрана
    fun viewActions(): SharedFlow<Action?>             // одноразовые действия (replay=1, DROP_OLDEST)

    protected var viewState: State                     // viewState = viewState.copy(...)
    protected var viewAction: Action?                  // viewAction = SomeAction(...)
    protected fun withViewModelScope(block: suspend CoroutineScope.() -> Unit): Job

    abstract fun obtainEvent(viewEvent: Event)          // точка входа для ВСЕХ событий UI
}
```

### 3.4. Inject — обертка для Kodein-DI

```kotlin
object Inject {
    val di: DirectDI
    fun createDependencies(tree: DirectDI)
    fun isInitialized(): Boolean
    inline fun <reified T> instance(tag: Any? = null): T = di.instance(tag)
}
```

В `optimizer-web` DI инициализируется в `Main.kt`: `Inject.createDependencies(DI { import(webModule, allowOverride = true) }.direct)`. На сервере `Inject`/Kodein не используются — зависимости собирает `OptimizerEngine`.

---

## 4. MVI-паттерн (главный раздел!)

### 4.1. Компоненты

**State** — неизменяемый `data class`, описывающий ВСЁ состояние экрана и диалогов:

```kotlin
data class SettingsScreenState(
    val currentName: String = "",
    val currentEmail: String = "",
    val isLoading: Boolean = false,
    val openedShareDialog: Boolean = false,          // флаг видимости диалога
) : Any
```

**Event** — `sealed interface` для событий от UI, имена в прошедшем времени:

```kotlin
sealed interface SettingsScreenEvent {
    data object ClearAction : SettingsScreenEvent
    data object OnLogoutClick : SettingsScreenEvent
    data object OnShareClose : SettingsScreenEvent
    data class OnNameChanged(val name: String) : SettingsScreenEvent
    data class OnGoogleLoginResult(val idToken: String?) : SettingsScreenEvent
}
```

**Action** — `sealed interface` для одноразовых действий (снэкбар, навигация, открыть URI):

```kotlin
sealed interface SettingsScreenAction {
    data class ShowError(val error: Error) : SettingsScreenAction
    data object OpenAppSettings : SettingsScreenAction
}
```

### 4.2. Поток данных

```
UI ──(Event)──> ViewModel.obtainEvent()
                    │
                    ├── viewState = viewState.copy(...)   // обновление состояния
                    ├── withViewModelScope {               // асинхронная операция
                    │     repository.method()
                    │         .onSuccess { viewState = ... }
                    │         .onError { viewAction = ShowError(it) }
                    │}
                    │
                    ├── viewState ──(StateFlow)──> UI (рекомпозиция)
                    └── viewAction ──(SharedFlow)──> UI (LaunchedEffect)
```

### 4.3. Правила MVI (обязательные)

1. **Вся логика — внутри `obtainEvent()`** (через приватные методы-обработчики). Никакой логики в Compose.
2. **Изменение состояния** — только `viewState = viewState.copy(...)`. Иммутабельность.
3. **Одноразовые действия** — `viewAction = SomeAction(...)`.
4. После обработки `Action` в UI — вызвать `obtainEvent(ClearAction)`.
5. **Асинхронность** — только через `withViewModelScope { }`.
6. **Compose-функции не имеют доступа к ViewModel** — только `state` + `onEvent`.
7. **Диалоги и глобальные окна** (уведомления, подтверждения, детали) управляются флагами в `State` и событиями `Event`. НЕ локальным `remember` и НЕ синглтонами, доступными из compose.
8. Если одно и то же окно показывается с нескольких экранов, каждый экран держит свой флаг видимости в своём `State`, а сам диалог остается stateless-компонентом в фиче, которой он принадлежит.
9. **Нельзя** хранить бизнес-состояние в `remember`/`mutableStateOf`/глобальных синглтонах для чтения в compose; состояние приходит только из `viewStates()`.
10. **Никаких захардкоженных строк в UI.** Все тексты, видимые пользователю (заголовки, кнопки, подписи, описания, пустые состояния, snackbar, диалоги), берутся ТОЛЬКО из Compose Resources (`values/strings.xml` + `values-ru/strings.xml`) через `stringResource()`. Запрещено вставлять литералы в `Text(...)`, `title = "..."`, `captionText = "..."` и т.п. Строковые литералы в коде допустимы только для: логов, дебаг-сообщений, ключей/тэгов, динамических значений (числа, даты, email), имён классов/констант. Новый ключ добавляется в ОБА локаля (default + `values-ru`); ключ, оставшийся без перевода, — баг.
11. **Форматированные строки — только через formatArgs (MANDATORY).** Композитный код получает тексты с плейсхолдерами через `stringResource(Res.string.<key>, arg1, arg2, ...)`. Compose Multiplatform поддерживает ТОЛЬКО позиционные плейсхолдеры `%N$s` и `%N$d`; формы с точностью, шириной, флагами или float-конверсией (`%1$.0f`, `%1.2f`, `%1$020d`) запрещены — CMP не распознаёт их и выводит буквальным текстом. Целые числа передаются как `Int` через `%N$d`. Ручной `.replace(...)` плейсхолдеров допустим ТОЛЬКО в не-composable коде (ViewModel, domain, data), где `stringResource()` невызываем.

### 4.4. Пример ViewModel

```kotlin
class SettingsScreenViewModel(
    private val settingsRepository: SettingsScreenRepository,
    private val authRepository: AuthRepository,
    private val dispatchers: Dispatchers,
) : BaseSharedViewModel<SettingsScreenState, SettingsScreenAction, SettingsScreenEvent>(
    initialState = SettingsScreenState()
) {
    override fun obtainEvent(viewEvent: SettingsScreenEvent) {
        when (viewEvent) {
            SettingsScreenEvent.ClearAction -> viewAction = null
            SettingsScreenEvent.OnLogoutClick -> onLogout()
            SettingsScreenEvent.OnShareClose -> viewState = viewState.copy(openedShareDialog = false)
            is SettingsScreenEvent.OnNameChanged -> onNameChanged(viewEvent.name)
            is SettingsScreenEvent.OnGoogleLoginResult -> onLogin(viewEvent.idToken)
        }
    }

    private fun onLogout() {
        withViewModelScope {
            authRepository.logout()
                .onSuccess { viewAction = SettingsScreenAction.OpenAppSettings }
                .onError { viewAction = SettingsScreenAction.ShowError(it) }
        }
    }

    private fun onNameChanged(name: String) {
        viewState = viewState.copy(currentName = name)
        withViewModelScope {
            settingsRepository.saveName(name)
                .onError { viewAction = SettingsScreenAction.ShowError(it) }
        }
    }
}
```

---

## 5. Композиция экрана (Screen / Content / components)

### 5.1. `XxxScreen.kt` — ТОЛЬКО ViewModel + подписки

Файл экрана содержит: получение ViewModel, подписку на `state`/`action`, обработку `action` через `LaunchedEffect`, размещение диалогов. **Без UI-логики и без `remember` бизнес-состояния.**

```kotlin
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val viewModel: SettingsScreenViewModel by rememberViewModel()
    val state by viewModel.viewStates().collectAsStateWithLifecycle()
    val action by viewModel.viewActions().collectAsStateWithLifecycle()

    LaunchedEffect(action) {
        action?.let { action ->
            when (action) {
                is SettingsScreenAction.ShowError -> showError(snackbarHostState, action.error)
                SettingsScreenAction.OpenAppSettings -> openAppSettings(platformConfiguration)
            }
            viewModel.obtainEvent(SettingsScreenEvent.ClearAction)
        }
    }

    Scaffold(...) {
        SettingsScreenContent(
            state = state,
            onEvent = viewModel::obtainEvent,
        )
    }

    if (state.openedDeleteAccountDialog) { DeleteAccountDialog(...) }
}
```

### 5.2. `components/XxxScreenContent.kt` — контент экрана

Принимает `state`, `onEvent` и несколько UI-параметров. Рисует сетку/список и расставляет компоненты. **Не знает о ViewModel.**

```kotlin
@Composable
internal fun SettingsScreenContent(
    state: SettingsScreenState,
    onEvent: (SettingsScreenEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(...) {
        item(key = "account") { AccountCard(state.loggedUser, onEvent) }
        item(key = "settings") { SettingsCard(state, onEvent) }
    }
}
```

### 5.3. Отдельные компоненты

Каждый компонент — отдельный файл (`components/AccountCard.kt`, `components/ThemeCard.kt`, ...). Диалоги — в `dialogs/`. Один файл = одна ответственность.

---

## 6. Репозитории и DataSource

- **Репозиторий (Domain):** контракт данных фичи. Большой контракт дробится на узкие интерфейсы по ответственности, а основной `<Name>Repository` становится композитом без собственных членов.
- **DataSource (Data):** интерфейс + реализация источника. Возвращает `Result`, не бросает исключения наружу; ошибки платформы маппятся в `DataError`.
- **Impl Репозитория (Data):** фасад, который держит роли и делегирует им вызовы. Собственной логики в фасаде нет.

### 6.1. Композитный контракт

```kotlin
interface ScanRepository :
    ScanSessionRepository,
    UserDeletionRepository,
    BackupRepository,
    RegistryCleanupRepository,
    AuthCleanupRepository,
    LostDataSearchRepository
```

Каждый узкий интерфейс объявляется в отдельном файле `domain/repository/` и содержит только методы своей ответственности. Потребитель (координатор/UseCase) принимает узкий интерфейс, а не весь композит, если ему нужна одна группа операций.

### 6.2. Фасад и роли реализации

```kotlin
class ScanRepositoryImpl(
    scanDataSource: ScanDataSource,
    firestoreDataSource: FirestoreDataSource,
    localStorageDataSource: LocalStorageDataSource,
    dispatchers: Dispatchers,
) : ScanRepository {
    private val state = ScanStateStore(localStorageDataSource)
    private val runner = ScanRunner(/* ... */)
    private val deletion = UserDeletionService(/* ... */)

    override suspend fun startScan(maxReads: Int): EmptyResult<Error> = runner.startScan(maxReads)
    override suspend fun deleteUser(userId: String, isAnonymous: Boolean): EmptyResult<Error> =
        deletion.deleteUser(userId, isAnonymous)
}
```

Правила:
1. Фасад содержит только делегирующие однострочники и создание ролей; любая логика — в роли.
2. Роли живут в `data/repository/` и имеют `internal`-видимость. Одна роль — одна ответственность (сканирование, удаление, бэкапы, реестр, Auth, поиск).
3. Общее состояние (прогресс, списки, флаги) живёт в одном `internal`-классе состояния (`ScanStateStore`), роли не держат собственных копий.
4. Общие зависимости (провайдер коллекций, детектор, файловое хранилище бэкапов) — отдельные классы, а не приватные методы фасада.
5. Если роль начинает отвечать за два сценария или разрастается — дробится дальше, а не подавляется.

Мапперы DTO <-> Model — extension-функции в пакете DTO: `.toModel()`, `.toDto()`.

---

## 7. UseCase'ы и координаторы (опционально)

### 7.1. UseCase

Используется, если логика переиспользуется в нескольких ViewModel или слишком сложна для репозитория.

```kotlin
class GetContacts(private val repository: ShareRepository) {
    suspend operator fun invoke(mail: String): Result<ContactsResult, Error> = coroutineScope {
        // ...
    }
}
```

Правила: класс с `operator fun invoke()` (один публичный метод); зависит только от репозиториев; регистрируется в DI через `bindProvider`/`bindSingleton`.

### 7.2. Координатор под-флоу

Если ViewModel разрастается (диалог с собственной машиной состояний, отдельный сценарий восстановления/поиска/очистки), его под-флоу выносится в `presentation/coordinators/`.

```kotlin
internal class RestoreCoordinator(
    private val repository: BackupRepository,
) {
    fun show(state: ScanScreenState, entries: List<BackupEntry>): ScanScreenState =
        state.copy(isRestoreDialogVisible = true, backupEntries = entries)

    fun dismiss(state: ScanScreenState): ScanScreenState =
        state.copy(isRestoreDialogVisible = false)

    suspend fun restore(entry: BackupEntry): EmptyResult<Error> = repository.restoreUser(entry)
}
```

Правила:
1. Координатор **stateless**: не хранит `State`, не создаёт flow и не держит `viewModelScope`. Он принимает текущий `State` и возвращает новый.
2. Асинхронные методы координатора возвращают `Result`; ViewModel сам вызывает их во `withViewModelScope { }` и обновляет `viewState`.
3. ViewModel остаётся единственным владельцем состояния и единственным местом, где эмитятся `Action`; координатор может эмитить только `Result`/модели.
4. Координатор зависит только от узкого репозиторного контракта.
5. Всё, что относится к одному диалогу/сценарию, живёт в его координаторе; ViewModel содержит только диспетчеризацию `when (event)` и запуск координатора.

---

## 8. DI (Kodein в optimizer-web, ручная сборка на сервере)

### 8.1. Веб-интерфейс (`optimizer-web`)

DI-модуль веб-интерфейса — `optimizer-web/src/commonMain/kotlin/com/alcodb/optimizer/feature_scan/di/WebModule.kt` (`webModule`). Точка входа `wasmJsMain/.../Main.kt` создаёт граф и передаёт его в `Inject`:

```kotlin
fun main() {
    Inject.createDependencies(DI { import(webModule, allowOverride = true) }.direct)
    ComposeViewport(document.body!!) {
        AlcoDbOptimizerApp()
    }
}
```

```kotlin
val webModule = DI.Module("WebModule") {
    bindSingleton<PlatformConfiguration> { PlatformConfiguration(apiBaseUrl = currentOrigin()) }
    bindSingleton<ApiClient> {
        ApiClient(
            baseUrl = currentOrigin(),
            http = HttpClient { install(ContentNegotiation) { json(apiJson) } },
        )
    }
    bindSingleton<ScanRepository> { HttpScanRepository(instance()) }
    bindSingleton<LocalDatabaseBackupRepository> { HttpLocalDatabaseBackupRepository(instance()) }
    bindProvider { RestoreViewModel(backupRepository = instance(), databaseBackup = instance()) }
    bindProvider {
        ScanViewModel(
            scanRepository = instance(),
            remoteCopy = RemoteDocumentCopyCoordinator(instance(), instance()),
            databaseBackup = instance(),
            initFirebase = { /* dataSource.initialize() */ },
        )
    }
}
```

### 8.2. Сервер (`AlcoServer`)

Kodein на сервере не используется. Все зависимости серверного оптимизатора собираются вручную в `src/main/kotlin/ru/alcoserver/optimizer/OptimizerEngine.kt` (`dataDir`, `firebaseConfigPath`, `OptimizerSettings`, `DatabaseDriver`, `FirestoreDataSourceImpl`, `ScanRepositoryImpl`, `ScanCacheRepositoryImpl`, `LocalDatabaseBackupRepositoryImpl`). Серверные маршруты получают готовый `OptimizerEngine` параметром `adminRoute(engine, sessions, registry, verifyToken)`; в `Application.kt` `OptimizerEngine` создаётся один раз и закрывается в `ApplicationStopped`.

### 8.3. Правила DI

- `bindSingleton` — для тяжелых объектов (HttpClient, `ApiClient`, `PlatformConfiguration`, репозитории, источники данных).
- `bindProvider` — для объектов с состоянием (ViewModel).
- `instance()` — получение зависимости из графа внутри модуля Kodein.
- `Inject.instance()` — только в статическом контексте вне compose (например, в `Main.kt`), НЕ в `@Composable`.
- Запрещены циклические зависимости.

---

## 9. Compose UI — правила

- **Пакет: все `@Composable`-функции объявляются ТОЛЬКО в `compose/`-пакете** — `feature_<name>/compose/` (включая sub-features) или `common/compose/`. Запрещено в `presentation/`, `domain/`, `data/` (см. §0.10).
- `collectAsStateWithLifecycle()` для `viewStates()` и `viewActions()`.
- `LaunchedEffect(action)` для обработки одноразовых действий + `obtainEvent(ClearAction)`.
- State Hoisting: компоненты получают `State` и лямбды, а не ViewModel.
- Ресурсы: `org.jetbrains.compose.resources.stringResource()` / `painterResource()`, не Android `R.` и не JVM-ресурсы. После добавления ключа в `strings.xml` (в оба локаля) достаточно добавить импорт сгенерированного ресурса: `import alcodboptimizer.composeapp.generated.resources.Res`, `import alcodboptimizer.composeapp.generated.resources.<key_name>` и `import org.jetbrains.compose.resources.stringResource`. Если после добавления ресурса не компилируется — причина почти всегда в отсутствующем импорте.
- **Форматированные строки:** в composable тексты с плейсхолдерами резолвятся только через `stringResource(Res.string.<key>, args)` для `%N$s` / `%N$d`; `.replace(...)` внутри composable не используется. Другие формы (`%1$.0f`, `%1.2f`) CMP не поддерживает и выводит как есть; числа — через `%N$d` + `Int`. Подробно: §4.3.11.
- **Владение ресурсами и контекстом — только compose-слой (MANDATORY).** Запрещено в `domain/`, `presentation/`, `data/` и в некомпозитных файлах `commonMain`: `Res.*`, `StringResource`, `DrawableResource`, `ImageVector`, ссылки на Material Icons (`androidx.compose.material.icons.*`), а также `android.content.Context` / `ComponentActivity` / `LocalContext`. Домен хранит только типизированные ключи, а соответствие «ключ → ресурс/вектор» выражается композитными мапперами в `compose/`-пакете фичи. В `optimizer-web` платформенные вызовы браузера (файл, буфер обмена, скачивание, выход) инкапсулированы в `actual`-реализациях `wasmJsMain` (`*.wasmJs.kt`) и `PlatformConfiguration`; `commonMain` не обращается к DOM и `java.*` напрямую.
- Общий компонент для нескольких экранов — в `common/compose/base_components/` (базовые элементы: кнопки, карточки, диалоги, поля, чипы, индикаторы) или `common/compose/components/` (составные: топбар, заголовки); общие composable-утилиты — в `common/compose/utils/`.
- **Отступы — через `MaterialTheme.spacing` (MANDATORY).** Подробности в §0.9: поля, `PaddingValues`, `spacedBy` и `Spacer` берут значения из `MaterialTheme.spacing`; число вне шкалы токенов в отступе — нарушение.
- UI-эффекты без ViewModel: `SnackbarHostState`, высота баннера (`onHeightChanged`), фокус — допустимы в `remember`, т.к. они декоративные, но они не принимают бизнес-решений.
- **Диалоги управляются state/event.** Новый диалог — stateless-компонент в `compose/dialogs/`, видимость — флагом в `State`, закрытие — `Event`. Не открывать диалог из `remember`-флага.
- **Контраст и консистентность UI в обеих темах (MANDATORY).** Текст, лежащий на кастомной цветной подложке, ОБЯЗАН иметь явный `color` из токенов (`MaterialTheme.colorScheme...`). Нельзя полагаться на дефолтный `LocalContentColor` (в тёмной теме он может сделать текст невидимым). Контейнер текст-полей — `Color.Transparent` в обеих темах. Общие визуальные компоненты используются с их дефолтными темизированными цветами; запрещены локальные перебивки `containerColor`/`contentColor`, ломающие консистентность.
- **Ошибки показывает то окно, где произошло действие.** Диалог не полагается на снэкбар экрана под ним; сообщение рисуется в том же окне.
- **Использовать только общие компоненты и токены темы (MANDATORY).** Экраны и диалоги строятся из компонентов `common/compose/base_components/` и `common/compose/components/` вместо прямых Material3-элементов (`Button`, `Card`, `AlertDialog`, `OutlinedTextField`, `FilterChip`, `TopAppBar`, индикаторы) и используют токены темы вместо локальных стилей.

---

## 10. Платформенная интеграция, API, вход и конфиг

### 10.1. expect/actual в `optimizer-web`

```
optimizer-web/src/
├── commonMain/kotlin/com/alcodb/optimizer/
│   ├── common/core/platform/PlatformConfiguration.kt      # expect: logoutAndRedirect, downloadUrl, currentOrigin
│   ├── common/compose/utils/ClipboardUtils.kt             # expect: copyTextToClipboard
│   ├── feature_scan/compose/FilePicker.kt                 # expect: rememberBackupFilePickerLauncher
│   ├── feature_scan/data/network/ApiMappers.kt            # DTO ↔ domain
│   └── feature_scan/di/WebModule.kt
└── wasmJsMain/
    ├── kotlin/com/alcodb/optimizer/Main.kt                # ComposeViewport + Kodein
    ├── kotlin/.../common/core/platform/PlatformWeb.kt     # @JsFun: logout, downloadUrl, window.location.origin
    ├── kotlin/.../common/compose/utils/ClipboardUtils.wasmJs.kt
    ├── kotlin/.../feature_scan/compose/FilePicker.wasmJs.kt  # input file + FileReader → base64
    └── resources/index.html + icon.svg                    # заголовок вкладки по языку, иконка
```

- Для каждого `expect` есть ровно один `actual` в `wasmJsMain`; файлы `actual` именуются по шаблону `ИмяФайла.wasmJs.kt`.
- В `commonMain` запрещено использовать `java.*` (включая `java.io.File`); файлы бэкапа передаются как `BackupFile(name, bytes)` из `feature_scan/domain/models/BackupFile.kt`.
- Браузерные вызовы (скачивание файла, буфер обмена, выход, origin) делаются через `@JsFun` (`import kotlin.JsFun`, `import kotlin.js.ExperimentalWasmJsInterop`). Выход вызывает `POST /admin/api/auth/logout` и переводит окно на `/admin`.
- Браузерный выбор файла (`FilePicker.wasmJs.kt`) читает файл через `FileReader.readAsDataURL` и декодирует base64 в `ByteArray`; загрузка на сервер идёт multipart-запросом в `/admin/api/database/validate-upload` и `/admin/api/database/restore-upload`.
- Скачивание бэкапа открывает `/admin/api/database/backup/download` (сервер отдаёт `Content-Disposition: attachment; filename="optimizer_backup_<timestamp>.db"`).
- В `index.html` заголовок вкладки локализован скриптом: `Алко Календарь - Обслуживание` для русского языка браузера, иначе `Alco Calendar - Service`; иконка — `/admin/app/icon.svg`.
- `PlatformConfiguration` в вебе — простая data class (`apiBaseUrl`), без `PlatformSDK`; UI получает её через `rememberInstance()`.

### 10.2. REST API оптимизатора

- Все DTO запросов/ответов лежат в `optimizer-api/src/commonMain/kotlin/ru/alcoserver/optimizer/api/OptimizerApiModels.kt`. Новый endpoint → добавить DTO в `optimizer-api`, маршрут в `src/main/kotlin/ru/alcoserver/routes/Admin*ApiRoute.kt`, мапперы в `routes/OptimizerApiMappers.kt` (сервер) и `optimizer-web/.../data/network/ApiMappers.kt` (веб).
- Маршруты `/admin/api/**` собираются в `AdminRoute.kt` из `adminAuthRoutes`, `adminScanApiRoutes`, `adminCacheApiRoutes`, `adminDatabaseApiRoutes`, `adminFirestoreApiRoutes`. Все, кроме `/admin/api/auth/session`, требуют cookie-сессию администратора: без неё — `401 {"error":"Unauthorized"}`.
- Ошибки операций возвращаются HTTP 500 с телом `{"error":"<ИмяОшибки>"}` (enum `ScanError`/`DataError`); веб маппит имя обратно в доменную ошибку в `ApiClient.kt`.
- Загрузка файла базы — `multipart/form-data` (поле `file`), временный файл удаляется в `finally`. Скачивание бэкапа — отдельный GET с `Content-Disposition: attachment`.
- Контракт данных между локальной базой и Firebase зеркален (см. §0.13): запись/удаление/восстановление выполняется в обоих хранилищах; полное восстановление из бэкапа синхронизируется с Firebase только при явном флаге `syncToFirebase=true`.

### 10.3. Вход и доступ к админке

- Список администраторов читает `AdminRegistry` из файла `optimizer.admins-file` (по умолчанию `optimizer-admins.txt` рядом с рабочей директорией jar). Файл перечитывается при каждой проверке; строки `#` — комментарии; сравнение email без учёта регистра; пустой/отсутствующий файл → `verushkinroman@gmail.com`.
- `POST /admin/api/auth/session` принимает `{"idToken":"..."}`, проверяет Firebase ID-токен и выдаёт cookie `admin_session` (`HttpOnly; SameSite=Lax; Path=/admin; Max-Age=604800`, `Secure` при HTTPS). Админ — 200 и cookie, чужой email — 403, плохой токен — 401.
- `POST /admin/api/auth/logout` удаляет сессию и cookie. После выхода API отвечает 401.
- `/admin` и `/admin/` отдают статическую страницу входа `src/main/resources/admin/index.html` (Firebase JS SDK compat, Google-провайдер, только публичная конфигурация проекта `alcocalendar`; секретов в HTML быть не должно).
- `/admin/app/**` и `/admin/app/` без действующей сессии перенаправляют на `/admin` (302), с сессией отдают wasm-бандл из `src/main/resources/admin/app/`.
- `siteRoute()` отдаёт статику AlcoSite из `src/main/resources/site/`: `/`, `/index.html`, `/index.html.en`, `/privacy.html`, `/terms.html`, `/privacy.html.en`, `/terms.html.en`, `/app-ads.txt`, `/css`, `/js`, `/img`, `/.well-known`.

### 10.4. Конфигурация сервера

- `src/main/resources/application.conf`, раздел `optimizer`:
  - `data-dir` (env `OPTIMIZER_DATA_DIR`, по умолчанию `optimizer`) — каталог данных: `optimizer.db`, `backups/` (JSON-бэкапы пользователей), `uploads/` (временные и скачанные файлы), `optimizer.db.auto.bak`, `optimizer.db.manual.bak`;
  - `admins-file` (env `OPTIMIZER_ADMINS_FILE`, по умолчанию `optimizer-admins.txt`) — внешний список администраторов.
- Настройки прогресса сканирования и метаданные бэкапов хранятся в `OptimizerSettings` (`<data-dir>/optimizer.properties`), а не в платформенном `Settings`.
- Firebase Admin инициализируется из `firebase.config.path` (env `FIREBASE_CONFIG_PATH`); при отсутствии ключа сервер стартует, но операции с Firebase возвращают ошибку `FirebaseNotInitialized`.
- `build.gradle.kts` корня: задача `copyOptimizerWeb` зависит от `:optimizer-web:wasmJsBrowserDistribution`, очищает и копирует бандл в `src/main/resources/admin/app/` перед `processResources`.
- В `optimizer-web` для wasmJs отключён yarn (`kotlin.js.yarn=false`, `kotlin.wasm.yarn=false` в `gradle.properties`, `.yarnrc` с npmjs registry); сборка использует npm.

---

## 11. Полный пример новой фичи

### Структура

```
feature_new_feature/
├── compose/
│   ├── NewFeatureScreen.kt
│   ├── components/
│   │   ├── NewFeatureScreenContent.kt
│   │   └── NewFeatureItem.kt
│   └── dialogs/
├── presentation/
│   ├── di/NewFeatureViewModelModule.kt
│   ├── models/
│   │   ├── NewFeatureState.kt
│   │   └── NewFeatureEvent.kt
│   └── NewFeatureViewModel.kt
├── domain/
│   ├── di/NewFeatureDomainModule.kt
│   ├── repository/NewFeatureRepository.kt
│   ├── models/
│   └── utils/NewFeatureError.kt
└── data/
    ├── di/NewFeatureDataModule.kt
    ├── datasource/NewFeatureDataSource.kt (+ Impl)
    └── models/
```

### Код

```kotlin
// State
data class NewFeatureState(
    val items: List<NewFeatureData> = emptyList(),
    val isLoading: Boolean = false,
) : Any

// Event
sealed interface NewFeatureEvent {
    data object ClearAction : NewFeatureEvent
    data object OnRefresh : NewFeatureEvent
    data class OnItemClicked(val id: String) : NewFeatureEvent
}

// Action
sealed interface NewFeatureAction {
    data class ShowError(val error: Error) : NewFeatureAction
}

// Error
enum class NewFeatureError : Error { FetchError, SaveError }

// ViewModel
class NewFeatureViewModel(
    private val repository: NewFeatureRepository,
    private val dispatchers: Dispatchers,
) : BaseSharedViewModel<NewFeatureState, NewFeatureAction, NewFeatureEvent>(
    initialState = NewFeatureState()
) {
    init { loadItems() }

    override fun obtainEvent(viewEvent: NewFeatureEvent) {
        when (viewEvent) {
            NewFeatureEvent.ClearAction -> viewAction = null
            NewFeatureEvent.OnRefresh -> loadItems()
            is NewFeatureEvent.OnItemClicked -> handleItemClick(viewEvent.id)
        }
    }

    private fun loadItems() {
        viewState = viewState.copy(isLoading = true)
        withViewModelScope {
            repository.getItems()
                .onSuccess { viewState = viewState.copy(items = it, isLoading = false) }
                .onError {
                    viewState = viewState.copy(isLoading = false)
                    viewAction = NewFeatureAction.ShowError(it)
                }
        }
    }

    private fun handleItemClick(id: String) { /* ... */ }
}

// Экран
@Composable
fun NewFeatureScreen(modifier: Modifier = Modifier) {
    val viewModel: NewFeatureViewModel by rememberViewModel()
    val state by viewModel.viewStates().collectAsStateWithLifecycle()
    val action by viewModel.viewActions().collectAsStateWithLifecycle()

    LaunchedEffect(action) {
        action?.let {
            when (it) { is NewFeatureAction.ShowError -> { /* показать ошибку */ } }
            viewModel.obtainEvent(NewFeatureEvent.ClearAction)
        }
    }

    NewFeatureScreenContent(state = state, onEvent = viewModel::obtainEvent)
}
```

---

## 12. Чек-лист новой фичи

- [ ] Пакет `feature_<name>` с подпакетами `compose`, `presentation`, `domain`, `data` (для веб-фич `optimizer-web/src/commonMain/kotlin/com/alcodb/optimizer`, для серверных данных — `src/main/kotlin/ru/alcoserver/optimizer`).
- [ ] Новые DTO API — только в `optimizer-api` (`ru.alcoserver.optimizer.api`), с маршрутом `/admin/api/**` и мапперами DTO ↔ domain в серверном и веб-слое.
- [ ] `sealed interface <Name>Event` (события UI, имена в прошедшем времени).
- [ ] `data class <Name>State : Any` — ВСЁ состояние экрана и диалогов.
- [ ] `sealed interface <Name>Action` (одноразовые действия, опционально).
- [ ] `enum <Name>Error : Error`.
- [ ] `<Name>Repository` — композитный интерфейс из узких контрактов в `domain/repository/`.
- [ ] `<Name>DataSource` (+ impl) в data; при разрастании — композитный интерфейс из узких контрактов, все методы возвращают `Result` (кроме чистых геттеров).
- [ ] `class <Name>RepositoryImpl` в data — фасад с делегированием ролям (`internal`-классы в `data/repository/`).
- [ ] `class <Name>ViewModel : BaseSharedViewModel<...>` — только диспетчеризация событий и оркестрация.
- [ ] Под-флоу с собственной машиной состояний вынесены в `presentation/coordinators/` (stateless, возвращают `State`/`Result`).
- [ ] DI-модули/сборка зависимостей: в `optimizer-web` — `webModule` + `Inject.createDependencies(DI { import(webModule) }.direct)` в `Main.kt`; на сервере — ручная сборка в `OptimizerEngine` и подключение маршрутов в `AdminRoute`.
- [ ] `@Composable` экран с подписками state/action + `LaunchedEffect(action)` + `ClearAction`.
- [ ] `components/<Name>ScreenContent.kt` + отдельные компоненты; диалоги — через state/event.
- [ ] Нет `remember` для бизнес-состояния; нет `Inject.instance()` в compose.
- [ ] Все IO-операции в `withContext(dispatchers.io)`.
- [ ] Все методы возвращают `Result<T, Error>`.
- [ ] Мапперы DTO <-> Model.
- [ ] Видимость: `private` для одного файла, `internal` в пределах фичи, `public` только для кросс-фичевого API.
- [ ] Все `@Composable`-функции — в `compose/`-пакете (фичи или `common/compose/`); ни одной в `presentation/domain/data`.
- [ ] Нет захардкоженных пользовательских строк: все тексты — в `values/strings.xml` и `values-ru/strings.xml`.
- [ ] Нет полных имён пакетов в выражениях — только `import` + короткое имя.
- [ ] Цвета, шейпы и повторяющиеся размеры — из `Theme.kt`/`Color.kt`.
- [ ] Отступы — только из `MaterialTheme.spacing`.
- [ ] Нет прямых Material-компонентов (`Button`, `Card`, `AlertDialog`, `OutlinedTextField`, `FilterChip`, `TopAppBar`, индикаторы) — только общие `App*`-компоненты.
- [ ] Диалоги фичи открываются только через `AppDialog`/`AppConfirmDialog` (или аналог общего компонента).

---

## 13. Проверки перед PR

- **Таймауты сборки и синхронизации — не больше 2 минут (MANDATORY).** Запущенные команды сборки, тестов и синхронизации проекта (Gradle, IDE sync, CLI-команды) не должны висеть дольше 2 минут: ставьте таймаут команды не более 120 секунд. Если за 2 минуты операция не завершилась — остановите её и разберитесь в причине, а не ждите дольше.

- [ ] `./gradlew :test` — тесты сервера (включая перенесённые тесты оптимизатора, миграции SQLDelight и маршруты `AdminRoute`).
- [ ] `./gradlew :optimizer-web:wasmJsBrowserTest` — тесты веб-интерфейса (ViewModel, координаторы, HTTP-клиент на MockEngine).
- [ ] `./gradlew :optimizer-web:compileKotlinWasmJs` и `:optimizer-api:compileKotlinJvm :optimizer-api:compileKotlinWasmJs` — оба KMP-модуля компилируются.
- [ ] `./gradlew build` — полная сборка: сервер, `shadowJar`, `optimizer-api`, wasm-бандл `optimizer-web` и копирование его в ресурсы сервера. Полная wasm-сборка может занимать больше 2 минут; запускайте её в фоне/с увеличенным лимитом и проверяйте лог, не оставляя команду без таймаута.
- [ ] `./gradlew tasks --all` — модель задач Gradle создаётся без ошибок (проверка синхронизации IDE).
- [ ] `openspec validate --all` — если менялись спеки или change.
- [ ] Проверить, что в build-файлах и `gradle/libs.versions.toml` нет Android-плагинов/зависимостей Compose Desktop/Android: проект использует только Ktor-сервер (JVM) и `optimizer-web` (wasmJs).
- [ ] Изменения не коммитятся и не пушутся без явного запроса пользователя.

`detekt` в репозитории сейчас не подключён. Если он будет добавлен, правила сложности и baseline настраиваются отдельным change; при этом новые классы и интерфейсы дробятся, а не подавляются.

---

## 14. Стиль кода — сводка

| Элемент | Соглашение |
|---------|-----------|
| **State** | `data class` с default-значениями, implements `Any` |
| **Event** | `sealed interface`, имена в прошедшем времени (`Clicked`, `Loaded`, `Selected`) |
| **Action** | `sealed interface`, имена-существительные (`ShowError`, `NavigateTo`) |
| **ViewModel** | extends `BaseSharedViewModel<State, Action, Event>` |
| **Repository** | композитный интерфейс в domain + узкие контракты; impl-фасад в data |
| **DataSource** | интерфейс + impl в data; методы возвращают `Result` |
| **Роль data-слоя** | `internal`-класс в `data/repository/`, одна ответственность, общее состояние — в store |
| **UseCase** | класс с `operator fun invoke()` |
| **Координатор** | stateless `internal`-класс в `presentation/coordinators/`; `State` → новый `State`, async → `Result` |
| **Error** | enum implements `Error` interface |
| **DI модуль** | `optimizer-web`: `val webModule = DI.Module("WebModule") { }`; сервер: `OptimizerEngine` без Kodein |
| **Мапперы** | extension-функции: `.toModel()`, `.toDto()` |
| **Пакеты** | сервер: `ru.alcoserver.*` (`admin`, `routes`, `optimizer`); веб: `com.alcodb.optimizer.*` (`feature_scan`, `common`); API DTO: `ru.alcoserver.optimizer.api` |
| **Layout-папки** | Во feature: `compose/`, `domain/`, `data/` (не `ui/`, не `business/`) |
| **Видимость** | `private` (файл) → `internal` (фича) → `public` (кросс-фичевый API) |
| **Composable** | только в `compose/`-пакетах `optimizer-web`, stateless, `state` + `onEvent` |
| **Строки** | только Compose Resources, оба локаля, `%N$s`/`%N$d` |
