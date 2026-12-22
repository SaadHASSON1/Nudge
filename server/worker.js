/**
 * Nudge — سيرفر MCP صغير على Cloudflare Workers.
 *
 * كل تلفون فيه Nudge بيسجّل نفسه هون وبياخد رابط شخصي: /mcp/<سر الجهاز>.
 * Claude (عند صاحب التلفون) بينادي send_reminder على هالرابط، والسيرفر ببعت
 * إشعار Firebase لهالتلفون بس، والتطبيق بيرن بالوقت المطلوب.
 *
 * الأسرار (wrangler secret put):
 *   FCM_SERVICE_ACCOUNT  مفتاح حساب الخدمة من Firebase (JSON كامل)
 *
 * التخزين (KV اسمه REMINDERS):
 *   d:<secret>             الجهاز: { token, tz }
 *   r:<secret>:<id>        تذكير لسا ما رن (بينمحى لحالو بعد وقته بساعة)
 *   rl:<ip>:<ساعة>         عدّاد التسجيل لكل IP
 *   app:latest             آخر نسخة من التطبيق: { versionCode, versionName, apk }
 *   app:apk                ملف التثبيت نفسه (بينرفع بـ scripts/publish-update.sh)
 *
 * ما منخزّن أسماء ولا أرقام ولا حسابات. بس رمز Firebase تبع الجهاز ومنطقتو الزمنية،
 * ونص التذكير لحتى يرن.
 */

import { PRIVACY_HTML } from "./privacy.js";

const SERVER_INFO = { name: "nudge", version: "2.0.0" };
const SUPPORTED_PROTOCOLS = ["2025-06-18", "2025-03-26", "2024-11-05"];
const MAX_REGISTRATIONS_PER_HOUR = 10;

function tools(device) {
  const tz = device.tz ? ` The phone's time zone is ${device.tz}.` : "";
  return [
    {
      name: "send_reminder",
      description:
        "Rings the user's Android phone with a full-screen incoming call at the given time and reads the text aloud when they answer. " +
        "Use it for reminders they ask for. Leave 'time' out to ring right away.",
      inputSchema: {
        type: "object",
        properties: {
          text: {
            type: "string",
            description:
              "Exactly what the phone says when they answer, nothing is added before it. Write it like a friend calling them, " +
              "in the language and dialect they use with you, starting with a short greeting (use their name if you know it), " +
              "e.g. 'كيفك؟ لا تنسى تدرس قبل الامتحان.' Max 300 characters.",
          },
          time: {
            type: "string",
            description: `When to ring, ISO 8601 with a UTC offset, e.g. 2026-12-15T18:00:00+03:00.${tz} Omit to ring now.`,
          },
        },
        required: ["text"],
      },
    },
    {
      name: "list_reminders",
      description:
        "Lists the reminders Claude has sent to the user's phone that haven't rung yet, with their ids. " +
        "Use it before cancel_reminder when you don't already have the id.",
      inputSchema: { type: "object", properties: {} },
    },
    {
      name: "cancel_reminder",
      description:
        "Cancels a reminder that Claude sent with send_reminder and that hasn't rung yet, so the phone won't ring for it. " +
        "Takes the id from send_reminder or list_reminders.",
      inputSchema: {
        type: "object",
        properties: {
          id: { type: "string", description: "The reminder id, e.g. claude_1765800000000_ab12cd." },
        },
        required: ["id"],
      },
    },
  ];
}

const SECRET_RE = /^[a-f0-9]{64}$/;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;

    if ((request.method === "GET" || request.method === "HEAD") && path === "/privacy") {
      return new Response(PRIVACY_HTML, { headers: { "Content-Type": "text/html; charset=utf-8" } });
    }

    if (!env.REMINDERS) return new Response("Server setup: REMINDERS KV isn't bound", { status: 500 });

    // ── التحديثات: عام، ما فيه أي شي سري ──
    if (request.method === "GET" && path === "/app/latest") {
      const latest = await env.REMINDERS.get("app:latest");
      return new Response(latest || "{}", {
        headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
      });
    }
    if (request.method === "GET" && path === "/app/nudge.apk") {
      const apk = await env.REMINDERS.get("app:apk", "arrayBuffer");
      if (!apk) return new Response("Not found", { status: 404 });
      return new Response(apk, {
        headers: {
          "Content-Type": "application/vnd.android.package-archive",
          "Content-Disposition": 'attachment; filename="Nudge.apk"',
          "Cache-Control": "no-store",
        },
      });
    }

    // ── التطبيق: تسجيل، تحديث الرمز، حذف ──
    if (request.method === "POST" && path === "/device/register") return register(request, env);
    if (request.method === "POST" && path === "/device/update") return updateDevice(request, env);
    if (request.method === "POST" && path === "/device/delete") return deleteDevice(request, env);

    // ── Claude: /mcp/<secret> ──
    const m = path.match(/^\/mcp\/([a-f0-9]{64})$/);
    if (!m) return new Response("Not found", { status: 404 });
    const secret = m[1];
    const device = await env.REMINDERS.get(`d:${secret}`, "json");
    if (!device) return new Response("Not found", { status: 404 }); // رابط غلط أو انحذف

    if (request.method !== "POST") {
      return new Response("Method not allowed", { status: 405, headers: { Allow: "POST" } });
    }

    let body;
    try {
      body = await request.json();
    } catch {
      return json(rpcError(null, -32700, "Parse error"), 400);
    }
    const ctx = { env, secret, device };
    if (Array.isArray(body)) {
      const out = [];
      for (const msg of body) {
        const r = await handle(msg, ctx);
        if (r) out.push(r);
      }
      return out.length ? json(out) : new Response(null, { status: 202 });
    }
    const r = await handle(body, ctx);
    return r ? json(r) : new Response(null, { status: 202 });
  },
};

// ───────── الأجهزة ─────────

function randomHex(bytes) {
  const a = new Uint8Array(bytes);
  crypto.getRandomValues(a);
  return [...a].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function validToken(t) {
  return typeof t === "string" && t.length >= 20 && t.length <= 4096 && /^[A-Za-z0-9_:\-.]+$/.test(t);
}

function validTz(tz) {
  return typeof tz === "string" && tz.length <= 64 && /^[A-Za-z0-9_+\-/]+$/.test(tz) ? tz : "";
}

async function readBody(request) {
  try {
    const b = await request.json();
    return b && typeof b === "object" ? b : null;
  } catch {
    return null;
  }
}

async function register(request, env) {
  const body = await readBody(request);
  if (!body || !validToken(body.token)) return json({ error: "bad token" }, 400);

  // حد بسيط ضد الإزعاج: كم تسجيل بالساعة من نفس العنوان
  const ip = request.headers.get("CF-Connecting-IP") || "unknown";
  const hour = Math.floor(Date.now() / 3600_000);
  const rlKey = `rl:${ip}:${hour}`;
  const count = parseInt((await env.REMINDERS.get(rlKey)) || "0", 10);
  if (count >= MAX_REGISTRATIONS_PER_HOUR) return json({ error: "too many requests" }, 429);
  await env.REMINDERS.put(rlKey, String(count + 1), { expirationTtl: 3600 });

  const secret = randomHex(32);
  await env.REMINDERS.put(`d:${secret}`, JSON.stringify({ token: body.token, tz: validTz(body.tz) }));
  const base = new URL(request.url).origin;
  return json({ secret, url: `${base}/mcp/${secret}` });
}

async function updateDevice(request, env) {
  const body = await readBody(request);
  if (!body || !SECRET_RE.test(body.secret || "")) return json({ error: "bad secret" }, 400);
  const device = await env.REMINDERS.get(`d:${body.secret}`, "json");
  if (!device) return json({ error: "unknown device" }, 404);
  if (body.token !== undefined) {
    if (!validToken(body.token)) return json({ error: "bad token" }, 400);
    device.token = body.token;
  }
  if (body.tz !== undefined) device.tz = validTz(body.tz);
  await env.REMINDERS.put(`d:${body.secret}`, JSON.stringify(device));
  return json({ ok: true });
}

/** "رابط جديد" أو مسح التطبيق: الرابط القديم بيوقف، وتذكيراتو بتنمحى. */
async function deleteDevice(request, env) {
  const body = await readBody(request);
  if (!body || !SECRET_RE.test(body.secret || "")) return json({ error: "bad secret" }, 400);
  await removeDevice(env, body.secret);
  return json({ ok: true });
}

async function removeDevice(env, secret) {
  await env.REMINDERS.delete(`d:${secret}`);
  let cursor;
  do {
    const page = await env.REMINDERS.list({ prefix: `r:${secret}:`, cursor });
    for (const k of page.keys) await env.REMINDERS.delete(k.name);
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
}

// ───────── MCP ─────────

async function handle(msg, ctx) {
  if (!msg || typeof msg !== "object" || msg.jsonrpc !== "2.0") {
    return rpcError(msg && msg.id !== undefined ? msg.id : null, -32600, "Invalid request");
  }
  if (msg.id === undefined) return null; // notifications/initialized وغيرها: ما بدها رد

  const { id, method, params = {} } = msg;
  switch (method) {
    case "initialize": {
      const asked = params.protocolVersion;
      const protocolVersion = SUPPORTED_PROTOCOLS.includes(asked) ? asked : SUPPORTED_PROTOCOLS[0];
      return rpcResult(id, {
        protocolVersion,
        capabilities: { tools: { listChanged: false } },
        serverInfo: SERVER_INFO,
        instructions:
          "Use send_reminder to ring the user's phone with a spoken reminder. " +
          "Use list_reminders and cancel_reminder to see or cancel ones that haven't rung yet.",
      });
    }
    case "ping":
      return rpcResult(id, {});
    case "tools/list":
      return rpcResult(id, { tools: tools(ctx.device) });
    case "tools/call":
      return rpcResult(id, await callTool(params, ctx));
    default:
      return rpcError(id, -32601, `Method not found: ${method}`);
  }
}

async function callTool(params, ctx) {
  const args = params.arguments || {};
  switch (params.name) {
    case "send_reminder":
      return sendReminder(args, ctx);
    case "list_reminders":
      return listReminders(ctx);
    case "cancel_reminder":
      return cancelReminder(args, ctx);
    default:
      return toolError(`Unknown tool: ${params.name}`);
  }
}

async function sendReminder(args, ctx) {
  const text = typeof args.text === "string" ? args.text.trim() : "";
  if (!text) return toolError("'text' is required.");
  if (text.length > 300) return toolError("'text' is longer than 300 characters.");

  const now = Date.now();
  let when = now;
  if (args.time !== undefined && args.time !== null && String(args.time).trim() !== "") {
    const t = String(args.time).trim();
    if (!/(Z|[+-]\d{2}:?\d{2})$/i.test(t)) {
      return toolError("'time' needs a UTC offset, e.g. 2026-12-15T18:00:00+03:00.");
    }
    when = Date.parse(t);
    if (Number.isNaN(when)) return toolError(`Can't read 'time': ${t}`);
    if (when < now - 60_000) return toolError("'time' is in the past.");
    if (when > now + 28 * 24 * 3600_000) return toolError("'time' is more than 28 days away.");
  }

  const reminderId = `claude_${now}_${randomHex(3)}`;
  const failed = await pushToPhone(ctx, { id: reminderId, text, time: String(when) }, when);
  if (failed) return failed;

  // سجل صغير لحتى نقدر نعرض ونلغي. بينمحى لحالو بعد الرنة بساعة.
  await ctx.env.REMINDERS.put(`r:${ctx.secret}:${reminderId}`, "", {
    expiration: Math.ceil(when / 1000) + 3600,
    metadata: { t: when, x: text.slice(0, 200) },
  });

  const whenText = when <= now + 5_000 ? "now" : new Date(when).toISOString();
  return {
    content: [{ type: "text", text: `Sent (id: ${reminderId}). The phone will ring at ${whenText} (UTC) with: ${text}` }],
  };
}

async function listReminders(ctx) {
  const env = ctx.env;
  const prefix = `r:${ctx.secret}:`;
  const now = Date.now();
  const items = [];
  let cursor;
  do {
    const page = await env.REMINDERS.list({ prefix, cursor });
    for (const k of page.keys) {
      const m = k.metadata || {};
      if (typeof m.t !== "number" || m.t <= now) continue;
      // قائمة KV بتتأخر لحد دقيقة، فمنتأكد إنو لسا موجود (ما انلغى)
      const fresh = await env.REMINDERS.getWithMetadata(k.name);
      if (fresh && fresh.metadata) items.push({ id: k.name.slice(prefix.length), t: m.t, x: m.x || "" });
    }
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
  if (!items.length) return { content: [{ type: "text", text: "No pending reminders from Claude." }] };
  items.sort((a, b) => a.t - b.t);
  const lines = items.map((r) => `- ${r.id} | ${new Date(r.t).toISOString()} (UTC) | ${r.x}`);
  return { content: [{ type: "text", text: `Pending reminders:\n${lines.join("\n")}` }] };
}

async function cancelReminder(args, ctx) {
  const id = typeof args.id === "string" ? args.id.trim() : "";
  if (!/^claude_\d+_[a-z0-9]+$/.test(id)) return toolError("'id' should look like claude_1765800000000_ab12cd.");

  const key = `r:${ctx.secret}:${id}`;
  const entry = await ctx.env.REMINDERS.getWithMetadata(key);
  const meta = entry && entry.metadata;
  if (!meta) return toolError(`No pending reminder with id ${id} (maybe it already rang or was cancelled).`);
  if (meta.t <= Date.now()) return toolError(`Reminder ${id} already rang.`);

  const failed = await pushToPhone(ctx, { action: "cancel", id }, meta.t);
  if (failed) return failed;
  await ctx.env.REMINDERS.delete(key);
  return { content: [{ type: "text", text: `Cancelled ${id}: ${meta.x}` }] };
}

/** بيبعت رسالة Firebase لتلفون هالرابط بس. بيرجّع null إذا نجح، أو خطأ جاهز للأداة. */
async function pushToPhone(ctx, data, when) {
  const env = ctx.env;
  let sa;
  try {
    sa = JSON.parse(env.FCM_SERVICE_ACCOUNT || "");
  } catch {
    return toolError("Server setup: FCM_SERVICE_ACCOUNT is missing or isn't valid JSON.");
  }
  if (!sa.client_email || !sa.private_key || !sa.project_id) {
    return toolError("Server setup: FCM_SERVICE_ACCOUNT lacks client_email, private_key or project_id.");
  }
  const now = Date.now();
  const ttlSeconds = Math.min(28 * 24 * 3600, Math.max(600, Math.ceil((when - now) / 1000) + 3600));
  try {
    const token = await accessToken(sa);
    const res = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        message: { token: ctx.device.token, data, android: { priority: "HIGH", ttl: `${ttlSeconds}s` } },
      }),
    });
    if (!res.ok) {
      const detail = (await res.text()).slice(0, 500);
      // التطبيق انمسح من التلفون: منحذف الجهاز لحتى ما يضل شي محفوظ عالفاضي
      if (res.status === 404 || detail.includes("UNREGISTERED")) {
        await removeDevice(env, ctx.secret);
        return toolError("The Nudge app is no longer installed on this phone, so this link was removed.");
      }
      return toolError(`Firebase refused the message (HTTP ${res.status}): ${detail}`);
    }
  } catch (e) {
    return toolError(`Couldn't reach Firebase: ${e && e.message ? e.message : e}`);
  }
  return null;
}

// ───────── مفتاح الدخول لـ Firebase (OAuth من حساب الخدمة) ─────────

let cachedToken = null; // { value, exp, email }

async function accessToken(sa) {
  const nowSec = Math.floor(Date.now() / 1000);
  if (cachedToken && cachedToken.email === sa.client_email && cachedToken.exp - 120 > nowSec) {
    return cachedToken.value;
  }
  const header = { alg: "RS256", typ: "JWT" };
  const claims = {
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: nowSec,
    exp: nowSec + 3600,
  };
  const unsigned = `${b64urlJson(header)}.${b64urlJson(claims)}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToDer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned));
  const jwt = `${unsigned}.${b64url(new Uint8Array(sig))}`;

  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: jwt }),
  });
  if (!res.ok) {
    throw new Error(`Google sign-in for the service account failed (HTTP ${res.status}): ${(await res.text()).slice(0, 300)}`);
  }
  const data = await res.json();
  cachedToken = { value: data.access_token, exp: nowSec + (data.expires_in || 3600), email: sa.client_email };
  return cachedToken.value;
}

function pemToDer(pem) {
  const b64 = pem.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out.buffer;
}

function b64urlJson(obj) {
  return b64url(new TextEncoder().encode(JSON.stringify(obj)));
}

function b64url(bytes) {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

// ───────── مساعدات JSON-RPC ─────────

function rpcResult(id, result) {
  return { jsonrpc: "2.0", id, result };
}
function rpcError(id, code, message) {
  return { jsonrpc: "2.0", id, error: { code, message } };
}
function toolError(message) {
  return { content: [{ type: "text", text: message }], isError: true };
}
function json(obj, status = 200) {
  return new Response(JSON.stringify(obj), { status, headers: { "Content-Type": "application/json" } });
}
