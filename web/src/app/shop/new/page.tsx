import type { Metadata } from "next";
import { NewShop } from "./new-shop";

export const metadata: Metadata = { title: "Mở cổng thanh toán" };

export default function Page() {
  return <NewShop />;
}
