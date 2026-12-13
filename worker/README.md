# Sofa Siren Worker (Cloudflare Workers + D1)

TypeScript backend relaying trusted **Find My Phone** and **Emergency SOS** signals via Firebase Cloud Messaging (FCM HTTP v1).

## Setup

1. Install dependencies:
   ```bash
   cd worker
   npm install
   ```

2. Create the D1 database and put its `database_id` into `wrangler.toml`:
   ```bash
   npx wrangler d1 create sofa-siren-db
   ```

3. Apply D1 migrations locally (and later remotely):
   ```bash
   npm run db:migrate:local
   ```

4. Copy `.dev.vars.example` to `.dev.vars` and fill in your Firebase Service Account values for local runs.

5. Run locally:
   ```bash
   npm run dev
   ```

6. Set production secrets before deploying:
   ```bash
   npx wrangler secret put FIREBASE_PROJECT_ID
   npx wrangler secret put FIREBASE_CLIENT_EMAIL
   npx wrangler secret put FIREBASE_PRIVATE_KEY
   npm run deploy
   ```
