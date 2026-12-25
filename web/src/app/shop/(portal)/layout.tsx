import type { ReactNode } from "react";
import { Portal } from "@/components/shop/portal";

export default function ShopLayout({ children }: { children: ReactNode }) {
  return <Portal>{children}</Portal>;
}
