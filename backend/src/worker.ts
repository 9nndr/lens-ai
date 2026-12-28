/**
 * Lens AI backend (Cloudflare Worker).
 *
 * The OpenAI key lives only here, as a Worker secret:
 *   wrangler secret put OPENAI_API_KEY
 * It is never in the APK, never in Kotlin, never in the repository.
 *
 * The worker validates the request, checks the image type and size, forwards the image and
 * the instruction to the OpenAI images API and returns the result. It stores nothing: the
 * photo is streamed through and never written to KV, R2 or a log.
 */

export interface Env {
  OPENAI_API_KEY: string;
  /** Optional shared token the app must send as "Authorization: Bearer <token>". */
  APP_TOKEN?: string;
  RATE_LIMIT?: KVNamespace;
}

const MODEL = "gpt-image-1";
const MAX_BYTES = 15 * 1024 * 1024;
const ALLOWED_TYPES = ["image/jpeg", "image/png", "image/webp"];
const LIMIT_PER_HOUR = 20;
const PROMPT_MAX = 4000;

const memoryHits = new Map<string, { count: number; hour: string }>();

function cors(): Record<string, string> {
  return {
    "access-control-allow-origin": "*",
    "access-control-allow-headers": "authorization, content-type",
    "access-control-allow-methods": "POST, OPTIONS",
  };
}

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", ...cors() },
  });
}

function fail(message: string, status: number): Response {
  return json({ error: { message } }, status);
}

async function tooMany(clientKey: string, env: Env): Promise<boolean> {
  const hour = new Date().toISOString().slice(0, 13);
  if (env.RATE_LIMIT) {
    const key = `rl:${clientKey}:${hour}`;
    const current = Number((await env.RATE_LIMIT.get(key)) || "0");
    if (current >= LIMIT_PER_HOUR) return true;
    await env.RATE_LIMIT.put(key, String(current + 1), { expirationTtl: 3700 });
    return false;
  }
  const entry = memoryHits.get(clientKey);
  if (!entry || entry.hour !== hour) {
    memoryHits.set(clientKey, { count: 1, hour });
    return false;
  }
  entry.count += 1;
  return entry.count > LIMIT_PER_HOUR;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname === "/health") {
      return json({ ok: true, model: MODEL, key: Boolean(env.OPENAI_API_KEY) });
    }
    if (url.pathname !== "/v1/edit") return fail("Not found", 404);
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: cors() });
    if (request.method !== "POST") return fail("Method not allowed", 405);
    if (!env.OPENAI_API_KEY) return fail("The server has no OPENAI_API_KEY secret.", 500);

    if (env.APP_TOKEN) {
      const auth = request.headers.get("authorization") || "";
      if (auth !== `Bearer ${env.APP_TOKEN}`) return fail("Unauthorized", 401);
    }

    const clientKey = request.headers.get("cf-connecting-ip") || "unknown";
    if (await tooMany(clientKey, env)) return fail("Too many requests, try again later.", 429);

    const contentType = request.headers.get("content-type") || "";
    if (!contentType.toLowerCase().startsWith("multipart/form-data")) {
      return fail("Expected multipart/form-data.", 415);
    }

    let form: FormData;
    try {
      form = await request.formData();
    } catch {
      return fail("The form body could not be read.", 400);
    }

    const image = form.get("image");
    if (!(image instanceof File)) return fail("The image field is missing.", 400);
    if (image.size > MAX_BYTES) return fail("The image is larger than 15 MB.", 413);
    if (!ALLOWED_TYPES.includes(image.type)) {
      return fail("Only JPEG, PNG and WebP images are accepted.", 415);
    }

    const prompt = String(form.get("prompt") || "").slice(0, PROMPT_MAX).trim();
    if (prompt.length < 3) return fail("The instruction is empty.", 400);

    const upstream = new FormData();
    upstream.set("model", MODEL);
    upstream.set("image", image, "photo.jpg");
    upstream.set("prompt", prompt);
    upstream.set("n", "1");
    upstream.set("size", "auto");
    upstream.set("quality", "high");
    upstream.set("input_fidelity", "high");

    let response: Response;
    try {
      response = await fetch("https://api.openai.com/v1/images/edits", {
        method: "POST",
        headers: { authorization: `Bearer ${env.OPENAI_API_KEY}` },
        body: upstream,
      });
    } catch (error) {
      return fail(`Could not reach OpenAI: ${(error as Error).message}`, 502);
    }

    const text = await response.text();
    return new Response(text, {
      status: response.status,
      headers: { "content-type": "application/json", ...cors() },
    });
  },
};
