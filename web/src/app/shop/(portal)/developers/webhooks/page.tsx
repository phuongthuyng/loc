import type { Metadata } from "next";
import { WebhookLog } from "./log";

export const metadata: Metadata = { title: "Nhật ký webhook" };

export default function Page() {
  return <WebhookLog />;
}
