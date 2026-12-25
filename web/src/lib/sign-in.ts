import "server-only";
import { NextResponse, type NextRequest } from "next/server";
import { browserName } from "./device";
import { isSameOrigin, postJson, saveSession } from "./session";

/** Logs in or registers. The tokens go into cookies and never into the answer. */
export async function startSession(request: NextRequest, path: "/auth/login" | "/auth/register") {
  if (!isSameOrigin(request)) return NextResponse.json({ code: "cross_site" }, { status: 403 });
  try {
    const answer = await postJson(path, { ...(await request.json()), device: browserName(request.headers.get("user-agent")) });
    if (!answer.ok) return NextResponse.json(await answer.json().catch(() => ({})), { status: answer.status });
    const response = new NextResponse(null, { status: 204 });
    saveSession(request, response, await answer.json());
    return response;
  } catch {
    return NextResponse.json({ code: "unreachable" }, { status: 502 });
  }
}
