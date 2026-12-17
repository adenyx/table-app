import { z } from "zod";
import { LIMITS, PAGE } from "../config.js";

export const createTableSchema = z.object(
  {
    rowCount: z
      .int({ error: "must be an integer" })
      .min(1, "must be at least 1")
      .max(LIMITS.maxRows, `must be at most ${LIMITS.maxRows}`),
    columnCount: z
      .int({ error: "must be an integer" })
      .min(1, "must be at least 1")
      .max(LIMITS.maxColumns, `must be at most ${LIMITS.maxColumns}`),
  },
  { error: "must be a JSON object" },
);

export type CreateTableInput = z.infer<typeof createTableSchema>;

// Query-string values arrive as strings, hence z.coerce.
export const rowsQuerySchema = z.object({
  offset: z.coerce
    .number({ error: "must be an integer" })
    .int({ error: "must be an integer" })
    .min(0, "must be at least 0")
    .default(0),
  limit: z.coerce
    .number({ error: "must be an integer" })
    .int({ error: "must be an integer" })
    .min(1, "must be at least 1")
    .max(PAGE.maxLimit, `must be at most ${PAGE.maxLimit}`)
    .default(PAGE.defaultLimit),
});

// Cell colour is local UI state and is intentionally not part of this contract.
export const updateCellSchema = z.object(
  {
    row: z
      .int({ error: "must be an integer" })
      .min(0, "must be at least 0"),
    column: z
      .int({ error: "must be an integer" })
      .min(0, "must be at least 0"),
    value: z
      .string({ error: "must be a string" })
      .max(LIMITS.maxCellLength, `must be at most ${LIMITS.maxCellLength} characters`),
  },
  { error: "must be a JSON object" },
);
