import { createMiddleware } from "hono/factory";
import type { AppEnv } from "./env";

export async function sha256Hex(input: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** 256-bit random secret, base64url-encoded. Returned to the client once, never stored. */
export function generateSecret(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  return btoa(String.fromCharCode(...bytes))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");
}

function constantTimeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

/**
 * Parses `Authorization: Bearer <deviceId>.<secret>` and checks the secret
 * against the stored SHA-256 hash. Returns the device id, or null if invalid.
 */
async function authenticateBearer(header: string | undefined, db: D1Database): Promise<string | null> {
  if (!header?.startsWith("Bearer ")) return null;

  const token = header.slice("Bearer ".length).trim();
  const separator = token.indexOf(".");
  if (separator <= 0 || separator === token.length - 1) return null;

  const deviceId = token.slice(0, separator);
  const secret = token.slice(separator + 1);

  const row = await db
    .prepare("SELECT auth_secret_hash FROM devices WHERE device_id = ?")
    .bind(deviceId)
    .first<{ auth_secret_hash: string }>();
  if (!row) return null;

  const presentedHash = await sha256Hex(secret);
  return constantTimeEqual(presentedHash, row.auth_secret_hash) ? deviceId : null;
}

/** Protects a route group: rejects unauthenticated requests, otherwise sets `deviceId`. */
export const requireDevice = createMiddleware<AppEnv>(async (c, next) => {
  const deviceId = await authenticateBearer(c.req.header("Authorization"), c.env.DB);
  if (!deviceId) return c.json({ error: "Unauthorized" }, 401);

  c.set("deviceId", deviceId);
  await next();
});
