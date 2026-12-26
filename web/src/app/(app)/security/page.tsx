import type { Metadata } from "next";
import { Security } from "./security";

export const metadata: Metadata = { title: "Bảo mật" };

export default function Page() {
  return <Security />;
}
