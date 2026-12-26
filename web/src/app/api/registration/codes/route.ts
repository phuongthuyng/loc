import type { NextRequest } from "next/server";
import { sendCode } from "@/lib/sign-in";

export const POST = (request: NextRequest) => sendCode(request);
