import type { Metadata } from "next";
import { OrderDetail } from "./detail";

export const metadata: Metadata = { title: "Đơn hàng" };

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  return <OrderDetail id={(await params).id} />;
}
