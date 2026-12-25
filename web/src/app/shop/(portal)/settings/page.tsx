import type { Metadata } from "next";
import { Settings } from "./settings";

export const metadata: Metadata = { title: "Cài đặt cửa hàng" };

export default function Page() {
  return <Settings />;
}
