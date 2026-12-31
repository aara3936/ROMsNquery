import assert from "node:assert/strict";
import test from "node:test";
import {
  createWorkerHandler,
  hashPasscodePbkdf2,
  verifyPasscodeHash,
} from "../src/index.js";

const TEST_ORIGIN = "https://example.github.io";
const TEST_SESSION_SECRET = "a_very_long_test_only_session_signing_secret_32_chars_min";

async function makeTestEnv(overrides = {}) {
  const devHash = await hashPasscodePbkdf2("synthetic-dev-secret-9988");
  return {
    DEV_PASSCODE_HASH: devHash,
    SESSION_SECRET: TEST_SESSION_SECRET,
    GITHUB_PAT: "github_pat_synthetic_server_secret_0000000000000",
    GITHUB_OWNER: "acme",
    GITHUB_REPO: "ota-public",
    GITHUB_BRANCH: "main",
    OTA_WORKFLOW_FILE: "ota-write-proxy.yml",
    TURNSTILE_SECRET_KEY: "test_turnstile_secret",
    ALLOWED_ORIGIN: TEST_ORIGIN,
    ...overrides,
  };
}

function makeMockFetch({ turnstileOk = true, githubStatus = 204, remoteManifestSha = "1111111111111111111111111111111111111111" } = {}) {
  const calls = [];
  const fn = async (url, init = {}) => {
    calls.push({ url: String(url), init });
    if (String(url).includes("challenges.cloudflare.com/turnstile")) {
      return new Response(JSON.stringify({ success: turnstileOk }), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (String(url).includes("api.github.com/repos/") && String(url).includes("/contents/")) {
      return new Response(JSON.stringify({ sha: remoteManifestSha }), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (String(url).includes("api.github.com/repos/")) {
      return new Response(null, { status: githubStatus });
    }
    return new Response("Not Found", { status: 404 });
  };
  return { fetchImpl: fn, calls };
}

test("unauthenticated requests to protected developer routes are strictly rejected with 401", async () => {
  const env = await makeTestEnv();
  const { fetchImpl } = makeMockFetch();
  const worker = createWorkerHandler({ fetchImpl });

  const sessionRes = await worker.fetch(
    new Request("https://worker.example.com/api/dev/session", {
      method: "GET",
      headers: { Origin: TEST_ORIGIN },
    }),
    env
  );
  assert.equal(sessionRes.status, 401);

  const dispatchRes = await worker.fetch(
    new Request("https://worker.example.com/api/dev/dispatch", {
      method: "POST",
      headers: { Origin: TEST_ORIGIN, "Content-Type": "application/json" },
      body: JSON.stringify({ action: "promote_wave", device: "x10", region: "global" }),
    }),
    env
  );
  assert.equal(dispatchRes.status, 401);

  const forgedRes = await worker.fetch(
    new Request("https://worker.example.com/api/dev/dispatch", {
      method: "POST",
      headers: {
        Origin: TEST_ORIGIN,
        Authorization: "Bearer nextos_v1.Zm9yZ2Vk.aW52YWxpZA",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ action: "promote_wave", device: "x10", region: "global" }),
    }),
    env
  );
  assert.equal(forgedRes.status, 401);
});

test("rejects disallowed origin and prototype pollution payloads", async () => {
  const env = await makeTestEnv();
  const { fetchImpl } = makeMockFetch();
  const worker = createWorkerHandler({ fetchImpl });

  const badOriginRes = await worker.fetch(
    new Request("https://worker.example.com/api/health", {
      method: "GET",
      headers: { Origin: "https://evil.example.net" },
    }),
    env
  );
  assert.equal(badOriginRes.status, 403);

  const protoRes = await worker.fetch(
    new Request("https://worker.example.com/api/beta/apply", {
      method: "POST",
      headers: { Origin: TEST_ORIGIN, "Content-Type": "application/json" },
      body: '{"device":"x10","__proto__":{"polluted":true}}',
    }),
    env
  );
  assert.equal(protoRes.status, 400);
});

test("developer login verifies Turnstile + PBKDF2 passcode, issues short-lived session, and never leaks secrets", async () => {
  const env = await makeTestEnv();
  const { fetchImpl, calls } = makeMockFetch({ turnstileOk: true, githubStatus: 204 });
  const worker = createWorkerHandler({ fetchImpl });

  assert.equal(await verifyPasscodeHash("synthetic-dev-secret-9988", env.DEV_PASSCODE_HASH), true);
  assert.equal(await verifyPasscodeHash("wrong-passcode", env.DEV_PASSCODE_HASH), false);

  const loginRes = await worker.fetch(
    new Request("https://worker.example.com/api/dev/login", {
      method: "POST",
      headers: {
        Origin: TEST_ORIGIN,
        "CF-Connecting-IP": "198.51.100.10",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        passcode: "synthetic-dev-secret-9988",
        turnstileToken: "valid_turnstile_token_123456",
      }),
    }),
    env
  );
  assert.equal(loginRes.status, 200);
  const loginBody = await loginRes.json();
  assert.equal(loginBody.ok, true);
  assert.ok(loginBody.token.startsWith("nextos_v1."));
  assert.equal(JSON.stringify(loginBody).includes("github_pat_"), false);
  assert.equal(JSON.stringify(loginBody).includes("pbkdf2_sha256"), false);

  const dispatchRes = await worker.fetch(
    new Request("https://worker.example.com/api/dev/dispatch", {
      method: "POST",
      headers: {
        Origin: TEST_ORIGIN,
        Authorization: `Bearer ${loginBody.token}`,
        "CF-Connecting-IP": "198.51.100.10",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        action: "promote_wave",
        device: "x10",
        region: "global",
        releaseId: "x10-gl-120",
      }),
    }),
    env
  );
  assert.equal(dispatchRes.status, 202);
  assert.ok(calls.some((c) => c.url.includes("/actions/workflows/ota-write-proxy.yml/dispatches")));
});

test("beta apply enforces Turnstile, input validation, and sliding-window rate limits without echoing PII", async () => {
  const env = await makeTestEnv();
  const { fetchImpl } = makeMockFetch({ turnstileOk: true, githubStatus: 204 });
  const worker = createWorkerHandler({ fetchImpl });

  const failConsent = await worker.fetch(
    new Request("https://worker.example.com/api/beta/apply", {
      method: "POST",
      headers: {
        Origin: TEST_ORIGIN,
        "CF-Connecting-IP": "198.51.100.44",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        device: "x10",
        region: "gl",
        handle: "tester_one",
        consent: false,
        turnstileToken: "valid_turnstile_token_123456",
      }),
    }),
    env
  );
  assert.equal(failConsent.status, 400);

  for (let i = 0; i < 4; i += 1) {
    const okRes = await worker.fetch(
      new Request("https://worker.example.com/api/beta/apply", {
        method: "POST",
        headers: {
          Origin: TEST_ORIGIN,
          "CF-Connecting-IP": "198.51.100.44",
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          device: "x10",
          region: "gl",
          currentBuild: "120",
          name: "Tester",
          email: "private-tester@example.com",
          consent: true,
          turnstileToken: "valid_turnstile_token_123456",
        }),
      }),
      env
    );
    assert.equal(okRes.status, 202);
    const bodyText = await okRes.text();
    assert.equal(bodyText.includes("private-tester@example.com"), false);
    assert.equal(bodyText.includes("198.51.100.44"), false);
  }

  // 6th request from same IP hits 5 req / 15min rate limit
  const throttled = await worker.fetch(
    new Request("https://worker.example.com/api/beta/apply", {
      method: "POST",
      headers: {
        Origin: TEST_ORIGIN,
        "CF-Connecting-IP": "198.51.100.44",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        device: "x10",
        region: "gl",
        handle: "tester_one",
        consent: true,
        turnstileToken: "valid_turnstile_token_123456",
      }),
    }),
    env
  );
  assert.equal(throttled.status, 429);
});

test("developer dispatch enforces server-side optimistic concurrency SHA check (409 on conflict)", async () => {
  const env = await makeTestEnv();
  const { fetchImpl } = makeMockFetch({
    turnstileOk: true,
    githubStatus: 204,
    remoteManifestSha: "aaaa1111bbbb2222cccc3333dddd4444eeee5555",
  });
  const worker = createWorkerHandler({ fetchImpl });

  const loginRes = await worker.fetch(
    new Request("https://worker.example.com/api/dev/login", {
      method: "POST",
      headers: {
        Origin: TEST_ORIGIN,
        "CF-Connecting-IP": "198.51.100.77",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        passcode: "synthetic-dev-secret-9988",
        turnstileToken: "valid_turnstile_token_123456",
      }),
    }),
    env
  );
  const { token } = await loginRes.json();

  const staleRes = await worker.fetch(
    new Request("https://worker.example.com/api/dev/dispatch", {
      method: "POST",
      headers: {
        Origin: TEST_ORIGIN,
        Authorization: `Bearer ${token}`,
        "CF-Connecting-IP": "198.51.100.77",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        action: "promote_wave",
        device: "dev1",
        region: "global",
        releaseId: "dev1-global-120",
        expectedSha: "0000000000000000000000000000000000000000",
      }),
    }),
    env
  );
  assert.equal(staleRes.status, 409);

  const okRes = await worker.fetch(
    new Request("https://worker.example.com/api/dev/dispatch", {
      method: "POST",
      headers: {
        Origin: TEST_ORIGIN,
        Authorization: `Bearer ${token}`,
        "CF-Connecting-IP": "198.51.100.77",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        action: "promote_wave",
        device: "dev1",
        region: "global",
        releaseId: "dev1-global-120",
        expectedSha: "aaaa1111bbbb2222cccc3333dddd4444eeee5555",
      }),
    }),
    env
  );
  assert.equal(okRes.status, 202);
});
