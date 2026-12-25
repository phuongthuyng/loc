import type { Metadata } from "next";
import { ShopOverview } from "./overview";

export const metadata: Metadata = { title: "Cửa hàng" };

export default function Page() {
  return <ShopOverview />;
}
