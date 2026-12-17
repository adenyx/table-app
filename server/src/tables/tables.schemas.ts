import { z } from "zod";
import { LIMITS } from "../config.js";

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
