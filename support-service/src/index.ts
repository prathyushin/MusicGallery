interface Env {
  DB: D1Database;
  ASSETS: Fetcher;
  REPORT_LIMITER: { limit(input: { key: string }): Promise<{ success: boolean }> };
  ADMIN_LIMITER: { limit(input: { key: string }): Promise<{ success: boolean }> };
  ADMIN_PASSWORD: string;
  SESSION_SECRET: string;
  TELEGRAM_BOT_TOKEN?: string;
  TELEGRAM_CHAT_ID?: string;
}

type ReportStatus = "NEW" | "INVESTIGATING" | "FIXED" | "WONT_FIX" | "DUPLICATE";
const CATEGORIES = new Set(["BUG_CRASH", "FEATURE_IDEA", "UI_UX", "GENERAL"]);
const STATUSES = new Set<ReportStatus>(["NEW", "INVESTIGATING", "FIXED", "WONT_FIX", "DUPLICATE"]);
const SESSION_SECONDS = 60 * 60 * 24 * 7;
const encoder = new TextEncoder();

function json(data: unknown, status = 200, headers: HeadersInit = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...headers }
  });
}

function bounded(value: unknown, max: number): string | null {
  if (typeof value !== "string") return null;
  const clean = value.replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, "").trim();
  return clean.length <= max ? clean : null;
}

function getCookie(request: Request, name: string): string | null {
  const cookie = request.headers.get("Cookie") ?? "";
  const item = cookie.split(";").map(part => part.trim()).find(part => part.startsWith(name + "="));
  return item ? item.slice(name.length + 1) : null;
}

function constantTimeEqual(a: string, b: string): boolean {
  const aa = encoder.encode(a);
  const bb = encoder.encode(b);
  let diff = aa.length ^ bb.length;
  const length = Math.max(aa.length, bb.length);
  for (let i = 0; i < length; i++) diff |= (aa[i] ?? 0) ^ (bb[i] ?? 0);
  return diff === 0;
}

async function sign(value: string, secret: string): Promise<string> {
  const key = await crypto.subtle.importKey("raw", encoder.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const signature = await crypto.subtle.sign("HMAC", key, encoder.encode(value));
  return btoa(String.fromCharCode(...new Uint8Array(signature))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

async function makeSession(secret: string): Promise<string> {
  const expires = Math.floor(Date.now() / 1000) + SESSION_SECONDS;
  const nonce = crypto.randomUUID();
  const payload = expires + "." + nonce;
  return payload + "." + await sign(payload, secret);
}

async function validSession(request: Request, secret: string): Promise<boolean> {
  const token = getCookie(request, "__Host-mg_admin");
  if (!token) return false;
  const parts = token.split(".");
  if (parts.length !== 3) return false;
  const [expiresText, nonce, signature] = parts;
  const expires = Number(expiresText);
  if (!Number.isSafeInteger(expires) || expires < Math.floor(Date.now() / 1000) || !nonce || !signature) return false;
  const payload = expiresText + "." + nonce;
  return constantTimeEqual(signature, await sign(payload, secret));
}

function adminCookie(value: string, maxAge: number): string {
  return `__Host-mg_admin=${value}; Path=/; Max-Age=${maxAge}; Secure; HttpOnly; SameSite=Strict`;
}

function sameOrigin(request: Request): boolean {
  const origin = request.headers.get("Origin");
  return origin === new URL(request.url).origin;
}

async function adminRequired(request: Request, env: Env): Promise<boolean> {
  return Boolean(env.SESSION_SECRET && await validSession(request, env.SESSION_SECRET));
}

async function handleSubmit(request: Request, env: Env): Promise<Response> {
  const ip = request.headers.get("CF-Connecting-IP") ?? "unknown";
  const limit = await env.REPORT_LIMITER.limit({ key: ip });
  if (!limit.success) return json({ error: "Too many reports. Please try again later." }, 429);

  const rawBody = await request.text();
  if (encoder.encode(rawBody).length > 20_000) return json({ error: "Report is too large." }, 413);

  let input: Record<string, unknown>;
  try { input = JSON.parse(rawBody) as Record<string, unknown>; }
  catch { return json({ error: "Invalid JSON." }, 400); }

  if (input.website && String(input.website).trim()) return json({ error: "Invalid submission." }, 400);
  const category = bounded(input.category, 32);
  const message = bounded(input.message, 4_000);
  const contact = input.contact === undefined || input.contact === "" ? null : bounded(input.contact, 254);
  if (!category || !CATEGORIES.has(category)) return json({ error: "Choose a valid report category." }, 400);
  if (!message || message.length < 8) return json({ error: "Please describe the issue in at least 8 characters." }, 400);
  if (input.contact && (!contact || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(contact))) {
    return json({ error: "Enter a valid optional contact email or leave it blank." }, 400);
  }

  const appVersion = bounded(input.appVersion, 40);
  const buildNumber = bounded(input.buildNumber, 24);
  const androidVersion = bounded(input.androidVersion, 40);
  const deviceModel = bounded(input.deviceModel, 100);
  const api = Number(input.androidApi);
  const androidApi = Number.isInteger(api) && api >= 1 && api <= 100 ? api : null;
  let diagnosticsJson: string | null = null;
  if (input.diagnostics && typeof input.diagnostics === "object" && !Array.isArray(input.diagnostics)) {
    const safe = input.diagnostics as Record<string, unknown>;
    const crashTrace = bounded(safe.crashTrace, 6_000);
    const theme = bounded(safe.theme, 40);
    const experienceMode = bounded(safe.experienceMode, 40);
    diagnosticsJson = JSON.stringify({ crashTrace, theme, experienceMode });
  }

  const id = `MG-${new Date().getUTCFullYear()}-${crypto.randomUUID().slice(0, 8).toUpperCase()}`;
  await env.DB.prepare(
    `INSERT INTO reports (id, category, message, contact, app_version, build_number, android_version, android_api, device_model, diagnostics_json)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
  ).bind(id, category, message, contact, appVersion, buildNumber, androidVersion, androidApi, deviceModel, diagnosticsJson).run();

  // Optional private alert: only a short report preview is sent; contact and diagnostics are never forwarded.
  if (env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_CHAT_ID) {
    const alertText = [
      "Music Gallery · New report",
      "ID: " + id,
      "Category: " + category,
      "App: " + (appVersion ?? "Unknown"),
      message.slice(0, 350)
    ].join("\n");
    await fetch(`https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/sendMessage`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ chat_id: env.TELEGRAM_CHAT_ID, text: alertText })
    }).catch(() => undefined);
  }

  return json({ ok: true, reportId: id, message: "Your report was received. Thank you for helping improve Music Gallery." }, 201);
}

async function handleAdminLogin(request: Request, env: Env): Promise<Response> {
  if (!env.SESSION_SECRET || env.SESSION_SECRET.length < 32 || !env.ADMIN_PASSWORD) {
    return json({ error: "Admin authentication is not configured." }, 503);
  }
  const ip = request.headers.get("CF-Connecting-IP") ?? "unknown";
  const limit = await env.ADMIN_LIMITER.limit({ key: ip });
  if (!limit.success) return json({ error: "Too many login attempts. Try again later." }, 429);
  if (!sameOrigin(request)) return json({ error: "Invalid origin." }, 403);
  let body: { password?: unknown };
  try { body = await request.json() as { password?: unknown }; }
  catch { return json({ error: "Invalid request." }, 400); }
  const password = typeof body.password === "string" ? body.password : "";
  if (!env.ADMIN_PASSWORD || !constantTimeEqual(password, env.ADMIN_PASSWORD)) {
    return json({ error: "Incorrect password." }, 401);
  }
  const token = await makeSession(env.SESSION_SECRET);
  return json({ ok: true }, 200, { "set-cookie": adminCookie(token, SESSION_SECONDS) });
}

async function handleAdminApi(request: Request, env: Env, url: URL): Promise<Response> {
  if (url.pathname === "/api/admin/login" && request.method === "POST") return handleAdminLogin(request, env);
  if (url.pathname === "/api/admin/logout" && request.method === "POST") {
    return json({ ok: true }, 200, { "set-cookie": adminCookie("", 0) });
  }
  if (!(await adminRequired(request, env))) return json({ error: "Authentication required." }, 401);
  if (url.pathname === "/api/admin/me" && request.method === "GET") return json({ authenticated: true });
  if (url.pathname === "/api/admin/stats" && request.method === "GET") {
    const row = await env.DB.prepare(
      `SELECT COUNT(*) AS total,
       SUM(CASE WHEN status = 'NEW' THEN 1 ELSE 0 END) AS new,
       SUM(CASE WHEN status = 'INVESTIGATING' THEN 1 ELSE 0 END) AS investigating,
       SUM(CASE WHEN status = 'FIXED' THEN 1 ELSE 0 END) AS fixed
       FROM reports`
    ).first();
    return json(row ?? { total: 0, new: 0, investigating: 0, fixed: 0 });
  }
  if (url.pathname === "/api/admin/reports" && request.method === "GET") {
    const status = url.searchParams.get("status");
    const category = url.searchParams.get("category");
    const query = url.searchParams.get("q")?.slice(0, 100) ?? "";
    const conditions: string[] = [];
    const values: (string | number)[] = [];
    if (status && STATUSES.has(status as ReportStatus)) { conditions.push("status = ?"); values.push(status); }
    if (category && CATEGORIES.has(category)) { conditions.push("category = ?"); values.push(category); }
    if (query) { conditions.push("(id LIKE ? OR message LIKE ? OR app_version LIKE ?)"); values.push(`%${query}%`, `%${query}%`, `%${query}%`); }
    const where = conditions.length ? "WHERE " + conditions.join(" AND ") : "";
    const result = await env.DB.prepare(
      `SELECT id, category, message, contact, app_version AS appVersion, build_number AS buildNumber,
       android_version AS androidVersion, android_api AS androidApi, device_model AS deviceModel,
       diagnostics_json AS diagnosticsJson, status, created_at AS createdAt, updated_at AS updatedAt
       FROM reports ${where} ORDER BY created_at DESC LIMIT 100`
    ).bind(...values).all();
    return json({ reports: result.results ?? [] });
  }
  const match = url.pathname.match(/^\/api\/admin\/reports\/([A-Z0-9-]+)$/);
  if (match && request.method === "PATCH") {
    if (!sameOrigin(request)) return json({ error: "Invalid origin." }, 403);
    let body: { status?: unknown };
    try { body = await request.json() as { status?: unknown }; }
    catch { return json({ error: "Invalid request." }, 400); }
    const status = typeof body.status === "string" ? body.status as ReportStatus : "NEW";
    if (!STATUSES.has(status)) return json({ error: "Invalid status." }, 400);
    const result = await env.DB.prepare(
      "UPDATE reports SET status = ?, updated_at = strftime('%Y-%m-%dT%H:%M:%fZ', 'now') WHERE id = ?"
    ).bind(status, match[1]).run();
    if (!result.meta.changes) return json({ error: "Report not found." }, 404);
    return json({ ok: true });
  }
  return json({ error: "Not found." }, 404);
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname === "/api/reports" && request.method === "POST") return handleSubmit(request, env);
    if (url.pathname.startsWith("/api/admin/")) return handleAdminApi(request, env, url);
    if (url.pathname === "/admin") return Response.redirect(new URL("/", request.url), 302);
    if (url.pathname.startsWith("/api/")) return json({ error: "Not found." }, 404);
    return env.ASSETS.fetch(request);
  }
};
