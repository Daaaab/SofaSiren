export interface Env {
  DB: D1Database;
  PAIR_RATE_LIMITER: RateLimit;
  REGISTER_RATE_LIMITER: RateLimit;
  FIREBASE_PROJECT_ID?: string;
  FIREBASE_CLIENT_EMAIL?: string;
  FIREBASE_PRIVATE_KEY?: string;
}

export type AppEnv = {
  Bindings: Env;
  Variables: { deviceId: string };
};
