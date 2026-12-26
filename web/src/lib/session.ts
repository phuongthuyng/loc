import "server-only";
import type { NextRequest, NextResponse } from "next/server";
import { ACCESS_COOKIE, REFRESH_COOKIE } from "./cookies";
import { once } from "./once";

export type Tokens = { accessToken: string; refreshToken: string; expiresInSeconds: number };

const BACKEND = process.env.LOC_API_URL ?? "http://localhost:8080";
const REFRESH_DAYS = 30;
/** The access cookie ends a little before the token, so a request never leaves with one that is about to expire. */
const SAFETY_SECONDS = 30;

export function callBackend(path: string, init: RequestInit = {}) {
  return fetch(`${BACKEND}/api/v1${path}`, { ...init, cache: "no-store", signal: AbortSignal.timeout(40_000) });
}

/** @param request whose network address belongs into the list of sign-ins, instead of the address of this server */
export function postJson(path: string, body: unknown, request?: NextRequest) {
  const headers = new Headers({ "Content-Type": "application/json" });
  const from = request?.headers.get("x-forwarded-for");
  if (from) headers.set("X-Forwarded-For", from);
  return callBackend(path, { method: "POST", headers, body: JSON.stringify(body) });
}

/** Null when the backend has nothing to give. */
export async function getJson<T>(path: string): Promise<T | null> {
  const response = await callBackend(path, { method: "GET" });
  return response.ok ? response.json() : null;
}

/**
 * A refresh token works once, and a second use ends the session. Several requests of one page can need a new token at the
 * same moment, so they share one answer. This holds for one server process; more of them would need a shared store.
 */
export const refresh = once(async (refreshToken: string): Promise<Tokens | null> => {
  const response = await postJson("/auth/refresh", { refreshToken });
  if (response.status === 401) return null;
  if (!response.ok) throw new Error(`refresh answered ${response.status}`);
  return response.json();
}, 30_000);

/** Browsers always send one of these headers with a request that changes something. */
export function isSameOrigin(request: NextRequest) {
  const site = request.headers.get("sec-fetch-site");
  if (site) return site === "same-origin";
  const origin = request.headers.get("origin");
  return origin !== null && URL.canParse(origin) && new URL(origin).host === request.headers.get("host");
}

function cookieOptions(request: NextRequest) {
  const protocol = request.headers.get("x-forwarded-proto") ?? request.nextUrl.protocol;
  return { httpOnly: true, sameSite: "lax", path: "/", secure: protocol.startsWith("https") } as const;
}

export function saveSession(request: NextRequest, response: NextResponse, tokens: Tokens) {
  const options = cookieOptions(request);
  response.cookies.set(ACCESS_COOKIE, tokens.accessToken, {
    ...options,
    maxAge: Math.max(tokens.expiresInSeconds - SAFETY_SECONDS, 1),
  });
  response.cookies.set(REFRESH_COOKIE, tokens.refreshToken, { ...options, maxAge: REFRESH_DAYS * 86_400 });
}

export function clearSession(response: NextResponse) {
  response.cookies.delete(ACCESS_COOKIE);
  response.cookies.delete(REFRESH_COOKIE);
}
