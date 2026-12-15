// Yemen Demo Bank — a tiny "internet banking" site that plays a Yemen ID service provider.
// It holds the provider's API key server-side, encrypts every request that carries a national
// number (JWE: RSA-OAEP-256 + A256GCM), and lets a presenter run the full cycle in a browser:
// consent → identity → QR → first code → sign-in codes → payment and security confirmations.
//
// No dependencies: Node 20+ (fetch, crypto, http). Configuration (environment):
//   DEMO_PASSWORD        password for the demo page (required)
//   SESSION_SECRET       random string used to sign the session cookie (required)
//   PROD_CLIENT_ID / PROD_CLIENT_SECRET / PROD_BASE_URL (default https://api.motabiq.ai)
//   TEST_CLIENT_ID / TEST_CLIENT_SECRET / TEST_BASE_URL (default https://test.motabiq.ai)
//   PORT (default 4300)
import http from "node:http";
import crypto from "node:crypto";
import { readFile } from "node:fs/promises";
import { extname, join, normalize } from "node:path";
import { fileURLToPath } from "node:url";

const PORT = Number(process.env.PORT || 4300);
const PASSWORD = process.env.DEMO_PASSWORD || "";
const SESSION_SECRET = process.env.SESSION_SECRET || "";
if (!PASSWORD || !SESSION_SECRET) {
  console.error("DEMO_PASSWORD and SESSION_SECRET must be set");
  process.exit(1);
}
const PUBLIC_DIR = join(fileURLToPath(new URL(".", import.meta.url)), "public");

// Cloudflare tells browsers to keep .js/.css for hours, so each release gets new asset URLs:
// index.html asks for app.js?v=<content hash> (the HTML itself is never cached).
const assetVersion = async (name) =>
  crypto.createHash("sha256").update(await readFile(join(PUBLIC_DIR, name))).digest("hex").slice(0, 12);
const INDEX_HTML = (async () => (await readFile(join(PUBLIC_DIR, "index.html"), "utf8"))
  .replace('src="app.js"', `src="app.js?v=${await assetVersion("app.js")}"`)
  .replace('href="styles.css"', `href="styles.css?v=${await assetVersion("styles.css")}"`)
  .replace('href="favicon.svg"', `href="favicon.svg?v=${await assetVersion("favicon.svg")}"`))();
const SESSION_HOURS = 12;
// Cloudflare refuses some library User-Agents (error 1010); identify plainly.
const USER_AGENT = "curl/8.7.1 (MOTABIQ demo bank)";

const ENVS = {
  prod: { label: "Production", base: process.env.PROD_BASE_URL || "https://api.motabiq.ai",
          id: process.env.PROD_CLIENT_ID, secret: process.env.PROD_CLIENT_SECRET },
  test: { label: "Test", base: process.env.TEST_BASE_URL || "https://test.motabiq.ai",
          id: process.env.TEST_CLIENT_ID, secret: process.env.TEST_CLIENT_SECRET },
};
const configured = (k) => Boolean(ENVS[k]?.id && ENVS[k]?.secret);

// ---------------------------------------------------------------- session (signed cookie)

const sign = (v) => crypto.createHmac("sha256", SESSION_SECRET).update(v).digest("base64url");
function newSession() {
  const exp = String(Date.now() + SESSION_HOURS * 3600_000);
  return `${exp}.${sign(exp)}`;
}
function validSession(req) {
  const m = /(?:^|;\s*)demo_session=([^;]+)/.exec(req.headers.cookie || "");
  if (!m) return false;
  const [exp, mac] = m[1].split(".");
  if (!exp || !mac || Number(exp) < Date.now()) return false;
  const want = Buffer.from(sign(exp)), got = Buffer.from(mac);
  return want.length === got.length && crypto.timingSafeEqual(want, got);
}
function cookie(req, value, maxAge) {
  const secure = (req.headers["x-forwarded-proto"] || "").includes("https") ? "; Secure" : "";
  return `demo_session=${value}; Path=/; HttpOnly; SameSite=Lax; Max-Age=${maxAge}${secure}`;
}
const loginFailures = new Map(); // ip → {count, until}

// ---------------------------------------------------------------- JWE to the provider certificate

const b64url = (b) => Buffer.from(b).toString("base64url");
const certs = new Map(); // env → {kid, key}

async function certificate(envKey, refresh = false) {
  if (!refresh && certs.has(envKey)) return certs.get(envKey);
  const r = await upstream(envKey, "GET", "/api/v1/crypto/certificate");
  if (r.status !== 200) throw new Error(`certificate: HTTP ${r.status}`);
  const c = { kid: r.data.kid, key: new crypto.X509Certificate(r.data.certificatePem).publicKey };
  certs.set(envKey, c);
  return c;
}

function jwe({ kid, key }, payload) {
  const header = b64url(JSON.stringify({ alg: "RSA-OAEP-256", enc: "A256GCM", kid }));
  const cek = crypto.randomBytes(32);
  const encryptedKey = crypto.publicEncrypt(
    { key, padding: crypto.constants.RSA_PKCS1_OAEP_PADDING, oaepHash: "sha256" }, cek);
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv("aes-256-gcm", cek, iv);
  cipher.setAAD(Buffer.from(header, "ascii"));
  const ct = Buffer.concat([cipher.update(JSON.stringify(payload), "utf8"), cipher.final()]);
  return [header, b64url(encryptedKey), b64url(iv), b64url(ct), b64url(cipher.getAuthTag())].join(".");
}

// ---------------------------------------------------------------- calls to MOTABIQ

async function upstream(envKey, method, path, body) {
  const env = ENVS[envKey];
  const requestId = crypto.randomUUID();
  const started = Date.now();
  const res = await fetch(env.base + path, {
    method,
    headers: {
      Authorization: "Basic " + Buffer.from(`${env.id}:${env.secret}`).toString("base64"),
      "X-Request-Id": requestId,
      "Content-Type": "application/json",
      Accept: "application/json",
      "User-Agent": USER_AGENT,
    },
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: AbortSignal.timeout(100_000),
  });
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { data = { raw: text.slice(0, 500) }; }
  return { status: res.status, data, ms: Date.now() - started, requestId };
}

/** A provider call; `plaintext` (if any) is sent encrypted. Retries once on a stale certificate. */
async function provider(envKey, method, path, plaintext) {
  const send = async (refresh) => upstream(envKey, method, path,
    plaintext === undefined ? undefined : { encryptedPayload: jwe(await certificate(envKey, refresh), plaintext) });
  let r = await send(false);
  if (plaintext !== undefined && r.status === 400 && r.data?.errorCode === 1001) r = await send(true);
  console.log(`${new Date().toISOString()} ${envKey} ${method} ${path} → ${r.status} ${r.ms}ms`);
  return { method, path, ...r };
}

// ---------------------------------------------------------------- input checks

const NUMBER = /^\d{4}-?\d{4}-?\d{4}$/;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const PURPOSES = new Set(["ACCOUNT_OPENING", "SERVICE_REGISTRATION", "KYC_UPDATE"]);
const ACTIONS = new Set(["LOGIN", "PAYMENT", "PAYMENT_NEW_RECIPIENT", "CREDENTIAL_CHANGE", "LIMIT_CHANGE", "PROFILE_CHANGE", "OTHER"]);
const DISPLAY = ["amount", "currency", "recipientName", "recipientAccount", "note"];
class Bad extends Error {}
const need = (ok, msg) => { if (!ok) throw new Bad(msg); };
const number = (v) => { need(typeof v === "string" && NUMBER.test(v.trim()), "nationalNumber must be 12 digits"); return v.trim(); };
const uuid = (v) => { need(UUID.test(v || ""), "bad id"); return v; };
const text = (v, max = 64) => (typeof v === "string" ? v.trim().slice(0, max) : undefined);

// ---------------------------------------------------------------- routes

const routes = [
  ["POST", /^\/api\/(prod|test)\/consents$/, (env, _m, b) => provider(env, "POST", "/api/v1/cid/consents", {
    nationalNumber: number(b.nationalNumber),
    purpose: (need(PURPOSES.has(b.purpose), "bad purpose"), b.purpose),
    reference: text(b.reference) || undefined,
  })],
  ["GET", /^\/api\/(prod|test)\/consents\/([^/]+)$/, (env, m) => provider(env, "GET", `/api/v1/cid/consents/${uuid(m[2])}`)],
  ["POST", /^\/api\/(prod|test)\/consents\/([^/]+)\/cancel$/, (env, m) => provider(env, "POST", `/api/v1/cid/consents/${uuid(m[2])}/cancel`)],
  ["POST", /^\/api\/(prod|test)\/otp\/verify$/, (env, _m, b) => {
    const code = String(b.code || "").replace(/\s/g, "");
    need(/^\d{6}$/.test(code), "code must be 6 digits");
    return provider(env, "POST", "/api/v1/cid/otp/verify", {
      nationalNumber: number(b.nationalNumber), code,
      ...(b.challengeId ? { challengeId: uuid(b.challengeId) } : {}),
    });
  }],
  ["POST", /^\/api\/(prod|test)\/challenges$/, (env, _m, b) => {
    need(ACTIONS.has(b.actionType), "bad actionType");
    const display = {};
    for (const k of DISPLAY) { const v = text(b.display?.[k], 128); if (v) display[k] = v; }
    return provider(env, "POST", "/api/v1/cid/challenges", {
      nationalNumber: number(b.nationalNumber), actionType: b.actionType,
      reference: text(b.reference) || undefined,
      ...(Object.keys(display).length ? { display } : {}),
    });
  }],
  ["GET", /^\/api\/(prod|test)\/challenges\/([^/]+)$/, (env, m) => provider(env, "GET", `/api/v1/cid/challenges/${uuid(m[2])}`)],
  ["POST", /^\/api\/(prod|test)\/otp-bindings\/([^/]+)\/revoke$/, (env, m) => provider(env, "POST", `/api/v1/cid/otp-bindings/${uuid(m[2])}/revoke`)],
];

// ---------------------------------------------------------------- http

const TYPES = { ".html": "text/html; charset=utf-8", ".js": "text/javascript; charset=utf-8", ".css": "text/css; charset=utf-8",
                ".svg": "image/svg+xml", ".png": "image/png", ".ico": "image/x-icon" };
const SECURITY_HEADERS = {
  "X-Content-Type-Options": "nosniff",
  "Referrer-Policy": "no-referrer",
  "X-Frame-Options": "DENY",
  "Content-Security-Policy": "default-src 'self'; script-src 'self' https://cdnjs.cloudflare.com; style-src 'self' https://fonts.googleapis.com 'unsafe-inline'; font-src https://fonts.gstatic.com; img-src 'self' data:; connect-src 'self'",
};

function send(res, status, body, headers = {}) {
  const json = typeof body !== "string";
  res.writeHead(status, { ...SECURITY_HEADERS, "Content-Type": json ? "application/json" : "text/plain", "Cache-Control": "no-store", ...headers });
  res.end(json ? JSON.stringify(body) : body);
}

async function readJson(req) {
  let size = 0; const chunks = [];
  for await (const c of req) { size += c.length; if (size > 32_768) throw new Bad("body too large"); chunks.push(c); }
  if (!chunks.length) return {};
  try { return JSON.parse(Buffer.concat(chunks).toString("utf8")); } catch { throw new Bad("invalid JSON"); }
}

async function serveStatic(req, res, path) {
  if (path === "/" || path === "/index.html") {
    res.writeHead(200, { ...SECURITY_HEADERS, "Content-Type": TYPES[".html"], "Cache-Control": "no-cache, no-store" });
    return res.end(await INDEX_HTML);
  }
  const rel = normalize(path).replace(/^(\.\.[/\\])+/, "");
  const file = join(PUBLIC_DIR, rel);
  if (!file.startsWith(PUBLIC_DIR)) return send(res, 404, "not found");
  try {
    const data = await readFile(file);
    res.writeHead(200, { ...SECURITY_HEADERS, "Content-Type": TYPES[extname(file)] || "application/octet-stream", "Cache-Control": "no-cache" });
    res.end(data);
  } catch { send(res, 404, "not found"); }
}

http.createServer(async (req, res) => {
  const url = new URL(req.url, "http://demo");
  const path = url.pathname;
  try {
    if (path === "/healthz") return send(res, 200, { ok: true });
    if (path === "/api/session") {
      return send(res, 200, { authenticated: validSession(req),
        envs: Object.entries(ENVS).map(([key, e]) => ({ key, label: e.label, configured: configured(key) })) });
    }
    if (path === "/api/login" && req.method === "POST") {
      const ip = (req.headers["x-forwarded-for"] || req.socket.remoteAddress || "").split(",")[0].trim();
      const f = loginFailures.get(ip);
      if (f && f.until > Date.now()) return send(res, 429, { message: "Too many attempts — wait a minute." });
      const { password } = await readJson(req);
      const ok = typeof password === "string" && password.length === PASSWORD.length
        && crypto.timingSafeEqual(Buffer.from(password), Buffer.from(PASSWORD));
      if (!ok) {
        const count = (f?.count || 0) + 1;
        loginFailures.set(ip, { count, until: count >= 5 ? Date.now() + 60_000 : 0 });
        return send(res, 401, { message: "Wrong password" });
      }
      loginFailures.delete(ip);
      return send(res, 200, { ok: true }, { "Set-Cookie": cookie(req, newSession(), SESSION_HOURS * 3600) });
    }
    if (path === "/api/logout") return send(res, 200, { ok: true }, { "Set-Cookie": cookie(req, "", 0) });
    if (path.startsWith("/api/")) {
      if (!validSession(req)) return send(res, 401, { message: "Sign in first" });
      for (const [method, re, handler] of routes) {
        const m = re.exec(path);
        if (m && req.method === method) {
          const env = m[1];
          if (!configured(env)) return send(res, 400, { message: `${ENVS[env].label} is not configured` });
          const body = method === "POST" ? await readJson(req) : {};
          return send(res, 200, await handler(env, m, body));
        }
      }
      return send(res, 404, { message: "unknown route" });
    }
    if (req.method !== "GET") return send(res, 405, "method not allowed");
    return serveStatic(req, res, path);
  } catch (e) {
    if (e instanceof Bad) return send(res, 400, { message: e.message });
    console.error(`${new Date().toISOString()} ${req.method} ${path}: ${e.message}`);
    return send(res, 502, { message: "The MOTABIQ service could not be reached. Try again." });
  }
}).listen(PORT, () => console.log(`Yemen Demo Bank on :${PORT} (prod ${configured("prod") ? "on" : "off"}, test ${configured("test") ? "on" : "off"})`));
