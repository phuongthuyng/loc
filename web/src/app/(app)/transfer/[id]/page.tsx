import type { Metadata } from "next";
import { TransferResult } from "./result";

export const metadata: Metadata = { title: "Lệnh chuyển tiền" };

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  return <TransferResult id={(await params).id} />;
}
