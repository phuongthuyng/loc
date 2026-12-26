import type { Metadata } from "next";
import { Approval } from "./approval";

export const metadata: Metadata = { title: "Chuyển tiền" };

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  return <Approval id={(await params).id} />;
}
