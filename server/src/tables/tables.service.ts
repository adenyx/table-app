import { randomUUID } from "node:crypto";
import { randomString } from "../utils/random.js";
import { saveTable } from "./tables.store.js";

export function createTable(rowCount: number, columnCount: number) {
  const id = randomUUID();
  const cells = Array.from({ length: rowCount }, () =>
    Array.from({ length: columnCount }, () => randomString(3, 4)),
  );

  saveTable({ id, cells });

  return { id, rowCount, columnCount };
}
