import { NextResponse, type NextRequest } from "next/server";
import { REFRESH_COOKIE } from "@/lib/cookies";

/** Only decides which page to show. The backend checks the token of every request for data. */
export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  if (request.cookies.has(REFRESH_COOKIE)) return NextResponse.next();
  const login = new URL("/login", request.url);
  login.searchParams.set("next", pathname + search);
  return NextResponse.redirect(login);
}

export const config = {
  matcher: ["/overview", "/account", "/transfer/:path*", "/transactions/:path*", "/receive", "/cards", "/savings", "/spending", "/shop/:path*"],
};
