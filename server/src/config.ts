export const PORT = Number(process.env.PORT ?? 3000);
export const HOST = "0.0.0.0";

export const LIMITS = {
  maxRows: 1000,
  maxColumns: 6,
  maxCellLength: 4,
} as const;

export const PAGE = {
  defaultLimit: 50,
  maxLimit: 100,
} as const;
