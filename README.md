# Table app

The user enters a table size (up to 1000 rows × 6 columns). The app builds a table of that size and fills it with random strings loaded from a server. A single tap on a cell toggles it green, a double tap edits its text, and the edit is saved on the server.

| Directory | What |
| --- | --- |
| [`server/`](server/) | Node.js + TypeScript API: generates the random data, validates the limits, serves rows in pages, saves edited cells. API reference: [server/README.md](server/README.md) |
| [`android/`](android/) | Native Android client (Kotlin, Jetpack Compose), tablets only |

## Run

### Server

```bash
cd server
yarn install
yarn dev          # listens on port 3000
```

Ports, limits and the full API are in [server/README.md](server/README.md).

### Android

1. Start the server (above).
2. Open `android/` in Android Studio and let Gradle sync. Gradle picks the JDK itself; if it can't find one, set `JAVA_HOME` to Android Studio's bundled JDK (on macOS `/Applications/Android Studio.app/Contents/jbr/Contents/Home`).
3. Create a **tablet** emulator: Device Manager → Create Device → category Tablet (e.g. Pixel Tablet), API 28 or newer. The app needs a smallest width of at least 600 dp.
4. Run the `app` configuration.

The emulator reaches the server on the host through `http://10.0.2.2:3000/`, which is the default, so nothing needs configuring.

To point the app elsewhere, set `api.baseUrl` in `android/local.properties` (git-ignored; Android Studio creates the file). The value is compiled into `BuildConfig`, so rebuild after changing it. For a **physical tablet**:

- same Wi-Fi: `api.baseUrl=http://<LAN IP of the computer running the server>:3000/` (the server listens on all interfaces);
- or over USB: run `adb reverse tcp:3000 tcp:3000` and set `api.baseUrl=http://localhost:3000/`.

## Android architecture

```
:app (UI) ──► :domain ◄── :data
   └─────────────────────► :data   (only createTableRepository())
```

| Module | Layer | Contains |
| --- | --- | --- |
| `:app` | UI | Compose screens, ViewModels, navigation, theme, manifest |
| `:domain` | Domain | `TableRepository` interface, `Table`, `TableError`, `TableLimits` (plain Kotlin, no Android) |
| `:data` | Data | Retrofit API, DTOs, `TableRepositoryImpl` |

- **Three modules, one per layer of the brief.** The application module has to exist anyway, so it is the UI layer instead of a fourth module next to it.
- **The UI still can't touch the network.** Everything in `:data` is `internal` except `createTableRepository()`, and Retrofit/OkHttp are `implementation` dependencies of `:data`, so they aren't on `:app`'s classpath. The UI only gets a `TableRepository`; the random data exists only on the server (fake data lives in tests and `@Preview`s).
- **Manual DI instead of Koin/Hilt.** There is one object to wire: `TableApplication` creates the repository, `TableAppRoot` creates each ViewModel with `viewModel { … }`. A framework would be more code than it saves.
- **No use-case classes.** Each would only forward a call to the repository, so ViewModels call `TableRepository` directly.
- **Errors are a sealed `TableError`** (`Connection`, `NotFound`, `Rejected`, `Unexpected`), mapped from exceptions in one place, `TableRepositoryImpl.call`. ViewModels catch `TableError` only; `ErrorMessages.kt` turns it into text.
- **Manual paging instead of Paging 3.** The table only grows and the server has one page endpoint, so the ViewModel appends the next page (100 rows) when the last visible row is within 20 of the loaded end. Failed pages show a Retry footer.
- **Editing in a dialog.** A double tap opens a dialog with a field limited to 4 characters. The cell changes only after the server confirms the save; on failure the dialog stays open with the error.
- **Green cells are client-only state** in the ViewModel: they survive rotation and scrolling, are never sent to the server, and are gone when the table screen is left.
- **`404 TABLE_NOT_FOUND` is handled**: the server keeps only the latest table, so if another client replaced it, the table screen says so and goes back to the input screen.
- **"Get last table" button**: the input screen asks `GET /api/tables/latest` on start (and remembers a table it built) and shows the button when the server holds a table. A click reopens that table and loads its rows again, so an edit saved earlier shows up. Colours are client-only and are not restored.
- **Plain Compose cells** (`Box` + `Text` in a `LazyColumn`). A custom-drawn one-node row was tried and dropped: in a release build the simple version scrolls fine even on a low-end phone; the jank seen earlier came from the debug build.
- **Cleartext HTTP only in debug builds** (network security config in `app/src/debug`). A release build needs an `https` base URL.
- **Tablets only**: `<supports-screens>` with `requiresSmallestWidthDp="600"` filters installs from the store, and `TableAppRoot` shows a "designed for tablets" screen when the smallest width is under 600 dp (for sideloaded installs).
- **Both orientations**: no orientation lock; layouts adapt with weights and max widths.

The client validates the size on the input screen (before any request); the server validates again and is the source of truth. The limits live in `server/src/config.ts` and `TableLimits` and must be kept in sync.

## Customer clarifications

| Clarification | How it is done |
| --- | --- |
| A cell holds at most 4 characters | The server rejects longer values with `400 VALIDATION_ERROR` and generates 3–4 letter strings. The edit field is cut at `TableLimits.MAX_CELL_LENGTH` and shows a counter. |
| Edits are saved on the server | `PATCH /api/tables/:id/cells`; later `GET …/rows` returns the edited value. The UI updates the cell after the server's answer. Colour is not saved. |
| Every table creation generates new data | Each `POST /api/tables` generates a fresh random table with a new `id` and replaces the previous one (in memory, so a server restart drops it). Two devices on one server would replace each other's table. |
| Runs locally | No deployment: the server runs on the developer machine, the app reaches it through `10.0.2.2` (emulator), the LAN IP or `adb reverse` (physical tablet). |

## Tests

```bash
cd server && yarn test         # API tests: limits, paging, cell edits, "latest table only"
cd android && ./gradlew test   # JVM unit tests of all modules
```

On Android, `TableRepositoryImpl` is tested against MockWebServer (response and error mapping) and both ViewModels against a fake repository. There are no instrumented UI tests.
