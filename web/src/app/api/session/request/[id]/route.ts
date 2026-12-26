import type { NextRequest } from "next/server";
import { finishOnPhone } from "@/lib/sign-in";

export const POST = async (request: NextRequest, { params }: { params: Promise<{ id: string }> }) => finishOnPhone(request, (await params).id);
