import { createApp } from "./app.js";
import { HOST, PORT } from "./config.js";

createApp().listen(PORT, HOST, () => {
  console.log(`Server on http://${HOST}:${PORT}`);
});
