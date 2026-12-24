import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { TransactionDetail } from "./detail";

export const metadata: Metadata = { title: "Chi tiết giao dịch" };

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  if (!/^\d{1,15}$/.test(id)) notFound();
  return <TransactionDetail id={Number(id)} />;
}
