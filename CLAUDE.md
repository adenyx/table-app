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
./gradlew :app:testDebugUnitTest --tests "com.avramenko.tableapp.ui.input.InputViewModelTest"   # single test class
./gradlew connectedAndroidTest                   # instrumented tests (needs device/emulator; none planned)
./gradlew lint
```

If `./gradlew` can't find a suitable JDK, use Android Studio's: `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`.

Dependencies are managed through the version catalog `android/gradle/libs.versions.toml`; add new libraries/plugins there and reference them as `libs.*`. `settings.gradle.kts` uses `FAIL_ON_PROJECT_REPOS`, so don't declare repositories in module build files.

## Architecture notes

- **Client ↔ server contract**: the two halves are only connected through this HTTP API (JSON; full examples and error codes in [server/README.md](server/README.md)):
  - `POST /api/tables` with `{ rowCount, columnCount }` → `201 { id, rowCount, columnCount }`. The server generates the random data and keeps only the latest table in memory: a new POST replaces the previous table, and requests with the old `id` get `404 TABLE_NOT_FOUND`. On `404 TABLE_NOT_FOUND` the Android client should offer to go back to the first screen.
  - `GET /api/tables/latest` → `200 { id, rowCount, columnCount }` of the table the server holds, or `404 TABLE_NOT_FOUND` if none has been created yet. The input screen uses it to offer "Get last table", so a saved edit can be checked by reopening the table.
  - `GET /api/tables/:id/rows?offset=&limit=` → `{ offset, limit, total, rows: string[][] }` (`limit` default 50, max 100).
  - `PATCH /api/tables/:id/cells` with `{ row, column, value }` (zero-based, `value` up to 4 chars) → `{ row, column, value }`.
  - Errors: `{ "error": { "code", "message" } }` with HTTP 400 / 404 / 500; clients branch on `code`.
  - Cell colour is client-only state and is not sent to the server.

  The limits (6 columns / 1000 rows / 4 chars) live in `server/src/config.ts` and `TableLimits` in `:domain`; if the contract changes, update server and the Android Data layer together and keep the limits consistent on both sides.

## Android architecture

The design the Android steps implement. Keep it small: no DI framework, pass-through use cases, base classes, separate mapper classes, `Result` wrappers, Paging 3, extra modules, or files beyond the list below (ask first if one seems needed). At most two `@Preview`s per screen. If a step has to deviate, update this section in the same commit.

### Modules

Three modules, one per layer the task asks for (UI, Domain, Data):

```
:app (UI) ──► :domain ◄── :data
    └─────────────────────► :data   (only createTableRepository())
```

| Module | Plugin | Depends on | Contains |
| --- | --- | --- | --- |
| `:app` | `com.android.application` + Compose + serialization (type-safe routes) | `:domain`, `:data` | The UI layer: `TableApplication`, `MainActivity`, navigation, screens, ViewModels, theme, strings, manifest |
| `:domain` | `org.jetbrains.kotlin.jvm` (no Android) | — | `TableLimits`, `Table`, `TableRepository`, `TableError` |
| `:data` | `com.android.library` | `:domain` | Retrofit API + DTOs, `TableRepositoryImpl`, `createTableRepository()` |

Everything in `:data` is `internal` except `createTableRepository()`, and Retrofit/OkHttp/serialization are its `implementation` dependencies, so `:app` can't reach the network or the DTOs: it only gets a `TableRepository`. Table data comes only from the server through `:data`; fake data exists only in tests and `@Preview`s.

### Dependency injection

Manual: there is one object to wire, so no framework.
- `TableApplication`: `val repository: TableRepository by lazy { createTableRepository(BuildConfig.API_BASE_URL, logHttp = BuildConfig.DEBUG) }`.
- `MainActivity`: `enableEdgeToEdge(); setContent { TableAppRoot((application as TableApplication).repository) }`.
- `TableAppRoot` creates each screen's ViewModel inside its destination with `viewModel { InputViewModel(repository) }` / `viewModel { TableViewModel(table, repository) }` (lifecycle-viewmodel-compose): scoped to the back-stack entry, plain constructor arguments, unit-testable on the JVM.

### Files

```
app/src/main/java/com/avramenko/tableapp/
  TableApplication.kt        repository by lazy { createTableRepository(...) }
  MainActivity.kt            setContent { TableAppRoot(repository) }
  ui/
    TableAppRoot.kt          theme + tablet guard + NavHost; routes InputRoute, TableRoute(tableId, rowCount, columnCount); creates ViewModels
    Theme.kt                 TableAppTheme: dynamic colours on Android 12+, default Material 3 schemes otherwise; selected-cell colours
    ErrorMessages.kt         TableError → user text (Rejected shows the server's message); shared by both screens
    input/InputScreen.kt     route wrapper + stateless screen + previews
    input/InputViewModel.kt  + InputUiState
    table/TableScreen.kt     route wrapper + stateless screen: header, rows, cells, footer, edit and "table replaced" dialogs, previews
    table/TableViewModel.kt  + TableUiState, CellPosition, CellEdit
app/src/main/res/values/     strings.xml, themes.xml
app/src/debug/               AndroidManifest.xml + res/xml/network_security_config.xml (cleartext HTTP, debug only)
app/src/test/java/com/avramenko/tableapp/ui/
  FakeTableRepository.kt, input/InputViewModelTest.kt, table/TableViewModelTest.kt
domain/src/main/kotlin/com/avramenko/tableapp/domain/
  Table.kt                   TableLimits, Table
  TableRepository.kt         TableRepository, TableError
data/src/main/java/com/avramenko/tableapp/data/
  TableApi.kt                Retrofit interface + internal @Serializable DTOs (incl. the error body)
  TableRepositoryImpl.kt     public createTableRepository() (Json, OkHttp, Retrofit) + internal impl: DTO → domain, exceptions → TableError
data/src/test/…              TableRepositoryImplTest (MockWebServer, through createTableRepository())
```

No template leftovers: the theme is one file on default Material 3 schemes; no `colors.xml`, backup rules (`allowBackup="false"`, the app stores nothing) or empty keep-rules file. The launcher icon stays the template one.

### Domain contract

```kotlin
object TableLimits {                  // keep in sync with server/src/config.ts
    val ROWS = 1..1000
    val COLUMNS = 1..6
    const val MAX_CELL_LENGTH = 4
}
data class Table(val id: String, val rowCount: Int, val columnCount: Int)

interface TableRepository {
    suspend fun createTable(rowCount: Int, columnCount: Int): Table
    suspend fun getLatestTable(): Table?                                    // null if the server has none (404 TABLE_NOT_FOUND)
    suspend fun getRows(tableId: String, offset: Int): List<List<String>>   // up to 100 rows (the server max), a :data detail
    suspend fun updateCell(tableId: String, row: Int, column: Int, value: String)
}

sealed class TableError(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
    class Connection(cause: Throwable) : TableError(cause = cause)       // IOException: server down / unreachable / timeout
    class NotFound : TableError()                                         // 404 TABLE_NOT_FOUND: replaced by a newer POST
    class Rejected(message: String) : TableError(message)                // other 4xx, with the server's message
    class Unexpected(cause: Throwable? = null) : TableError(cause = cause) // 5xx, unparsable response, anything else
}
```

Repository methods throw only `TableError`, mapped in one place in `TableRepositoryImpl`. ViewModels catch `TableError` specifically (no `catch (e: Exception)` / `runCatching`, which would swallow coroutine cancellation). Retrofit `suspend` calls are main-safe: no `withContext` or dispatcher injection. The row count is known from `Table`, so `getRows` returns only rows: loading stops when all `rowCount` rows are loaded or a page comes back empty.

### UI

- Each screen: a ViewModel exposing one `StateFlow<…UiState>` (immutable data class); a stateless `…Screen(state, callbacks)` with at most two `@Preview`s on a tablet device; a route wrapper `…Screen(viewModel, navigation callbacks)` that collects with `collectAsStateWithLifecycle()`. State lives in ViewModels, so rotation and scrolling keep it.
- Navigation Compose with type-safe `@Serializable` routes; `TableViewModel` gets a `Table` built from `TableRoute`.
- **Input screen**: rows and columns fields side by side in a centred card (max ~560dp), top-aligned, no sign between them; digits only; inline errors from `TableLimits` (once a field is non-empty); button enabled only when both are valid. Submit → `createTable` (progress in the button, fields disabled) → navigate to `TableRoute` once (state-based: `tableToOpen` is set, then cleared by `onNavigated()`). Errors are shown under the buttons. Going back keeps the entered values. **"Get last table"** (outlined button under "Build table"): shown when `getLatestTable()` returns a table on start or a table has been built; a click asks the server again and opens that table the same way (`tableToOpen`), so the table screen reloads its rows and shows saved edits; if the server has lost the table the button disappears.
- **Table screen**: top bar (back, "Table R × C"), fixed header row (`#`, A…F) above a `LazyColumn` of rows: row number + `columnCount` cells with `weight(1f)`, fixed height, thin borders. The next page is appended when the last visible row is within ~20 of the loaded end. First page: full-screen loader, or error + Retry; later pages: footer loader or Retry.
- **Cells**: `combinedClickable(onClick = toggle green, onDoubleClick = edit)`. Green = `Set<CellPosition>` in the ViewModel (client-only, never sent). Edit = `AlertDialog` (a private composable in `TableScreen.kt`) with a field limited to `MAX_CELL_LENGTH`; Save → `updateCell` with progress and errors inside the dialog; the cell changes only after the server confirms.
- `TableError.NotFound` on the table screen (paging or saving) → dialog "This table was replaced by a newer one" → back to the input screen.
- **Tablet-only**: `<supports-screens>` with small/normal = false and `requiresSmallestWidthDp="600"` (store filtering) + a runtime guard in `TableAppRoot` (`smallestScreenWidthDp < 600` → "designed for tablets" screen) for sideloaded installs. Both orientations: no orientation lock (targetSdk 37 ignores it on ≥600dp displays anyway); layouts adapt through weights and max widths.
- UI strings in English, in `app/src/main/res/values/strings.xml`.

### Config, libraries, tests

- Base URL: `api.baseUrl` in `android/local.properties` (git-ignored), default `http://10.0.2.2:3000/` (the emulator's alias for the host). Physical tablet: the Mac's LAN IP (the server binds to `0.0.0.0`), or USB + `adb reverse tcp:3000 tcp:3000` with `http://localhost:3000/`. Exposed as `BuildConfig.API_BASE_URL` of `:app`.
- Cleartext HTTP is allowed only in debug builds (network security config in `app/src/debug`); a release build needs an `https` base URL.
- Libraries, all through `libs.versions.toml`: Retrofit + kotlinx-serialization converter, OkHttp (+ logging interceptor, installed only when `logHttp` is set, i.e. in debug builds), kotlinx.serialization, Navigation Compose, lifecycle viewmodel-compose / runtime-compose. Tests: JUnit 4, kotlinx-coroutines-test, OkHttp MockWebServer. Add a library only when there is no simple way without it.
- AGP 9 has built-in Kotlin: Android modules don't apply `org.jetbrains.kotlin.android`. JVM target 11 in every module.
- Tests are JVM-only (`./gradlew test`): `TableRepositoryImpl` against MockWebServer; ViewModels against `FakeTableRepository` with `Dispatchers.setMain`.

### Build steps (one commit each)

1. `chore(android): split into ui and domain modules, tablet-only setup` (done)
2. `feat(android): data layer for the tables API` (done)
3. `feat(android): input screen with size validation and table creation` (done)
3.1. `refactor(android): merge ui into app, drop Koin, trim template code`: brings steps 1–3 in line with this section (done).
4. `feat(android): table screen with paged rows and cell selection`: table screen + ViewModel + tests, `NotFound` dialog (done).
5. `feat(android): edit cells and save them to the server`: edit dialog, save flow, tests (done).
6. `docs: add project README`: root README (how to run, architecture, decisions) (done).
7. Two commits: `feat(server): add GET /api/tables/latest` and `feat(android): add "Get last table" button to the input screen`, so saved cell edits can be checked from the app (done).
