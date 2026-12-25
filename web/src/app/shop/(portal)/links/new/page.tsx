import type { Metadata } from "next";
import { NewLink } from "./form";

export const metadata: Metadata = { title: "Tạo link thanh toán" };

export default function Page() {
  return <NewLink />;
}
