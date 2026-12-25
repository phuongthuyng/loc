import { expect, it, vi } from "vitest";
import { ApiError, createClient } from "./client";

type Call = { path: string; token?: string; body?: Record<string, string>; key?: string };

/** A backend that accepts each refresh token once and only the newest access token. */
function backend({ ended = false } = {}) {
  let number = 0;
  const calls: Call[] = [];
  const answer = (status: number, body?: unknown) => new Response(body === undefined ? null : JSON.stringify(body), { status });
  const tokens = () => answer(200, { accessToken: `a${++number}`, refreshToken: `r${number}`, expiresInSeconds: 600 });
  const send = vi.fn(async (url: string, init: RequestInit) => {
    const headers = init.headers as Record<string, string>;
    const call = {
      path: url.replace("http://bank", ""), token: headers.Authorization?.replace("Bearer ", ""), key: headers["Idempotency-Key"],
      body: init.body ? JSON.parse(String(init.body)) : undefined,
    };
    calls.push(call);
    await Promise.resolve();
    if (call.path === "/auth/login") return tokens();
    if (call.path === "/auth/refresh") return !ended && call.body.refreshToken === `r${number}` ? tokens() : answer(401, { code: "session_ended" });
    if (call.path === "/pin") return answer(401, { code: "wrong_pin" });
    if (call.path === "/auth/logout") throw new TypeError("offline");
    return call.token === `a${number}` ? answer(200, { ok: true }) : answer(401);
  });
  return { calls, send: send as unknown as typeof fetch, revokeAccess: () => { number++; }, setEnded: () => { ended = true; } };
}

function open(server: ReturnType<typeof backend>) {
  let time = 0;
  const saved: (string | null)[] = [];
  const onEnded = vi.fn();
  const client = createClient({ baseUrl: "http://bank", fetch: server.send, now: () => time, save: async (token) => { saved.push(token); }, onEnded });
  return { client, saved, onEnded, wait: (ms: number) => { time += ms; } };
}

const login = { phone: "0912345678", pin: "246810" };

it("shares one refresh between requests that start together", async () => {
  const server = backend();
  const { client, saved, wait } = open(server);
  await client.start("/auth/login", login);
  wait(595_000);
  await Promise.all([client.request("/accounts/me"), client.request("/transfers"), client.request("/jars")]);
  expect(server.calls.filter((c) => c.path === "/auth/refresh")).toHaveLength(1);
  expect(server.calls.filter((c) => c.token === "a2")).toHaveLength(3);
  expect(saved).toEqual(["r1", "r2"]);
});

it("says that the session ended, once, and forgets it", async () => {
  const server = backend();
  const { client, saved, onEnded, wait } = open(server);
  await client.start("/auth/login", login);
  wait(600_000);
  server.setEnded();
  const results = await Promise.allSettled([client.request("/accounts/me"), client.request("/jars")]);
  expect(results.map((r) => r.status === "rejected" && (r.reason as ApiError).code)).toEqual(["session_ended", "session_ended"]);
  expect(onEnded).toHaveBeenCalledTimes(1);
  expect(saved.at(-1)).toBeNull();
});

it("keeps the session while there is no network", async () => {
  const server = backend();
  const { client, saved, onEnded, wait } = open(server);
  await client.start("/auth/login", login);
  wait(600_000);
  vi.mocked(server.send).mockRejectedValueOnce(new TypeError("offline"));
  await expect(client.request("/accounts/me")).rejects.toMatchObject({ code: "unreachable", isUnclear: true });
  expect(onEnded).not.toHaveBeenCalled();
  expect(saved).toEqual(["r1"]);
  await expect(client.request("/accounts/me")).resolves.toEqual({ ok: true });
});

it("does not take a wrong PIN for an ended session", async () => {
  const server = backend();
  const { client } = open(server);
  await client.start("/auth/login", login);
  await expect(client.request("/pin", { method: "POST" })).rejects.toMatchObject({ code: "wrong_pin" });
  expect(server.calls.some((c) => c.path === "/auth/refresh")).toBe(false);
});

it("signs out on the phone even without a network", async () => {
  const server = backend();
  const { client, saved } = open(server);
  await client.start("/auth/login", login);
  await client.end();
  expect(saved.at(-1)).toBeNull();
  await expect(client.request("/accounts/me")).rejects.toMatchObject({ code: "session_ended" });
});
