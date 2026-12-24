import type { Metadata } from "next";
import { cookies } from "next/headers";
import { REFRESH_COOKIE } from "@/lib/cookies";
import { Checkout } from "./checkout";

export const metadata: Metadata = { title: "Thanh toán", robots: { index: false } };

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  return <Checkout id={(await params).id} signedIn={(await cookies()).has(REFRESH_COOKIE)} />;
}
