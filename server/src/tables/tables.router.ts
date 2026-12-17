import { Router } from "express";
import { validate } from "../utils/validate.js";
import { createTableSchema } from "./tables.schemas.js";
import { createTable } from "./tables.service.js";

export const tablesRouter = Router();

tablesRouter.post("/", (req, res) => {
  const { rowCount, columnCount } = validate(createTableSchema, req.body);
  res.status(201).json(createTable(rowCount, columnCount));
});
