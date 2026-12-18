# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Table app: a monorepo with a Node.js/TypeScript backend (`server/`) and a native Android client (`android/`). The user enters a table size, the app builds that table and fills it with random string data fetched from the server.

The server is done: it creates tables with random data, serves them in pages, saves edited cells, and is covered by automated tests (see `server/README.md`). The Android app is built in small steps on top of the stock Compose template: the target design and the step list are in "Android architecture" below; `git log` shows which steps are done.

## Product requirements

Two screens:

1. **Input screen** – two fields: number of rows and number of columns. Limits: **max 6 columns, max 1000 rows**.
2. **Table screen** – builds a table of the requested size and fills it with random data loaded **from the server** (cell values are strings).
   - Single click on a cell toggles its color (default → green → back to default).
   - Double click lets the user edit the cell's text.

Limits are enforced in two places: the server is the source of truth and must validate (reject rows > 1000 / columns > 6 and non-positive/non-integer values); the client should also validate on the input screen so the user gets feedback before a request is made.

Android technical constraints:
- Native Android, **tablets only**, Jetpack Compose.
- Modularized into **UI, Domain, Data** layers. The random data must come from the Data layer (repository backed by the server API), never generated in UI/Domain.

Server: Node.js + TypeScript. Generates the random data and validates the limits.

## Commands

### Server (`server/`, Yarn — `yarn.lock` is committed)

```bash
cd server && yarn install
yarn dev          # tsx watch src/index.ts, listens on PORT (default 3000), bound to 0.0.0.0
yarn test         # node:test via tsx (test/*.test.ts), app on a random port
yarn typecheck    # tsc --noEmit
yarn build        # tsc -> dist/
yarn start        # node dist/index.js
```

No linter is configured yet. ESM project (`"type": "module"`, `module: NodeNext`), so relative imports in `src/` need the `.js` extension. `zod` is already a dependency — use it for request validation.

### Android (`android/`, Gradle wrapper, AGP 9.5 / Kotlin 2.2 / Compose BOM 2026.02, minSdk 28, compileSdk/targetSdk 37)

```bash
cd android
./gradlew assembleDebug
./gradlew installDebug
./gradlew test                                   # JVM unit tests of all modules
./gradlew :ui:testDebugUnitTest --tests "com.avramenko.tableapp.ui.input.InputViewModelTest"   # single test class
./gradlew connectedAndroidTest                   # instrumented tests (needs device/emulator; none planned)
./gradlew lint
```

If `./gradlew` can't find a suitable JDK, use Android Studio's: `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`.

Dependencies are managed through the version catalog `android/gradle/libs.versions.toml`; add new libraries/plugins there and reference them as `libs.*`. `settings.gradle.kts` uses `FAIL_ON_PROJECT_REPOS`, so don't declare repositories in module build files.

## Architecture notes

- **Client ↔ server contract**: the two halves are only connected through this HTTP API (JSON; full examples and error codes in [server/README.md](server/README.md)):
  - `POST /api/tables` with `{ rowCount, columnCount }` → `201 { id, rowCount, columnCount }`. The server generates the random data and keeps only the latest table in memory: a new POST replaces the previous table, and requests with the old `id` get `404 TABLE_NOT_FOUND`. On `404 TABLE_NOT_FOUND` the Android client should offer to go back to the first screen.
  - `GET /api/tables/:id/rows?offset=&limit=` → `{ offset, limit, total, rows: string[][] }` (`limit` default 50, max 100).
  - `PATCH /api/tables/:id/cells` with `{ row, column, value }` (zero-based, `value` up to 4 chars) → `{ row, column, value }`.
  - Errors: `{ "error": { "code", "message" } }` with HTTP 400 / 404 / 500; clients branch on `code`.
  - Cell colour is client-only state and is not sent to the server.

  The limits (6 columns / 1000 rows / 4 chars) live in `server/src/config.ts` and `TableLimits` in `:domain`; if the contract changes, update server and the Android Data layer together and keep the limits consistent on both sides.

## Android architecture

The design the Android steps implement. Follow it and don't add what it doesn't list: no pass-through use cases, base classes, separate mapper classes, `Result` wrappers, Paging 3 or extra modules. If a step has to deviate, update this section in the same commit.

### Modules

```
:app ──► :ui ──► :domain ◄── :data ◄── :app
```

| Module | Plugin | Depends on | Responsibility |
| --- | --- | --- | --- |
| `:app` | `com.android.application` | `:ui`, `:data` | Composition root: `TableApplication` starts Koin, `MainActivity`, manifest (INTERNET, tablet-only), debug-only cleartext, `BuildConfig.API_BASE_URL` |
| `:ui` | `com.android.library` + Compose + serialization (type-safe routes) | `:domain` | Theme, navigation, screens, ViewModels, strings |
| `:domain` | `org.jetbrains.kotlin.jvm` (no Android) | — | Models, `TableRepository` interface, `TableError`, `TableLimits` |
| `:data` | `com.android.library` | `:domain` | Retrofit API + DTOs, `TableRepositoryImpl`, Koin `dataModule` |

Module dependencies are `implementation`, so `:ui` can't see `:data`; only `:app` knows both and wires them. Table data comes only from the server through `:data`; fake data exists only in tests and `@Preview`s.

### Files

```
app/src/main/java/com/avramenko/tableapp/
  TableApplication.kt     startKoin { androidContext(this@TableApplication); modules(dataModule(BuildConfig.API_BASE_URL, logHttp = BuildConfig.DEBUG), uiModule) }
  MainActivity.kt         enableEdgeToEdge(); setContent { TableAppRoot() }
app/src/debug/            AndroidManifest.xml + res/xml/network_security_config.xml (cleartext HTTP, debug only)
domain/src/main/kotlin/com/avramenko/tableapp/domain/
  Table.kt                TableLimits, TableSize, Table, RowsPage
  TableError.kt
  TableRepository.kt
data/src/main/java/com/avramenko/tableapp/data/
  TableApi.kt             Retrofit interface + internal @Serializable DTOs (incl. the error body)
  TableRepositoryImpl.kt  internal: API calls, DTO → domain, exceptions → TableError
  DataModule.kt           fun dataModule(baseUrl: String, logHttp: Boolean): Module
data/src/test/…           TableRepositoryImplTest (MockWebServer)
ui/src/main/java/com/avramenko/tableapp/ui/
  TableAppRoot.kt         theme + tablet guard + NavHost; routes InputRoute, TableRoute(tableId, rowCount, columnCount)
  UiModule.kt             Koin: viewModelOf(::InputViewModel), viewModelOf(::TableViewModel)
  ErrorMessages.kt        TableError → user text: a @StringRes per error, except Rejected, which shows the server's message
  theme/                  Color.kt, Theme.kt, Type.kt (moved from :app)
  input/                  InputScreen.kt, InputViewModel.kt (+ InputUiState)
  table/                  TableScreen.kt, EditCellDialog.kt, TableViewModel.kt (+ TableUiState, CellPosition, CellEdit)
ui/src/test/…             FakeTableRepository, InputViewModelTest, TableViewModelTest
```

### Domain contract

```kotlin
object TableLimits {                  // keep in sync with server/src/config.ts
    val ROWS = 1..1000
    val COLUMNS = 1..6
    const val MAX_CELL_LENGTH = 4
}
data class TableSize(val rows: Int, val columns: Int)
data class Table(val id: String, val size: TableSize)
data class RowsPage(val total: Int, val rows: List<List<String>>)

interface TableRepository {
    suspend fun createTable(size: TableSize): Table
    suspend fun getRows(tableId: String, offset: Int): RowsPage   // page size (100, the server max) is a :data detail
    suspend fun updateCell(tableId: String, row: Int, column: Int, value: String)
}

sealed class TableError(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
    class Connection(cause: Throwable) : TableError(cause = cause)       // IOException: server down / unreachable / timeout
    class NotFound : TableError()                                         // 404 TABLE_NOT_FOUND: replaced by a newer POST
    class Rejected(message: String) : TableError(message)                // other 4xx, with the server's message
    class Unexpected(cause: Throwable? = null) : TableError(cause = cause) // 5xx, unparsable response, anything else
}
```

Repository methods throw only `TableError`, mapped in one place in `TableRepositoryImpl`. ViewModels catch `TableError` specifically (no `catch (e: Exception)` / `runCatching`, which would swallow coroutine cancellation). Retrofit `suspend` calls are main-safe: no `withContext` or dispatcher injection.

### UI

- Each screen: a ViewModel exposing one `StateFlow<…UiState>` (immutable data class); a stateless `…Screen(state, callbacks)` with `@Preview`s on a tablet device; a thin route composable that gets the ViewModel with `koinViewModel()` and collects with `collectAsStateWithLifecycle()`. State lives in ViewModels, so rotation and scrolling keep it.
- Navigation Compose with type-safe `@Serializable` routes. `TableViewModel` receives its `Table` through Koin `parametersOf(...)` built from `TableRoute` (no `SavedStateHandle`), so it is unit-testable on the JVM.
- **Input screen**: rows × columns fields side by side in a centred card (max ~560dp), digits only, inline errors from `TableLimits` (once a field is non-empty), button enabled only when both are valid. Submit → `createTable` (progress in the button, fields disabled) → navigate to `TableRoute` once (state-based: `createdTable` is set, then cleared by `onNavigated()`). Errors are shown under the button. Going back keeps the entered values.
- **Table screen**: top bar (back, "Table R × C"), fixed header row (`#`, A…F) above a `LazyColumn` of rows: row number + `columnCount` cells with `weight(1f)`, fixed height, thin borders. The next page is appended when the last visible row is within ~20 of the loaded end. First page: full-screen loader, or error + Retry; later pages: footer loader or Retry.
- **Cells**: `combinedClickable(onClick = toggle green, onDoubleClick = edit)`. Green = `Set<CellPosition>` in the ViewModel (client-only, never sent). Edit = `AlertDialog` with a field limited to `MAX_CELL_LENGTH`; Save → `updateCell` with progress and errors inside the dialog; the cell changes only after the server confirms.
- `TableError.NotFound` on the table screen (paging or saving) → dialog "This table was replaced by a newer one" → back to the input screen.
- **Tablet-only**: `<supports-screens>` with small/normal = false and `requiresSmallestWidthDp="600"` (store filtering) + a runtime guard in `TableAppRoot` (`smallestScreenWidthDp < 600` → "designed for tablets" screen) for sideloaded installs. Both orientations: no orientation lock (targetSdk 37 ignores it on ≥600dp displays anyway); layouts adapt through weights and max widths.
- UI strings in English, in `ui/src/main/res/values/strings.xml`.

### Config, libraries, tests

- Base URL: `api.baseUrl` in `android/local.properties` (git-ignored), default `http://10.0.2.2:3000/` (the emulator's alias for the host). Physical tablet: the Mac's LAN IP (the server binds to `0.0.0.0`), or USB + `adb reverse tcp:3000 tcp:3000` with `http://localhost:3000/`. Exposed as `BuildConfig.API_BASE_URL` of `:app`.
- Cleartext HTTP is allowed only in debug builds (network security config in `app/src/debug`).
- Libraries, all through `libs.versions.toml`, latest stable that works with AGP 9.5 / Kotlin 2.2.10: Retrofit + kotlinx-serialization converter, OkHttp (+ logging interceptor, debug only), kotlinx.serialization, Koin (core / android / androidx-compose), Navigation Compose, lifecycle viewmodel-compose / runtime-compose. Tests: JUnit 4, kotlinx-coroutines-test, OkHttp MockWebServer.
- AGP 9 has built-in Kotlin: Android modules don't apply `org.jetbrains.kotlin.android`. JVM target 11 in every module.
- Tests are JVM-only (`./gradlew test`): `TableRepositoryImpl` against MockWebServer; ViewModels against `FakeTableRepository` with `Dispatchers.setMain`.

### Build steps (one commit each)

1. `chore(android): split into ui and domain modules, tablet-only setup`: `:ui` (theme, `TableAppRoot` with tablet guard and a placeholder), `:domain` (contract), manifest, debug cleartext.
2. `feat(android): data layer for the tables API`: `:data`, Koin, base URL config, repository tests.
3. `feat(android): input screen with size validation and table creation`: navigation, input screen + ViewModel + tests; temporary `TableRoute` placeholder.
4. `feat(android): table screen with paged rows and cell selection`: table screen + ViewModel + tests, `NotFound` dialog.
5. `feat(android): edit cells and save them to the server`: edit dialog, save flow, tests.
6. `docs: add project README`: root README (how to run, architecture, decisions).
