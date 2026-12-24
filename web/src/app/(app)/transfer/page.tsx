import type { Metadata } from "next";
import { TransferForm } from "./form";

export const metadata: Metadata = { title: "Chuyển tiền" };

export default async function Page({ searchParams }: { searchParams: Promise<{ to?: string | string[] }> }) {
  const { to } = await searchParams;
  return <TransferForm repeatId={typeof to === "string" ? to : undefined} />;
}
