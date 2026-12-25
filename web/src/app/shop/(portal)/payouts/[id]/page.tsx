import type { Metadata } from "next";
import { PayoutDetail } from "./detail";

export const metadata: Metadata = { title: "Kỳ tiền về" };

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  return <PayoutDetail id={(await params).id} />;
}
