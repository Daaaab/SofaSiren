import { Hono } from "hono";
import { z } from "zod";
import { requireDevice } from "../auth";
import { FcmNotConfiguredError, FcmUnavailableError, type SendResult, sendDataMessage } from "../fcm";
import type { AppEnv } from "../env";
import { findPeerPushToken } from "../pairings";

/** A Signal that FCM has not delivered after this long is dropped, for both Find and SOS. */
const SIGNAL_TTL_SECONDS = 5 * 60;

const NOT_PAIRED = "Not paired. Pair with another device first.";
const TARGET_NOT_READY = "The other device cannot receive signals right now. Ask it to open the app.";
const UNREACHABLE = "Could not reach the other device. Try again.";

const SendBody = z.discriminatedUnion("type", [
  z.object({ type: z.literal("FIND") }),
  z.object({
    type: z.literal("SOS"),
    // The Sender's position, if it chose to share it. It is passed on in the message and never stored.
    location: z
      .object({
        lat: z.number().min(-90).max(90),
        lng: z.number().min(-180).max(180),
      })
      .optional(),
  }),
]);

export const signals = new Hono<AppEnv>();

signals.use("*", requireDevice);

/**
 * Sends a Find or SOS Signal from this Device to its Peer. Fire-and-forget: nothing is stored and
 * there is no receipt. 202 means FCM accepted the message, not that the Target's phone rang.
 */
signals.post("/send", async (c) => {
  const deviceId = c.get("deviceId");

  const parsed = SendBody.safeParse(await c.req.json().catch(() => null));
  if (!parsed.success) return c.json({ error: "Invalid request", details: parsed.error.issues }, 400);

  const target = await findPeerPushToken(c.env.DB, deviceId);
  if (!target) {
    console.warn(`[signal] ${parsed.data.type} from ${deviceId} refused: not paired`);
    return c.json({ error: NOT_PAIRED }, 409);
  }
  if (!target.fcmToken) {
    console.warn(`[signal] ${parsed.data.type} from ${deviceId} refused: peer ${target.id} has no push token yet`);
    return c.json({ error: TARGET_NOT_READY }, 409);
  }
  console.log(`[signal] ${parsed.data.type} from ${deviceId} to peer ${target.id}`);

  const sender = await c.env.DB.prepare("SELECT display_name FROM devices WHERE device_id = ?")
    .bind(deviceId)
    .first<{ display_name: string }>();

  const data: Record<string, string> = {
    type: parsed.data.type,
    sender_id: deviceId,
    sender_name: sender?.display_name ?? "",
    sent_at: String(Date.now()),
  };
  if (parsed.data.type === "SOS" && parsed.data.location) {
    data.lat = String(parsed.data.location.lat);
    data.lng = String(parsed.data.location.lng);
  }

  let result: SendResult;
  try {
    result = await sendDataMessage(c.env, { token: target.fcmToken, data, ttlSeconds: SIGNAL_TTL_SECONDS });
  } catch (error) {
    if (error instanceof FcmNotConfiguredError) {
      console.error("[signal] not sent, FCM not configured:", error.message);
      return c.json({ error: "Signals are not configured on this server" }, 503);
    }
    if (error instanceof FcmUnavailableError) {
      console.error("[signal] hand-over to FCM failed:", error.message);
      return c.json({ error: UNREACHABLE }, 502);
    }
    throw error;
  }

  if (result === "token-invalid") {
    // The Target reinstalled or cleared its data. Forget the dead token; the Pairing stays,
    // so the Sender decides whether to unpair (see docs/adr/0002 and the glossary).
    console.warn(`[signal] peer ${target.id} token was dead, cleared it`);
    await c.env.DB.prepare("UPDATE devices SET fcm_token = NULL, updated_at = ? WHERE device_id = ?")
      .bind(Date.now(), target.id)
      .run();
    return c.json({ error: TARGET_NOT_READY }, 409);
  }

  console.log(`[signal] accepted by FCM for peer ${target.id}`);
  return c.body(null, 202);
});
