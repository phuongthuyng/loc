import type { Metadata } from "next";
import { Developers } from "./developers";

export const metadata: Metadata = { title: "Tích hợp API" };

export default function Page() {
  return <Developers />;
}
