import type { Metadata } from "next";
import { Payouts } from "./payouts";

export const metadata: Metadata = { title: "Tiền về" };

export default function Page() {
  return <Payouts />;
}
