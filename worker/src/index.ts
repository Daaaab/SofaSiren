export interface Env {
  DB: D1Database;
  FIREBASE_PROJECT_ID?: string;
  FIREBASE_CLIENT_EMAIL?: string;
  FIREBASE_PRIVATE_KEY?: string;
}

function json(data: unknown, status = 200): Response {
  return Response.json(data, { status });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/health") {
      return json({ ok: true, service: "sofa-siren-worker" });
    }

    if (request.method === "POST" && url.pathname === "/devices/register") {
      return json({ error: "Not implemented yet" }, 501);
    }

    if (request.method === "POST" && url.pathname === "/pair") {
      return json({ error: "Not implemented yet" }, 501);
    }

    if (request.method === "POST" && url.pathname === "/signals/send") {
      return json({ error: "Not implemented yet" }, 501);
    }

    return json({ error: "Not found" }, 404);
  },
};
