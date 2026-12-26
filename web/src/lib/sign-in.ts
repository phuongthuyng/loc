import "server-only";
import { NextResponse, type NextRequest } from "next/server";
import { browserName } from "./device";
import { isSameOrigin, postJson, saveSession } from "./session";

/** Logs in or registers. The tokens go into cookies and never into the answer. */
export const startSession = (request: NextRequest, path: "/auth/login" | "/auth/register") => answer(request, async (body, device) => {
  const reply = await postJson(path, { ...body, device }, request);
  return reply.ok ? signedIn(request, await reply.json()) : passOn(reply);
});

/** Asks the phone of the customer to let this browser in. */
export const askPhone = (request: NextRequest) => answer(request, async ({ phone }, browser) =>
  passOn(await postJson("/auth/web-sign-ins", { phone: phone ?? null, browser }, request)));

/** Answers 202 until the customer has decided. */
export const finishOnPhone = (request: NextRequest, id: string) => answer(request, async ({ secret }) => {
  const reply = await postJson(`/auth/web-sign-ins/${encodeURIComponent(id)}/tokens`, { secret });
  return reply.status === 200 ? signedIn(request, await reply.json()) : passOn(reply);
});

function signedIn(request: NextRequest, tokens: Parameters<typeof saveSession>[2]) {
  const response = new NextResponse(null, { status: 204 });
  saveSession(request, response, tokens);
  return response;
}

const passOn = async (reply: Response) => NextResponse.json(await reply.json().catch(() => ({})), { status: reply.status });

async function answer(request: NextRequest, work: (body: Record<string, unknown>, browser: string) => Promise<NextResponse>) {
  if (!isSameOrigin(request)) return NextResponse.json({ code: "cross_site" }, { status: 403 });
  try {
    return await work(await request.json(), browserName(request.headers.get("user-agent")));
  } catch {
    return NextResponse.json({ code: "unreachable" }, { status: 502 });
  }
}
