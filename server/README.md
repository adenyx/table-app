# Table server

Node.js + TypeScript (Express 5, zod). Generates random table data and validates the limits. Only the latest table is kept, in memory (see `POST /api/tables`).

## Run

```bash
yarn install
yarn dev          # watch mode; PORT env var, default 3000, bound to 0.0.0.0
yarn test         # node:test via tsx, starts the app on a random port
yarn typecheck
yarn build && yarn start
```

## Addresses for the client

| Client | Base URL |
| --- | --- |
| Android emulator | `http://10.0.2.2:3000` |
| Physical tablet | `http://<LAN IP of this machine>:3000` (same network) |

## Limits

| What | Value |
| --- | --- |
| Rows | 1–1000 |
| Columns | 1–6 |
| Page size (`limit`) | 1–100, default 50 |
| Cell value length | up to 4 characters |

Generated cell values are random Latin-letter strings, 3–4 characters long. Cell colour is client-only state and is not part of the API.

## Endpoints

| Method | Path | Success |
| --- | --- | --- |
| `GET` | `/health` | `200` |
| `POST` | `/api/tables` | `201` |
| `GET` | `/api/tables/latest` | `200` |
| `GET` | `/api/tables/:id/rows?offset=0&limit=50` | `200` |
| `PATCH` | `/api/tables/:id/cells` | `200` |

### `GET /health`

```json
{ "status": "ok" }
```

### `POST /api/tables`

Creates a table filled with random data.

```bash
curl -X POST http://localhost:3000/api/tables \
  -H "Content-Type: application/json" \
  -d '{"rowCount": 3, "columnCount": 2}'
```

```json
{ "id": "cff3485c-8bb1-4f93-9205-f725ec8f04fd", "rowCount": 3, "columnCount": 2 }
```

`rowCount` and `columnCount` must be integers within the limits above.

The server keeps only the latest created table in memory: each `POST` replaces the previous one, and requests with the old `id` get `404 TABLE_NOT_FOUND`. There is one table per server, so two devices working at the same time will replace each other's table; nothing survives a restart.

### `GET /api/tables/latest`

Returns the id and size of the table the server currently holds, so a client can reopen it (for example after a restart of the app) and read its rows with `GET /api/tables/:id/rows`. `404 TABLE_NOT_FOUND` if no table has been created yet (or the server was restarted).

```bash
curl http://localhost:3000/api/tables/latest
```

```json
{ "id": "cff3485c-8bb1-4f93-9205-f725ec8f04fd", "rowCount": 3, "columnCount": 2 }
```

### `GET /api/tables/:id/rows`

Returns a page of rows. `offset` (default `0`) is the index of the first row, `limit` (default `50`, max `100`) is the page size. An `offset` past the end returns an empty `rows` array.

```bash
curl "http://localhost:3000/api/tables/cff3485c-8bb1-4f93-9205-f725ec8f04fd/rows?offset=0&limit=2"
```

```json
{
  "offset": 0,
  "limit": 2,
  "total": 3,
  "rows": [
    ["ekuL", "IxB"],
    ["tyj", "XbQY"]
  ]
}
```

### `PATCH /api/tables/:id/cells`

Saves an edited cell. `row` and `column` are zero-based; `value` is a string of up to 4 characters. The edit is visible in subsequent `GET .../rows` responses.

```bash
curl -X PATCH http://localhost:3000/api/tables/cff3485c-8bb1-4f93-9205-f725ec8f04fd/cells \
  -H "Content-Type: application/json" \
  -d '{"row": 1, "column": 0, "value": "Hi"}'
```

```json
{ "row": 1, "column": 0, "value": "Hi" }
```

## Errors

Every error has the same shape:

```json
{ "error": { "code": "VALIDATION_ERROR", "message": "rowCount: must be at most 1000; columnCount: must be at most 6" } }
```

`message` is human-readable; clients should branch on `code`.

| HTTP | Code | When |
| --- | --- | --- |
| 400 | `VALIDATION_ERROR` | Body or query fails validation (limits, non-integer, wrong type, value too long, bad `offset`/`limit`) |
| 400 | `INVALID_JSON` | Request body is not valid JSON |
| 400 | `CELL_OUT_OF_RANGE` | `row`/`column` is outside the table |
| 404 | `TABLE_NOT_FOUND` | Unknown table `id`, the table was replaced by a newer `POST /api/tables`, or (`GET /api/tables/latest`) no table has been created yet |
| 404 | `NOT_FOUND` | Unknown route |
| 500 | `INTERNAL_ERROR` | Unexpected server error |
