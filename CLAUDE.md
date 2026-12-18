# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Table app: a monorepo with a Node.js/TypeScript backend (`server/`) and a native Android client (`android/`). The user enters a table size, the app builds that table and fills it with random string data fetched from the server.

The server is done: it creates tables with random data, serves them in pages, saves edited cells, and is covered by automated tests (see `server/README.md`). The Android app is still the stock Compose template (`MainActivity` with a `Greeting`); the Android requirements below are the target to build, not what exists today.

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
./gradlew test                                   # JVM unit tests
./gradlew test --tests "com.avramenko.tableapp.ExampleUnitTest"          # single test class
./gradlew connectedAndroidTest                   # instrumented/Compose UI tests (needs device/emulator)
./gradlew lint
```

Dependencies are managed through the version catalog `android/gradle/libs.versions.toml`; add new libraries/plugins there and reference them as `libs.*`. `settings.gradle.kts` uses `FAIL_ON_PROJECT_REPOS`, so don't declare repositories in module build files.

## Architecture notes

- **Client ↔ server contract**: the two halves are only connected through this HTTP API (JSON; full examples and error codes in [server/README.md](server/README.md)):
  - `POST /api/tables` with `{ rowCount, columnCount }` → `201 { id, rowCount, columnCount }`. The server generates the random data and keeps only the latest table in memory: a new POST replaces the previous table, and requests with the old `id` get `404 TABLE_NOT_FOUND`. On `404 TABLE_NOT_FOUND` the Android client should offer to go back to the first screen.
  - `GET /api/tables/:id/rows?offset=&limit=` → `{ offset, limit, total, rows: string[][] }` (`limit` default 50, max 100).
  - `PATCH /api/tables/:id/cells` with `{ row, column, value }` (zero-based, `value` up to 4 chars) → `{ row, column, value }`.
  - Errors: `{ "error": { "code", "message" } }` with HTTP 400 / 404 / 500; clients branch on `code`.
  - Cell colour is client-only state and is not sent to the server.

  The limits (6 columns / 1000 rows) live in `server/src/config.ts`; if the contract changes, update server and the Android Data layer together and keep the limits consistent on both sides.
- **Android networking gotchas**: the manifest currently has no `INTERNET` permission. The Android emulator reaches the host machine at `10.0.2.2` (not `localhost`); a physical tablet needs the machine's LAN IP, which is why the server binds to `0.0.0.0`. Plain `http://` requires a cleartext-traffic allowance (network security config) for debug builds.
- **Android modularization**: the project is currently a single `:app` module (`com.avramenko.tableapp`). The required UI / Domain / Data split means adding Gradle modules (registered in `settings.gradle.kts`) with dependency direction UI → Domain ← Data; Domain must stay free of Android and networking dependencies.
- **Tablet-only**: must be enforced (e.g. manifest/device-targeting and tablet-sized layouts), not just assumed from the emulator used.
- **Table rendering**: up to 1000 × 6 cells — use lazy layouts (`LazyColumn` rows) rather than composing everything eagerly. Per-cell state (selected/green, edited text) should live in a ViewModel/state holder so it survives scrolling and recomposition. Distinguish single vs. double click with `combinedClickable` or `detectTapGestures(onTap, onDoubleTap)`.
