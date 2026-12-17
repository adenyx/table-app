import type { z } from "zod";
import { HttpError } from "../errors.js";

/** Parses `data` with `schema`, or throws HttpError(400, VALIDATION_ERROR) listing all issues. */
export function validate<T extends z.ZodType>(schema: T, data: unknown): z.output<T> {
  const result = schema.safeParse(data);
  if (result.success) {
    return result.data;
  }

  const message = result.error.issues
    .map((issue) => `${issue.path.map(String).join(".") || "body"}: ${issue.message}`)
    .join("; ");
  throw new HttpError(400, "VALIDATION_ERROR", message);
}
