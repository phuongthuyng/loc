import type { Metadata } from "next";
import { Orders } from "./orders";

export const metadata: Metadata = { title: "Giao dịch của cửa hàng" };

export default function Page() {
  return <Orders />;
}
