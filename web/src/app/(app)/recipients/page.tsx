import type { Metadata } from "next";
import { Recipients } from "./recipients";

export const metadata: Metadata = { title: "Người nhận" };

export default function Page() {
  return <Recipients />;
}
