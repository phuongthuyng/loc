import type { NextRequest } from "next/server";
import { checkCode } from "@/lib/sign-in";

export async function POST(request: NextRequest, { params }: { params: Promise<{ id: string }> }) {
  return checkCode(request, (await params).id);
}
