export type Table = { id: string; cells: string[][] };

// The server holds a single table: saving a new one replaces the previous one.
let currentTable: Table | null = null;

export function saveTable(table: Table): void {
  currentTable = table;
}

export function getCurrentTable(): Table | undefined {
  return currentTable ?? undefined;
}

export function getTable(id: string): Table | undefined {
  return currentTable?.id === id ? currentTable : undefined;
}
