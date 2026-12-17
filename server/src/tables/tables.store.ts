export type Table = { id: string; cells: string[][] };

const tables = new Map<string, Table>();

export function saveTable(table: Table): void {
  tables.set(table.id, table);
}

export function getTable(id: string): Table | undefined {
  return tables.get(id);
}
