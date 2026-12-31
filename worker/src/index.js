/**
 * NextOS Server-Side Security Proxy (Cloudflare Worker)
 *
 * Isolates Developer Mode authentication, Turnstile bot verification, rate limiting,
 * Closed Beta form ingestion, and GitHub workflow_dispatch writes away from the
 * public GitHub Pages frontend. Zero secrets are ever returned to the browser.
 */

const TEXT_ENCODER = new TextEncoder();
const FORBIDDEN_KEYS = new Set(["__proto__", "constructor", "prototype"]);
const DEVICE_REGEX = /^[a-z0-9_-]{2,32}$/;
const REGION_REGEX = /^[a-z0-9_-]{2,16}$/;
const BUILD_REGEX = /^[A-Za-z0-9._-]{1,32}$/;
const EMAIL_REGEX = /^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,120}\.[A-Za-z]{2,24}$/;
const HANDLE_REGEX = /^[A-Za-z0-9_.-]{2,40}$/;
const HEX_64_REGEX = /^[0-9a-f]{64}$/;
const SHA1_40_REGEX = /^[0-9a-f]{40}$/;
const PBKDF2_ITERATIONS_CAP = 100_000;
const SESSION_TTL_SECONDS = 900; // 15 minutes
const COOKIE_NAME = "__Host-nextos_dev";

const memoryRateLimits = new Map();

function securityHeaders(corsOrigin) {
  const headers = new Headers({
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store, no-cache, must-revalidate",
    "X-Content-Type-Options": "nosniff",
    "Referrer-Policy": "no-referrer",
    "X-Frame-Options": "DENY",
  });
  if (corsOrigin) {
    headers.set("Access-Control-Allow-Origin", corsOrigin);
    headers.set("Access-Control-Allow-Credentials", "true");
    headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    headers.set("Access-Control-Allow-Headers", "Content-Type, Authorization");
    headers.set("Vary", "Origin");
  }
  return headers;
}

function jsonResponse(body, status, corsOrigin, extraHeaders = {}) {
  const headers = securityHeaders(corsOrigin);
  for (const [k, v] of Object.entries(extraHeaders)) {
    headers.set(k, v);
  }
  return new Response(JSON.stringify(body), { status, headers });
}

function resolveAllowedOrigin(request, env) {
  const origin = (request.headers.get("Origin") || "").trim();
  const rawAllowed = String(env.ALLOWED_ORIGIN || "").trim();
  if (!origin) return "";
  if (!rawAllowed) return "";
  const allowlist = rawAllowed
    .split(",")
    .map((item) => item.trim().replace(/\/+$/, ""))
    .filter(Boolean);
  const normalizedOrigin = origin.replace(/\/+$/, "");
  return allowlist.includes(normalizedOrigin) ? origin : null;
}

function timingSafeEqualBytes(a, b) {
  if (!(a instanceof Uint8Array) || !(b instanceof Uint8Array) || a.length !== b.length) {
    return false;
  }
  let diff = 0;
  for (let i = 0; i < a.length; i += 1) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

function bytesToHex(bytes) {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

function hexToBytes(hex) {
  const clean = String(hex || "").trim().toLowerCase();
  if (!clean || clean.length % 2 !== 0 || !/^[0-9a-f]+$/.test(clean)) return null;
  const out = new Uint8Array(clean.length / 2);
  for (let i = 0; i < out.length; i += 1) {
    out[i] = Number.parseInt(clean.slice(i * 2, i * 2 + 2), 16);
  }
  return out;
}

function base64UrlEncode(bytes) {
  let bin = "";
  for (let i = 0; i < bytes.length; i += 1) {
    bin += String.fromCharCode(bytes[i]);
  }
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlDecode(str) {
  const padded = String(str || "")
    .replace(/-/g, "+")
    .replace(/_/g, "/")
    .padEnd(Math.ceil(String(str || "").length / 4) * 4, "=");
  const bin = atob(padded);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i += 1) {
    out[i] = bin.charCodeAt(i);
  }
  return out;
}

export async function hashPasscodePbkdf2(passcode, saltHex = null, iterations = PBKDF2_ITERATIONS_CAP) {
  const cleanSaltHex =
    saltHex && /^[0-9a-f]{16,64}$/i.test(saltHex)
      ? saltHex.toLowerCase()
      : bytesToHex(crypto.getRandomValues(new Uint8Array(16)));
  const saltBytes = hexToBytes(cleanSaltHex);
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    TEXT_ENCODER.encode(String(passcode || "")),
    { name: "PBKDF2" },
    false,
    ["deriveBits"]
  );
  const safeIters = Math.min(Math.max(Number(iterations) || PBKDF2_ITERATIONS_CAP, 10_000), PBKDF2_ITERATIONS_CAP);
  const bits = await crypto.subtle.deriveBits(
    {
      name: "PBKDF2",
      salt: saltBytes,
      iterations: safeIters,
      hash: "SHA-256",
    },
    keyMaterial,
    256
  );
  return `pbkdf2_sha256$${safeIters}$${cleanSaltHex}$${bytesToHex(new Uint8Array(bits))}`;
}

export async function verifyPasscodeHash(candidatePasscode, storedHash) {
  const candidate = String(candidatePasscode || "").trim();
  const expected = String(storedHash || "").trim();
  if (!candidate || !expected) return false;

  if (expected.startsWith("pbkdf2_sha256$")) {
    const parts = expected.split("$");
    if (parts.length !== 4) return false;
    const iters = Number.parseInt(parts[1], 10);
    const saltHex = parts[2].toLowerCase();
    const expectedHex = parts[3].toLowerCase();
    if (!Number.isFinite(iters) || iters < 10_000 || iters > 1_000_000 || !HEX_64_REGEX.test(expectedHex)) {
      return false;
    }
    const recomputed = await hashPasscodePbkdf2(candidate, saltHex, iters);
    const recomputedHex = recomputed.split("$")[3];
    return timingSafeEqualBytes(TEXT_ENCODER.encode(recomputedHex), TEXT_ENCODER.encode(expectedHex));
  }

  if (expected.startsWith("sha256$")) {
    const parts = expected.split("$");
    if (parts.length !== 3 || !HEX_64_REGEX.test(parts[2].toLowerCase())) return false;
    const digest = new Uint8Array(
      await crypto.subtle.digest("SHA-256", TEXT_ENCODER.encode(`${parts[1]}:${candidate}`))
    );
    return timingSafeEqualBytes(TEXT_ENCODER.encode(bytesToHex(digest)), TEXT_ENCODER.encode(parts[2].toLowerCase()));
  }

  return false;
}

function hasForbiddenKeys(val, depth = 0) {
  if (depth > 16 || val === null || typeof val !== "object") return false;
  if (Array.isArray(val)) return val.some((item) => hasForbiddenKeys(item, depth + 1));
  for (const key of Object.keys(val)) {
    if (FORBIDDEN_KEYS.has(key.toLowerCase())) return true;
    if (hasForbiddenKeys(val[key], depth + 1)) return true;
  }
  return false;
}

async function readJsonBody(request, maxBytes = 8192) {
  const raw = await request.text();
  if (!raw || TEXT_ENCODER.encode(raw).length > maxBytes) {
    return { error: "Request body is missing or exceeds size limit." };
  }
  try {
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed) || hasForbiddenKeys(parsed)) {
      return { error: "Rejected malformed JSON payload." };
    }
    return { data: parsed };
  } catch {
    return { error: "Invalid JSON payload." };
  }
}

function sanitizeText(value, maxLen) {
  return String(value ?? "")
    .replace(/[\u0000-\u001F\u007F]/g, " ")
    .trim()
    .slice(0, maxLen);
}

async function clientBucketKey(request, routeTag) {
  const ip = request.headers.get("CF-Connecting-IP") || request.headers.get("X-Forwarded-For") || "unknown";
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-256", TEXT_ENCODER.encode(`${routeTag}:${ip}`)));
  return `rl:${routeTag}:${bytesToHex(digest).slice(0, 24)}`;
}

async function checkRateLimit(request, env, routeTag, limit, windowSec) {
  const key = await clientBucketKey(request, routeTag);
  const nowSec = Math.floor(Date.now() / 1000);

  if (env.RL_KV && typeof env.RL_KV.get === "function") {
    const raw = await env.RL_KV.get(key);
    let record = raw ? JSON.parse(raw) : { count: 0, resetAt: nowSec + windowSec };
    if (record.resetAt <= nowSec) {
      record = { count: 0, resetAt: nowSec + windowSec };
    }
    if (record.count >= limit) {
      return { allowed: false, retryAfter: Math.max(1, record.resetAt - nowSec) };
    }
    record.count += 1;
    await env.RL_KV.put(key, JSON.stringify(record), { expirationTtl: windowSec + 30 });
    return { allowed: true, retryAfter: 0 };
  }

  let mem = memoryRateLimits.get(key);
  if (!mem || mem.resetAt <= nowSec) {
    mem = { count: 0, resetAt: nowSec + windowSec };
  }
  if (mem.count >= limit) {
    return { allowed: false, retryAfter: Math.max(1, mem.resetAt - nowSec) };
  }
  mem.count += 1;
  memoryRateLimits.set(key, mem);
  if (memoryRateLimits.size > 500) {
    for (const [k, v] of memoryRateLimits.entries()) {
      if (v.resetAt <= nowSec) memoryRateLimits.delete(k);
    }
  }
  return { allowed: true, retryAfter: 0 };
}

async function verifyTurnstile(token, request, env, fetchImpl = fetch) {
  const secret = String(env.TURNSTILE_SECRET_KEY || "").trim();
  if (!secret) {
    return { ok: false, reason: "Bot verification service is not configured." };
  }
  const cleanToken = sanitizeText(token, 2048);
  if (cleanToken.length < 16) {
    return { ok: false, reason: "Bot verification challenge is required." };
  }
  const formData = new URLSearchParams();
  formData.set("secret", secret);
  formData.set("response", cleanToken);
  const ip = request.headers.get("CF-Connecting-IP");
  if (ip) formData.set("remoteip", ip);

  try {
    const resp = await fetchImpl("https://challenges.cloudflare.com/turnstile/v0/siteverify", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: formData.toString(),
    });
    if (!resp.ok) {
      return { ok: false, reason: "Bot verification failed." };
    }
    const result = await resp.json();
    return result && result.success === true
      ? { ok: true }
      : { ok: false, reason: "Bot verification rejected." };
  } catch {
    return { ok: false, reason: "Bot verification unavailable." };
  }
}

async function importSessionKey(secret) {
  return crypto.subtle.importKey(
    "raw",
    TEXT_ENCODER.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign", "verify"]
  );
}

export async function issueSessionToken(env) {
  const secret = String(env.SESSION_SECRET || "").trim();
  if (secret.length < 32) {
    return null;
  }
  const nowSec = Math.floor(Date.now() / 1000);
  const payload = {
    sub: "developer",
    iat: nowSec,
    exp: nowSec + SESSION_TTL_SECONDS,
    jti: bytesToHex(crypto.getRandomValues(new Uint8Array(12))),
  };
  const payloadB64 = base64UrlEncode(TEXT_ENCODER.encode(JSON.stringify(payload)));
  const key = await importSessionKey(secret);
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", key, TEXT_ENCODER.encode(payloadB64)));
  return {
    token: `nextos_v1.${payloadB64}.${base64UrlEncode(sig)}`,
    expiresAt: new Date(payload.exp * 1000).toISOString(),
    expiresInSeconds: SESSION_TTL_SECONDS,
  };
}

function extractSessionToken(request) {
  const auth = request.headers.get("Authorization") || "";
  if (auth.startsWith("Bearer ")) {
    return auth.slice("Bearer ".length).trim();
  }
  const cookies = request.headers.get("Cookie") || "";
  for (const part of cookies.split(";")) {
    const [k, ...rest] = part.trim().split("=");
    if (k === COOKIE_NAME) {
      return decodeURIComponent(rest.join("="));
    }
  }
  return "";
}

export async function verifySessionToken(token, env) {
  const secret = String(env.SESSION_SECRET || "").trim();
  if (secret.length < 32 || !token || typeof token !== "string") return null;
  const parts = token.split(".");
  if (parts.length !== 3 || parts[0] !== "nextos_v1") return null;

  try {
    const [, payloadB64, sigB64] = parts;
    const key = await importSessionKey(secret);
    const sigBytes = base64UrlDecode(sigB64);
    const validSig = await crypto.subtle.verify("HMAC", key, sigBytes, TEXT_ENCODER.encode(payloadB64));
    if (!validSig) return null;

    const payload = JSON.parse(new TextDecoder().decode(base64UrlDecode(payloadB64)));
    const nowSec = Math.floor(Date.now() / 1000);
    if (
      !payload ||
      payload.sub !== "developer" ||
      typeof payload.exp !== "number" ||
      payload.exp <= nowSec ||
      typeof payload.jti !== "string" ||
      !payload.jti
    ) {
      return null;
    }
    return payload;
  } catch {
    return null;
  }
}

async function verifyRemoteManifestSha(env, device, region, expectedSha, fetchImpl = fetch) {
  if (!expectedSha) return { ok: true };
  const pat = String(env.GITHUB_PAT || "").trim();
  const owner = sanitizeText(env.GITHUB_OWNER, 64);
  const repo = sanitizeText(env.GITHUB_REPO, 64);
  const ref = sanitizeText(env.GITHUB_BRANCH || "main", 64);
  if (!pat || !owner || !repo) {
    return { ok: false, status: 503, message: "Upstream repository verification is not configured." };
  }
  const contentsUrl = `https://api.github.com/repos/${encodeURIComponent(owner)}/${encodeURIComponent(repo)}/contents/releases/${encodeURIComponent(device)}/${encodeURIComponent(region)}.json?ref=${encodeURIComponent(ref)}`;
  try {
    const resp = await fetchImpl(contentsUrl, {
      method: "GET",
      headers: {
        Accept: "application/vnd.github+json",
        Authorization: `Bearer ${pat}`,
        "User-Agent": "NextOS-Server-Proxy/1.2",
        "X-GitHub-Api-Version": "2022-11-28",
      },
    });
    if (resp.status === 404) {
      return expectedSha === "missing"
        ? { ok: true }
        : { ok: false, status: 409, message: "Manifest SHA mismatch: target file does not exist remotely." };
    }
    if (!resp.ok) {
      return { ok: false, status: 502, message: "Failed to verify remote manifest SHA." };
    }
    const payload = await resp.json();
    const remoteSha = String(payload && payload.sha ? payload.sha : "").trim().toLowerCase();
    if (!remoteSha || remoteSha !== expectedSha) {
      return {
        ok: false,
        status: 409,
        message: "Conflict: remote manifest changed since last read. Refresh before retrying.",
      };
    }
    return { ok: true };
  } catch {
    return { ok: false, status: 502, message: "Unable to verify remote manifest SHA." };
  }
}

async function dispatchGitHubWorkflow(env, action, device, region, payloadSummaryObj, expectedSha = "", fetchImpl = fetch) {
  const pat = String(env.GITHUB_PAT || "").trim();
  const owner = sanitizeText(env.GITHUB_OWNER, 64);
  const repo = sanitizeText(env.GITHUB_REPO, 64);
  const ref = sanitizeText(env.GITHUB_BRANCH || "main", 64);
  const workflowFile = sanitizeText(env.OTA_WORKFLOW_FILE || "ota-write-proxy.yml", 64);

  if (!pat || !owner || !repo || !/^[A-Za-z0-9_.-]+$/.test(owner) || !/^[A-Za-z0-9_.-]+$/.test(repo)) {
    return { ok: false, status: 503, message: "Upstream repository dispatch is not configured." };
  }
  if (!/^[A-Za-z0-9._-]+\.ya?ml$/.test(workflowFile)) {
    return { ok: false, status: 500, message: "Invalid workflow target configuration." };
  }

  const endpoint = `https://api.github.com/repos/${encodeURIComponent(owner)}/${encodeURIComponent(repo)}/actions/workflows/${encodeURIComponent(workflowFile)}/dispatches`;
  try {
    const resp = await fetchImpl(endpoint, {
      method: "POST",
      headers: {
        Accept: "application/vnd.github+json",
        Authorization: `Bearer ${pat}`,
        "User-Agent": "NextOS-Server-Proxy/1.2",
        "X-GitHub-Api-Version": "2022-11-28",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        ref,
        inputs: {
          action,
          device,
          region,
          expected_sha: expectedSha || "",
          payload_summary: JSON.stringify(payloadSummaryObj),
        },
      }),
    });
    if (resp.status === 204 || resp.ok) {
      return { ok: true, status: 202 };
    }
    return { ok: false, status: 502, message: "Upstream action dispatch failed." };
  } catch {
    return { ok: false, status: 502, message: "Upstream dispatch unavailable." };
  }
}

export function createWorkerHandler(deps = {}) {
  const fetchImpl = deps.fetchImpl || fetch;

  return {
    async fetch(request, env = {}) {
      const url = new URL(request.url);
      const path = url.pathname;
      const corsOrigin = resolveAllowedOrigin(request, env);

      if (corsOrigin === null) {
        return jsonResponse({ ok: false, message: "Origin not permitted." }, 403, "");
      }

      if (request.method === "OPTIONS") {
        return new Response(null, { status: 204, headers: securityHeaders(corsOrigin) });
      }

      if (request.method === "GET" && path === "/api/health") {
        const hasAuthSecrets = Boolean(
          String(env.DEV_PASSCODE_HASH || "").trim() &&
            String(env.SESSION_SECRET || "").trim().length >= 32 &&
            String(env.TURNSTILE_SECRET_KEY || "").trim()
        );
        return jsonResponse(
          {
            ok: true,
            service: "nextos-ota-proxy",
            mode: "strict_zero_client_secrets",
            configured: hasAuthSecrets,
          },
          200,
          corsOrigin
        );
      }

      // Public Closed Beta form submission -> Turnstile + rate limit + strict schema validation -> workflow_dispatch
      if (request.method === "POST" && path === "/api/beta/apply") {
        const rl = await checkRateLimit(request, env, "beta_apply", 5, 900);
        if (!rl.allowed) {
          return jsonResponse(
            { ok: false, message: "Too many submissions. Please try again later." },
            429,
            corsOrigin,
            { "Retry-After": String(rl.retryAfter) }
          );
        }

        const parsed = await readJsonBody(request, 8192);
        if (parsed.error) {
          return jsonResponse({ ok: false, message: parsed.error }, 400, corsOrigin);
        }
        const body = parsed.data;
        const turnstile = await verifyTurnstile(body.turnstileToken, request, env, fetchImpl);
        if (!turnstile.ok) {
          return jsonResponse({ ok: false, message: turnstile.reason }, 403, corsOrigin);
        }

        const device = sanitizeText(body.device, 32).toLowerCase();
        const region = sanitizeText(body.region, 16).toLowerCase();
        const currentBuild = sanitizeText(body.currentBuild, 32);
        const name = sanitizeText(body.name, 80);
        const email = sanitizeText(body.email, 160).toLowerCase();
        const handle = sanitizeText(body.handle, 40).replace(/^@+/, "");
        const note = sanitizeText(body.note, 400);
        const consent = body.consent === true;

        if (!DEVICE_REGEX.test(device)) {
          return jsonResponse({ ok: false, message: "Enter a valid lowercase device codename." }, 400, corsOrigin);
        }
        if (!REGION_REGEX.test(region)) {
          return jsonResponse({ ok: false, message: "Enter a valid region code." }, 400, corsOrigin);
        }
        if (currentBuild && !BUILD_REGEX.test(currentBuild)) {
          return jsonResponse({ ok: false, message: "Invalid current build format." }, 400, corsOrigin);
        }
        if (email && !EMAIL_REGEX.test(email)) {
          return jsonResponse({ ok: false, message: "Enter a valid email address or leave blank." }, 400, corsOrigin);
        }
        if (handle && !HANDLE_REGEX.test(handle)) {
          return jsonResponse({ ok: false, message: "Tester handle contains invalid characters." }, 400, corsOrigin);
        }
        if (!email && !handle) {
          return jsonResponse({ ok: false, message: "Provide an email or tester handle." }, 400, corsOrigin);
        }
        if (!consent) {
          return jsonResponse({ ok: false, message: "Pre-release testing consent is required." }, 400, corsOrigin);
        }

        const referenceId = `beta_${bytesToHex(crypto.getRandomValues(new Uint8Array(6)))}`;
        const contactType = handle ? "handle" : "email_redacted";
        const dispatch = await dispatchGitHubWorkflow(
          env,
          "beta_apply",
          device,
          region,
          {
            reference_id: referenceId,
            track: "beta",
            current_build: currentBuild || "unspecified",
            applicant_label: name || "tester",
            contact_type: contactType,
            has_note: Boolean(note),
            submitted_at_utc: new Date().toISOString(),
          },
          "",
          fetchImpl
        );
        if (!dispatch.ok) {
          return jsonResponse({ ok: false, message: dispatch.message }, dispatch.status, corsOrigin);
        }
        return jsonResponse(
          {
            ok: true,
            referenceId,
            message: "Closed Beta request verified and queued for review.",
          },
          202,
          corsOrigin
        );
      }

      // Developer Mode authentication -> Turnstile + rate limit + constant-time PBKDF2 verify -> short-lived HMAC session
      if (request.method === "POST" && path === "/api/dev/login") {
        const rl = await checkRateLimit(request, env, "dev_login", 5, 900);
        if (!rl.allowed) {
          return jsonResponse(
            { ok: false, message: "Too many login attempts. Please try again later." },
            429,
            corsOrigin,
            { "Retry-After": String(rl.retryAfter) }
          );
        }

        const parsed = await readJsonBody(request, 4096);
        if (parsed.error) {
          return jsonResponse({ ok: false, message: parsed.error }, 400, corsOrigin);
        }
        const turnstile = await verifyTurnstile(parsed.data.turnstileToken, request, env, fetchImpl);
        if (!turnstile.ok) {
          return jsonResponse({ ok: false, message: turnstile.reason }, 403, corsOrigin);
        }

        const expectedHash = String(env.DEV_PASSCODE_HASH || "").trim();
        if (!expectedHash) {
          return jsonResponse({ ok: false, message: "Developer authentication is not configured." }, 503, corsOrigin);
        }

        const candidate = sanitizeText(parsed.data.passcode, 128);
        const valid = await verifyPasscodeHash(candidate, expectedHash);
        if (!valid) {
          return jsonResponse({ ok: false, message: "Invalid developer passcode." }, 401, corsOrigin);
        }

        const session = await issueSessionToken(env);
        if (!session) {
          return jsonResponse({ ok: false, message: "Session signing secret is not configured." }, 503, corsOrigin);
        }

        return jsonResponse(
          {
            ok: true,
            token: session.token,
            expiresAt: session.expiresAt,
            expiresInSeconds: session.expiresInSeconds,
          },
          200,
          corsOrigin,
          {
            "Set-Cookie": `${COOKIE_NAME}=${encodeURIComponent(session.token)}; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age=${SESSION_TTL_SECONDS}`,
          }
        );
      }

      if (request.method === "POST" && path === "/api/dev/logout") {
        return jsonResponse({ ok: true }, 200, corsOrigin, {
          "Set-Cookie": `${COOKIE_NAME}=; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age=0`,
        });
      }

      // Authenticated session check
      if (request.method === "GET" && path === "/api/dev/session") {
        const claims = await verifySessionToken(extractSessionToken(request), env);
        if (!claims) {
          return jsonResponse({ ok: false, authenticated: false, message: "Authentication required." }, 401, corsOrigin);
        }
        return jsonResponse(
          {
            ok: true,
            authenticated: true,
            expiresAt: new Date(claims.exp * 1000).toISOString(),
          },
          200,
          corsOrigin
        );
      }

      // Authenticated Developer write dispatch (fail-closed)
      if (request.method === "POST" && path === "/api/dev/dispatch") {
        const claims = await verifySessionToken(extractSessionToken(request), env);
        if (!claims) {
          return jsonResponse({ ok: false, message: "Unauthorized." }, 401, corsOrigin);
        }

        const rl = await checkRateLimit(request, env, "dev_dispatch", 30, 900);
        if (!rl.allowed) {
          return jsonResponse(
            { ok: false, message: "Action rate limit reached." },
            429,
            corsOrigin,
            { "Retry-After": String(rl.retryAfter) }
          );
        }

        const parsed = await readJsonBody(request, 8192);
        if (parsed.error) {
          return jsonResponse({ ok: false, message: parsed.error }, 400, corsOrigin);
        }
        const body = parsed.data;
        const action = sanitizeText(body.action, 32);
        const device = sanitizeText(body.device, 32).toLowerCase();
        const region = sanitizeText(body.region, 16).toLowerCase();
        const releaseId = sanitizeText(body.releaseId, 64);
        const expectedSha = sanitizeText(body.expectedSha, 48).toLowerCase();
        const note = sanitizeText(body.note, 200);

        if (action !== "promote_wave" && action !== "review_beta") {
          return jsonResponse({ ok: false, message: "Action is not permitted." }, 400, corsOrigin);
        }
        if (!DEVICE_REGEX.test(device) || !REGION_REGEX.test(region)) {
          return jsonResponse({ ok: false, message: "Valid device and region are required." }, 400, corsOrigin);
        }
        if (expectedSha && expectedSha !== "missing" && !SHA1_40_REGEX.test(expectedSha)) {
          return jsonResponse({ ok: false, message: "Invalid manifest SHA format." }, 400, corsOrigin);
        }

        const shaCheck = await verifyRemoteManifestSha(env, device, region, expectedSha, fetchImpl);
        if (!shaCheck.ok) {
          return jsonResponse({ ok: false, message: shaCheck.message }, shaCheck.status, corsOrigin);
        }

        const dispatch = await dispatchGitHubWorkflow(
          env,
          action,
          device,
          region,
          {
            release_id: releaseId,
            expected_sha: expectedSha || "",
            note,
            requested_at_utc: new Date().toISOString(),
          },
          expectedSha,
          fetchImpl
        );
        if (!dispatch.ok) {
          return jsonResponse({ ok: false, message: dispatch.message }, dispatch.status, corsOrigin);
        }
        return jsonResponse(
          {
            ok: true,
            message: "Write workflow queued securely.",
          },
          202,
          corsOrigin
        );
      }

      return jsonResponse({ ok: false, message: "Not found." }, 404, corsOrigin);
    },
  };
}

export default createWorkerHandler();
