import { Hono } from "hono";
import { z } from "zod";
import { generateSecret, requireDevice, sha256Hex } from "../auth";
import type { AppEnv } from "../env";
import { endPairing } from "../pairings";

const RegisterBody = z.object({
  name: z.string().trim().min(1).max(64),
  platform: z
    .string()
    .transform((value) => value.toUpperCase())
    .pipe(z.enum(["ANDROID", "IOS"])),
});

export const devices = new Hono<AppEnv>();

// Unauthenticated by design: this is the only way to obtain credentials.
devices.post("/register", async (c) => {
  // CF-Connecting-IP is set on Cloudflare; local dev falls back to a shared bucket.
  const ip = c.req.header("CF-Connecting-IP") ?? "unknown";
  const limit = await c.env.REGISTER_RATE_LIMITER.limit({ key: `register:${ip}` });
  if (!limit.success) return c.json({ error: "Too many registrations, try again later" }, 429);

  const parsed = RegisterBody.safeParse(await c.req.json().catch(() => null));
  if (!parsed.success) {
    return c.json({ error: "Invalid request", details: parsed.error.issues }, 400);
  }

  const deviceId = `dev_${crypto.randomUUID()}`;
  const authSecret = generateSecret();
  const now = Date.now();

  await c.env.DB.prepare(
    `INSERT INTO devices (device_id, auth_secret_hash, display_name, platform, fcm_token, created_at, updated_at)
     VALUES (?, ?, ?, ?, NULL, ?, ?)`,
  )
    .bind(deviceId, await sha256Hex(authSecret), parsed.data.name, parsed.data.platform, now, now)
    .run();

  return c.json({ deviceId, authSecret }, 201);
});

// Device Reset: ends the Device's Pairing, then forgets the Device. The app must register again afterwards.
devices.delete("/me", requireDevice, async (c) => {
  const deviceId = c.get("deviceId");
  await endPairing(c.env.DB, deviceId);
  await c.env.DB.prepare("DELETE FROM devices WHERE device_id = ?").bind(deviceId).run();
  return c.body(null, 204);
});
