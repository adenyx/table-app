import { Router } from "express";
import { validate } from "../utils/validate.js";
import { createTableSchema, rowsQuerySchema } from "./tables.schemas.js";
import { createTable, getRows } from "./tables.service.js";

export const tablesRouter = Router();

tablesRouter.post("/", (req, res) => {
  const { rowCount, columnCount } = validate(createTableSchema, req.body);
  res.status(201).json(createTable(rowCount, columnCount));
});

tablesRouter.get("/:id/rows", (req, res) => {
  const { offset, limit } = validate(rowsQuerySchema, req.query);
  res.json(getRows(req.params.id, offset, limit));
});
