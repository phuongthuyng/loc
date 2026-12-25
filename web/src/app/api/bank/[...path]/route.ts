import { NextResponse, type NextRequest } from "next/server";
import { ACCESS_COOKIE, REFRESH_COOKIE } from "@/lib/cookies";
import { backendPath } from "@/lib/routes";
import { callBackend, clearSession, isSameOrigin, refresh, saveSession, type Tokens } from "@/lib/session";

type Context = { params: Promise<{ path: string[] }> };

const problem = (status: number, code: string) => NextResponse.json({ code }, { status });

/** Passes a request to the backend with the token from the cookie, which scripts in the browser cannot read. */
async function forward(request: NextRequest, { params }: Context) {
  const path = backendPath((await params).path);
  if (!path) return problem(404, "not_found");
  if (request.method !== "GET" && !isSameOrigin(request)) return problem(403, "cross_site");

  const body = request.method === "GET" ? undefined : await request.text();
  const send = (token?: string) => {
    const headers = new Headers({ "Content-Type": "application/json" });
    for (const name of ["Idempotency-Key", "Loc-Merchant-Id"]) {
      const value = request.headers.get(name);
      if (value) headers.set(name, value);
    }
    if (token) headers.set("Authorization", `Bearer ${token}`);
    return callBackend(path + request.nextUrl.search, { method: request.method, headers, body: body || undefined });
  };

  try {
    const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;
    let token = request.cookies.get(ACCESS_COOKIE)?.value;
    let renewed: Tokens | null = null;
    let ended = false;
    const renew = async () => {
      if (!refreshToken) return;
      renewed = await refresh(refreshToken);
      ended = renewed === null;
      token = renewed?.accessToken;
    };

    if (!token) await renew();
    let answer = await send(token);
    let text = await answer.text();
    if (answer.status === 401 && token && !renewed && codeOf(text) !== "wrong_pin") {
      await renew();
      if (token) {
        answer = await send(token);
        text = await answer.text();
      }
    }

    const response = new NextResponse(text || null, {
      status: answer.status,
      headers: { "Content-Type": answer.headers.get("content-type") ?? "application/json", "Cache-Control": "no-store" },
    });
    if (renewed) saveSession(request, response, renewed);
    if (ended) clearSession(response);
    return response;
  } catch {
    return problem(502, "unreachable");
  }
}

function codeOf(text: string): string | undefined {
  try {
    return JSON.parse(text).code;
  } catch {
    return undefined;
  }
}

export { forward as GET, forward as POST, forward as PUT, forward as DELETE };
