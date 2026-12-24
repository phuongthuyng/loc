import type { NextRequest } from "next/server";
import { startSession } from "@/lib/sign-in";

export const POST = (request: NextRequest) => startSession(request, "/auth/register");
