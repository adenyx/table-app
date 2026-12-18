import { randomUUID } from "node:crypto";
import { randomString } from "../utils/random.js";
import { HttpError } from "../errors.js";
import { getCurrentTable, getTable, saveTable } from "./tables.store.js";

export function createTable(rowCount: number, columnCount: number) {
  const id = randomUUID();
  const cells = Array.from({ length: rowCount }, () =>
    Array.from({ length: columnCount }, () => randomString(3, 4)),
  );

  saveTable({ id, cells });

  return { id, rowCount, columnCount };
}

export function getLatestTable() {
  const table = getCurrentTable();
  if (!table) {
    throw new HttpError(404, "TABLE_NOT_FOUND", "No table has been created yet");
  }

  // A table always has at least one row and one column (see createTableSchema).
  return { id: table.id, rowCount: table.cells.length, columnCount: table.cells[0].length };
}

export function getRows(id: string, offset: number, limit: number) {
  const table = getTable(id);
  if (!table) {
    throw new HttpError(404, "TABLE_NOT_FOUND", "Table not found or replaced by a newer one");
  }

  return {
    offset,
    limit,
    total: table.cells.length,
    rows: table.cells.slice(offset, offset + limit),
  };
}

export function updateCell(id: string, row: number, column: number, value: string) {
  const table = getTable(id);
  if (!table) {
    throw new HttpError(404, "TABLE_NOT_FOUND", "Table not found or replaced by a newer one");
  }

  const cellsRow = table.cells[row];
  if (!cellsRow || column >= cellsRow.length) {
    throw new HttpError(
      400,
      "CELL_OUT_OF_RANGE",
      `Cell (${row}, ${column}) is outside the table`,
    );
  }

  cellsRow[column] = value;
  return { row, column, value };
}
