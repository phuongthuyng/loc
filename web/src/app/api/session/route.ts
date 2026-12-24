import { NextResponse, type NextRequest } from "next/server";
import { REFRESH_COOKIE } from "@/lib/cookies";
import { clearSession, isSameOrigin, postJson } from "@/lib/session";
import { startSession } from "@/lib/sign-in";

export const POST = (request: NextRequest) => startSession(request, "/auth/login");

export async function DELETE(request: NextRequest) {
  if (!isSameOrigin(request)) return NextResponse.json({ code: "cross_site" }, { status: 403 });
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;
  // The browser forgets the session even if the backend cannot be reached.
  if (refreshToken) await postJson("/auth/logout", { refreshToken }).catch(() => undefined);
  const response = new NextResponse(null, { status: 204 });
  clearSession(response);
  return response;
}
