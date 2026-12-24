import { Hono } from "hono";
import { z } from "zod";
import { requireDevice } from "../auth";
import type { AppEnv } from "../env";

const CODE_TTL_MS = 5 * 60 * 1000;
const CODE_LENGTH = 8;
// 30 symbols. Omits 0, 1, I, L, O and U so codes are easy to read and type.
const CODE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ";
const CODE_PATTERN = /^[23456789ABCDEFGHJKMNPQRSTVWXYZ]{8}$/;
const MAX_CREATE_ATTEMPTS = 3;

const ClaimBody = z.object({
  code: z
    .string()
    .transform((value) => value.toUpperCase().replace(/[\s-]/g, ""))
    .pipe(z.string().regex(CODE_PATTERN, "Invalid code format")),
});

/** Cryptographically random code. Rejection sampling avoids modulo bias (240 = 30 × 8). */
function generatePairingCode(): string {
  const out: string[] = [];
  const byte = new Uint8Array(1);
  while (out.length < CODE_LENGTH) {
    crypto.getRandomValues(byte);
    if (byte[0] < 240) out.push(CODE_ALPHABET[byte[0] % CODE_ALPHABET.length]);
  }
  return out.join("");
}

function isUniqueViolation(error: unknown): boolean {
  return error instanceof Error && /UNIQUE constraint failed/.test(error.message);
}

const ALREADY_PAIRED = "Already paired. Unpair first.";
const INVALID_CODE = "Code is invalid, expired, or already used";

/** A Device belongs to at most one Pairing. */
async function isPaired(db: D1Database, deviceId: string): Promise<boolean> {
  const row = await db
    .prepare("SELECT 1 AS paired FROM pairing_members WHERE device_id = ?")
    .bind(deviceId)
    .first();
  return row !== null;
}

export const pairing = new Hono<AppEnv>();

pairing.use("*", requireDevice);

pairing.post("/create", async (c) => {
  const deviceId = c.get("deviceId");
  if (await isPaired(c.env.DB, deviceId)) return c.json({ error: ALREADY_PAIRED }, 409);

  const now = Date.now();
  // Clean up expired codes. A Creator has at most one valid code, so also drop this Device's unused ones.
  await c.env.DB.prepare(
    "DELETE FROM pairing_codes WHERE expires_at < ? OR (creator_device_id = ? AND used_at IS NULL)",
  )
    .bind(now, deviceId)
    .run();

  for (let attempt = 0; attempt < MAX_CREATE_ATTEMPTS; attempt++) {
    const code = generatePairingCode();
    try {
      await c.env.DB.prepare(
        "INSERT INTO pairing_codes (code, creator_device_id, expires_at) VALUES (?, ?, ?)",
      )
        .bind(code, deviceId, now + CODE_TTL_MS)
        .run();
      return c.json({ code, expiresIn: CODE_TTL_MS / 1000 }, 201);
    } catch (error) {
      if (!isUniqueViolation(error)) throw error;
    }
  }
  return c.json({ error: "Could not create a pairing code" }, 500);
});

pairing.post("/claim", async (c) => {
  const deviceId = c.get("deviceId");

  const limit = await c.env.PAIR_RATE_LIMITER.limit({ key: `claim:${deviceId}` });
  if (!limit.success) return c.json({ error: "Too many attempts, try again later" }, 429);

  const parsed = ClaimBody.safeParse(await c.req.json().catch(() => null));
  if (!parsed.success) {
    return c.json({ error: "Invalid request", details: parsed.error.issues }, 400);
  }
  const code = parsed.data.code;

  const pending = await c.env.DB.prepare("SELECT creator_device_id FROM pairing_codes WHERE code = ?")
    .bind(code)
    .first<{ creator_device_id: string }>();
  if (!pending) return c.json({ error: INVALID_CODE }, 400);

  // Both Devices must be unpaired. A Creator who has paired since making the code leaves it invalid.
  if (await isPaired(c.env.DB, deviceId)) return c.json({ error: ALREADY_PAIRED }, 409);
  if (await isPaired(c.env.DB, pending.creator_device_id)) return c.json({ error: INVALID_CODE }, 400);

  const now = Date.now();
  const pairingId = crypto.randomUUID();

  // One D1 batch runs as a single transaction. The UPDATE is the guard: it only
  // succeeds for an unused, unexpired code claimed by a different device. The
  // INSERTs match on `used_at = now`, so they only write the Pairing for this exact claim.
  // If either Device joined another Pairing since the checks above, the primary key on
  // pairing_members fails and the whole batch, including the UPDATE, is rolled back.
  let results: D1Result[];
  try {
    results = await c.env.DB.batch([
      c.env.DB.prepare(
        `UPDATE pairing_codes
         SET used_at = ?, used_by_device_id = ?
         WHERE code = ? AND used_at IS NULL AND expires_at > ? AND creator_device_id != ?`,
      ).bind(now, deviceId, code, now, deviceId),
      c.env.DB.prepare(
        `INSERT INTO pairings (pairing_id, created_at)
         SELECT ?, ?
         FROM pairing_codes
         WHERE code = ? AND used_by_device_id = ? AND used_at = ?`,
      ).bind(pairingId, now, code, deviceId, now),
      c.env.DB.prepare(
        `INSERT INTO pairing_members (device_id, pairing_id)
         SELECT creator_device_id, ?
         FROM pairing_codes
         WHERE code = ? AND used_by_device_id = ? AND used_at = ?`,
      ).bind(pairingId, code, deviceId, now),
      c.env.DB.prepare(
        `INSERT INTO pairing_members (device_id, pairing_id)
         SELECT used_by_device_id, ?
         FROM pairing_codes
         WHERE code = ? AND used_by_device_id = ? AND used_at = ?`,
      ).bind(pairingId, code, deviceId, now),
    ]);
  } catch (error) {
    if (isUniqueViolation(error)) return c.json({ error: ALREADY_PAIRED }, 409);
    throw error;
  }

  if (results[0].meta.changes !== 1) {
    return c.json({ error: INVALID_CODE }, 400);
  }

  const peer = await c.env.DB.prepare(
    "SELECT device_id, display_name, platform FROM devices WHERE device_id = ?",
  )
    .bind(pending.creator_device_id)
    .first<{ device_id: string; display_name: string; platform: string }>();

  return c.json({
    paired: true,
    peer: peer ? { id: peer.device_id, name: peer.display_name, platform: peer.platform } : null,
  });
});
