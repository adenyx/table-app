import { randomUUID } from "node:crypto";
import { randomString } from "../utils/random.js";
import { HttpError } from "../errors.js";
import { getTable, saveTable } from "./tables.store.js";

export function createTable(rowCount: number, columnCount: number) {
  const id = randomUUID();
  const cells = Array.from({ length: rowCount }, () =>
    Array.from({ length: columnCount }, () => randomString(3, 4)),
  );

  saveTable({ id, cells });

  return { id, rowCount, columnCount };
}

export function getRows(id: string, offset: number, limit: number) {
  const table = getTable(id);
  if (!table) {
    throw new HttpError(404, "TABLE_NOT_FOUND", `Table "${id}" not found`);
  }

  return {
    offset,
    limit,
    total: table.cells.length,
    rows: table.cells.slice(offset, offset + limit),
  };
}
