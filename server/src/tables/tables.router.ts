import { Router } from "express";
import { validate } from "../utils/validate.js";
import {
  createTableSchema,
  rowsQuerySchema,
  updateCellSchema,
} from "./tables.schemas.js";
import { createTable, getLatestTable, getRows, updateCell } from "./tables.service.js";

export const tablesRouter = Router();

tablesRouter.post("/", (req, res) => {
  const { rowCount, columnCount } = validate(createTableSchema, req.body);
  res.status(201).json(createTable(rowCount, columnCount));
});

tablesRouter.get("/latest", (_req, res) => {
  res.json(getLatestTable());
});

tablesRouter.get("/:id/rows", (req, res) => {
  const { offset, limit } = validate(rowsQuerySchema, req.query);
  res.json(getRows(req.params.id, offset, limit));
});

tablesRouter.patch("/:id/cells", (req, res) => {
  const { row, column, value } = validate(updateCellSchema, req.body);
  res.json(updateCell(req.params.id, row, column, value));
});
