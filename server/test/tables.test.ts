import assert from "node:assert/strict";
import { once } from "node:events";
import type { Server } from "node:http";
import type { AddressInfo } from "node:net";
import { after, before, beforeEach, describe, it } from "node:test";
import { createApp } from "../src/app.js";

type ApiResponse = { status: number; body: any };

let server: Server;
let baseUrl: string;

// `body` is sent as-is (a raw string) so tests can also send malformed JSON.
async function request(method: string, path: string, body?: string): Promise<ApiResponse> {
  const res = await fetch(baseUrl + path, {
    method,
    headers: body === undefined ? {} : { "Content-Type": "application/json" },
    body,
  });
  return { status: res.status, body: await res.json() };
}

function assertError(res: ApiResponse, status: number, code: string) {
  assert.equal(res.status, status);
  assert.equal(res.body.error.code, code);
  assert.equal(typeof res.body.error.message, "string");
}

const postTable = (payload: unknown) => request("POST", "/api/tables", JSON.stringify(payload));

async function createTable(rowCount: number, columnCount: number): Promise<string> {
  const res = await postTable({ rowCount, columnCount });
  assert.equal(res.status, 201);
  return res.body.id;
}

const getLatest = () => request("GET", "/api/tables/latest");

const getRows = (id: string, query = "") => request("GET", `/api/tables/${id}/rows${query}`);

const patchCell = (id: string, payload: unknown) =>
  request("PATCH", `/api/tables/${id}/cells`, JSON.stringify(payload));

describe("tables API", () => {
  before(async () => {
    server = createApp().listen(0);
    await once(server, "listening");
    baseUrl = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  });

  after(async () => {
    // fetch keeps connections alive; drop them so close() can finish.
    server.closeAllConnections();
    server.close();
    await once(server, "close");
  });

  describe("common", () => {
    it("GET /health returns ok", async () => {
      const res = await request("GET", "/health");
      assert.equal(res.status, 200);
      assert.deepEqual(res.body, { status: "ok" });
    });

    it("unknown route returns 404 NOT_FOUND", async () => {
      assertError(await request("GET", "/nope"), 404, "NOT_FOUND");
    });

    it("malformed JSON returns 400 INVALID_JSON", async () => {
      assertError(await request("POST", "/api/tables", "{oops"), 400, "INVALID_JSON");
    });
  });

  describe("GET /api/tables/latest", () => {
    // The store is a singleton of this test process and tests run in order: this one has to stay
    // above every test that creates a table.
    it("returns 404 TABLE_NOT_FOUND before any table is created", async () => {
      assertError(await getLatest(), 404, "TABLE_NOT_FOUND");
    });

    it("returns the id and size of the latest table", async () => {
      const id = await createTable(7, 4);

      const res = await getLatest();
      assert.equal(res.status, 200);
      assert.deepEqual(res.body, { id, rowCount: 7, columnCount: 4 });
    });

    it("returns the newer table once it replaces the previous one", async () => {
      await createTable(7, 4);
      const id = await createTable(2, 5);

      assert.deepEqual((await getLatest()).body, { id, rowCount: 2, columnCount: 5 });
    });

    it("lets the client reopen the table and see a saved edit", async () => {
      const id = await createTable(3, 2);
      assert.equal((await patchCell(id, { row: 2, column: 1, value: "Hi" })).status, 200);

      const latest = (await getLatest()).body;
      assert.equal(latest.id, id);

      const rows = (await getRows(latest.id)).body.rows;
      assert.equal(rows[2][1], "Hi");
    });
  });

  describe("POST /api/tables", () => {
    it("creates a table", async () => {
      const res = await postTable({ rowCount: 5, columnCount: 3 });
      assert.equal(res.status, 201);
      assert.equal(typeof res.body.id, "string");
      assert.equal(res.body.rowCount, 5);
      assert.equal(res.body.columnCount, 3);
    });

    it("accepts the maximum size 1000x6", async () => {
      const res = await postTable({ rowCount: 1000, columnCount: 6 });
      assert.equal(res.status, 201);
      assert.equal(res.body.rowCount, 1000);
      assert.equal(res.body.columnCount, 6);
    });

    const invalid: [string, string][] = [
      ["1001 rows", JSON.stringify({ rowCount: 1001, columnCount: 3 })],
      ["7 columns", JSON.stringify({ rowCount: 5, columnCount: 7 })],
      ["0 rows", JSON.stringify({ rowCount: 0, columnCount: 3 })],
      ["0 columns", JSON.stringify({ rowCount: 5, columnCount: 0 })],
      ["fractional rows", JSON.stringify({ rowCount: 1.5, columnCount: 3 })],
      ["string rows", JSON.stringify({ rowCount: "5", columnCount: 3 })],
      ["empty object", "{}"],
      ["empty body", ""],
    ];
    for (const [name, body] of invalid) {
      it(`rejects ${name}`, async () => {
        assertError(await request("POST", "/api/tables", body), 400, "VALIDATION_ERROR");
      });
    }
  });

  describe("GET /api/tables/:id/rows", () => {
    let id: string;
    const ROWS = 120;
    const COLUMNS = 3;

    // The server keeps only the latest table, so every test gets its own.
    beforeEach(async () => {
      id = await createTable(ROWS, COLUMNS);
    });

    it("uses defaults offset=0 limit=50", async () => {
      const res = await getRows(id);
      assert.equal(res.status, 200);
      assert.equal(res.body.offset, 0);
      assert.equal(res.body.limit, 50);
      assert.equal(res.body.total, ROWS);
      assert.equal(res.body.rows.length, 50);
      for (const row of res.body.rows) {
        assert.equal(row.length, COLUMNS);
        for (const cell of row) {
          assert.equal(typeof cell, "string");
        }
      }
    });

    it("returns a partial last page", async () => {
      const res = await getRows(id, "?offset=100&limit=50");
      assert.equal(res.status, 200);
      assert.equal(res.body.total, ROWS);
      assert.equal(res.body.rows.length, 20);
    });

    it("returns no rows when offset is past the end", async () => {
      const res = await getRows(id, "?offset=500");
      assert.equal(res.status, 200);
      assert.equal(res.body.total, ROWS);
      assert.deepEqual(res.body.rows, []);
    });

    it("returns the same data on repeated requests", async () => {
      const first = await getRows(id, "?offset=10&limit=20");
      const second = await getRows(id, "?offset=10&limit=20");
      assert.deepEqual(second.body, first.body);
    });

    it("pages are consecutive slices of the same table", async () => {
      const all = await getRows(id, "?offset=0&limit=100");
      const tail = await getRows(id, "?offset=100&limit=100");
      const page = await getRows(id, "?offset=95&limit=10");
      assert.deepEqual(page.body.rows, [...all.body.rows.slice(95), ...tail.body.rows.slice(0, 5)]);
    });

    it("different tables hold different data", async () => {
      // Read table A before creating B: B replaces A on the server.
      const a = await getRows(id, "?limit=100");
      const other = await createTable(ROWS, COLUMNS);
      const b = await getRows(other, "?limit=100");
      assert.notDeepEqual(a.body.rows, b.body.rows);
    });

    const invalidQueries = [
      "?offset=-1",
      "?offset=abc",
      "?offset=1.5",
      "?limit=0",
      "?limit=101",
      "?limit=abc",
      "?limit=1.5",
    ];
    for (const query of invalidQueries) {
      it(`rejects ${query}`, async () => {
        assertError(await getRows(id, query), 400, "VALIDATION_ERROR");
      });
    }

    it("unknown table id returns 404 TABLE_NOT_FOUND", async () => {
      assertError(
        await getRows("00000000-0000-0000-0000-000000000000"),
        404,
        "TABLE_NOT_FOUND",
      );
    });
  });

  describe("PATCH /api/tables/:id/cells", () => {
    const ROWS = 3;
    const COLUMNS = 2;
    let id: string;

    beforeEach(async () => {
      id = await createTable(ROWS, COLUMNS);
    });

    it("saves the value and exposes it via GET rows", async () => {
      const rowsBefore = (await getRows(id)).body.rows;

      const res = await patchCell(id, { row: 1, column: 1, value: "Test" });
      assert.equal(res.status, 200);
      assert.deepEqual(res.body, { row: 1, column: 1, value: "Test" });

      const expected = structuredClone(rowsBefore);
      expected[1][1] = "Test";
      assert.deepEqual((await getRows(id)).body.rows, expected);
    });

    it("rejects a value that is too long", async () => {
      assertError(await patchCell(id, { row: 0, column: 0, value: "12345" }), 400, "VALIDATION_ERROR");
    });

    it("rejects a row outside the table", async () => {
      assertError(await patchCell(id, { row: ROWS, column: 0, value: "x" }), 400, "CELL_OUT_OF_RANGE");
    });

    it("rejects a column outside the table", async () => {
      assertError(await patchCell(id, { row: 0, column: COLUMNS, value: "x" }), 400, "CELL_OUT_OF_RANGE");
    });

    it("unknown table id returns 404 TABLE_NOT_FOUND", async () => {
      assertError(
        await patchCell("00000000-0000-0000-0000-000000000000", { row: 0, column: 0, value: "x" }),
        404,
        "TABLE_NOT_FOUND",
      );
    });
  });

  describe("only the latest table is kept", () => {
    it("a new table replaces the previous one", async () => {
      const idA = await createTable(3, 2);
      assert.equal((await getRows(idA)).status, 200);

      const idB = await createTable(4, 2);
      assert.notEqual(idB, idA);

      assertError(await getRows(idA), 404, "TABLE_NOT_FOUND");
      assertError(await patchCell(idA, { row: 0, column: 0, value: "x" }), 404, "TABLE_NOT_FOUND");

      const rowsB = await getRows(idB);
      assert.equal(rowsB.status, 200);
      assert.equal(rowsB.body.total, 4);

      const res = await patchCell(idB, { row: 0, column: 0, value: "ok" });
      assert.equal(res.status, 200);
      assert.deepEqual(res.body, { row: 0, column: 0, value: "ok" });
    });

    it("a rejected request with the old id does not touch the new table", async () => {
      const idA = await createTable(3, 2);
      const idB = await createTable(3, 2);
      const rowsBefore = (await getRows(idB)).body.rows;

      assertError(await patchCell(idA, { row: 0, column: 0, value: "x" }), 404, "TABLE_NOT_FOUND");

      assert.deepEqual((await getRows(idB)).body.rows, rowsBefore);
    });
  });
});
