import { Hono } from "hono";
import type { AppEnv } from "./env";
import { devices } from "./routes/devices";
import { pairing } from "./routes/pairing";

const app = new Hono<AppEnv>();

app.get("/health", (c) => c.json({ ok: true, service: "sofa-siren-worker" }));

app.route("/devices", devices);
app.route("/pairing", pairing);

app.post("/signals/send", (c) => c.json({ error: "Not implemented yet" }, 501));

app.notFound((c) => c.json({ error: "Not found" }, 404));

app.onError((error, c) => {
  console.error("Unhandled error", error);
  return c.json({ error: "Internal server error" }, 500);
});

export default app;
