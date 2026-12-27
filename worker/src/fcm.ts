import type { Env } from "./env";

/**
 * Firebase Cloud Messaging, HTTP v1. The service account is used to sign a JWT with WebCrypto (RS256),
 * which is exchanged for an OAuth access token. The token is cached per isolate until shortly before it expires.
 */

const TOKEN_URL = "https://oauth2.googleapis.com/token";
const FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
const REFRESH_MARGIN_MS = 60 * 1000;

/** The service account secrets are not configured (for example, a fresh local checkout). */
export class FcmNotConfiguredError extends Error {}

/** The message could not be handed to FCM: network failure, Google outage, rate limit or bad credentials. */
export class FcmUnavailableError extends Error {}

export interface DataMessage {
  /** The receiving Device's FCM registration token. */
  token: string;
  /** Data-only payload. FCM requires every value to be a string. */
  data: Record<string, string>;
  /** How long FCM may hold the message for an offline Device before dropping it. */
  ttlSeconds: number;
}

/** `token-invalid` means FCM says this token will never work again, so it should be forgotten. */
export type SendResult = "delivered" | "token-invalid";

let cachedAccessToken: { value: string; expiresAt: number } | null = null;

function base64UrlEncode(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function base64UrlEncodeText(text: string): string {
  return base64UrlEncode(new TextEncoder().encode(text));
}

function pemToDer(pem: string): ArrayBuffer {
  const base64 = pem.replace(/-----(BEGIN|END) PRIVATE KEY-----/g, "").replace(/\s+/g, "");
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes.buffer;
}

function serviceAccount(env: Env): { projectId: string; clientEmail: string; privateKey: string } {
  const { FIREBASE_PROJECT_ID: projectId, FIREBASE_CLIENT_EMAIL: clientEmail, FIREBASE_PRIVATE_KEY } = env;
  if (!projectId || !clientEmail || !FIREBASE_PRIVATE_KEY) {
    throw new FcmNotConfiguredError("FIREBASE_PROJECT_ID, FIREBASE_CLIENT_EMAIL and FIREBASE_PRIVATE_KEY must be set");
  }
  // Secrets pasted into .dev.vars or `wrangler secret put` often keep the literal "\n" sequences.
  return { projectId, clientEmail, privateKey: FIREBASE_PRIVATE_KEY.replace(/\\n/g, "\n") };
}

async function signAssertion(clientEmail: string, privateKey: string, nowSeconds: number): Promise<string> {
  const header = base64UrlEncodeText(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = base64UrlEncodeText(
    JSON.stringify({
      iss: clientEmail,
      scope: FCM_SCOPE,
      aud: TOKEN_URL,
      iat: nowSeconds,
      exp: nowSeconds + 3600,
    }),
  );
  const unsigned = `${header}.${claims}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToDer(privateKey),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned));
  return `${unsigned}.${base64UrlEncode(new Uint8Array(signature))}`;
}

async function accessToken(env: Env): Promise<string> {
  const now = Date.now();
  if (cachedAccessToken && cachedAccessToken.expiresAt - REFRESH_MARGIN_MS > now) {
    return cachedAccessToken.value;
  }

  const { clientEmail, privateKey } = serviceAccount(env);
  const assertion = await signAssertion(clientEmail, privateKey, Math.floor(now / 1000));
  const response = await fetch(TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  }).catch(() => {
    throw new FcmUnavailableError("Could not reach Google's OAuth server");
  });
  if (!response.ok) throw new FcmUnavailableError(`OAuth token request failed with status ${response.status}`);

  const body = (await response.json()) as { access_token: string; expires_in: number };
  console.log(`[fcm] OAuth access token fetched, valid for ${body.expires_in}s`);
  cachedAccessToken = { value: body.access_token, expiresAt: now + body.expires_in * 1000 };
  return body.access_token;
}

/** FCM error details are nested in `error.details[].errorCode`, for example "UNREGISTERED". */
function hasErrorCode(body: unknown, code: string): boolean {
  const details = (body as { error?: { details?: Array<{ errorCode?: string }> } } | null)?.error?.details ?? [];
  return details.some((detail) => detail.errorCode === code);
}

/**
 * Hands a data-only, high-priority message to FCM. Throws if the hand-over fails for a reason
 * other than a dead token; the caller turns that into an error for the Sender.
 */
export async function sendDataMessage(env: Env, message: DataMessage): Promise<SendResult> {
  const { projectId } = serviceAccount(env);
  const token = await accessToken(env);
  const tokenTail = message.token.slice(-8);
  console.log(`[fcm] sending type=${message.data.type ?? "?"} to token ...${tokenTail} (ttl ${message.ttlSeconds}s)`);

  const response = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      message: {
        token: message.token,
        data: message.data,
        android: { priority: "HIGH", ttl: `${message.ttlSeconds}s` },
      },
    }),
  }).catch(() => {
    throw new FcmUnavailableError("Could not reach FCM");
  });

  if (response.ok) {
    console.log(`[fcm] delivered to FCM, status ${response.status}, token ...${tokenTail}`);
    return "delivered";
  }

  const body = await response.json().catch(() => null);
  if (hasErrorCode(body, "UNREGISTERED")) {
    console.warn(`[fcm] token ...${tokenTail} is UNREGISTERED: the app was reinstalled or its data cleared`);
    return "token-invalid";
  }

  if (response.status === 401) cachedAccessToken = null; // the cached OAuth token was rejected; fetch a new one next time
  console.error(`[fcm] rejected with status ${response.status}: ${JSON.stringify(body)}`);
  throw new FcmUnavailableError(`FCM rejected the message with status ${response.status}`);
}
