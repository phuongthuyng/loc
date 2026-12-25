import type { Metadata } from "next";
import { Links } from "./links";

export const metadata: Metadata = { title: "Link thanh toán" };

export default function Page() {
  return <Links />;
}
