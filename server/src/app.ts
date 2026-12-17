import express from "express";
import { errorHandler, notFoundHandler } from "./errors.js";
import { tablesRouter } from "./tables/tables.router.js";

export function createApp() {
  const app = express();
  app.use(express.json());

  app.get("/health", (_req, res) => {
    res.json({ status: "ok" });
  });

  app.use("/api/tables", tablesRouter);

  app.use(notFoundHandler);
  app.use(errorHandler);

  return app;
}
