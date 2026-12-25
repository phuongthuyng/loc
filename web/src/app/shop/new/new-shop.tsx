"use client";

import { useRouter } from "next/navigation";
import { Application } from "@/components/shop/application";
import { rememberShop } from "@/lib/use-shop";

export function NewShop() {
  const router = useRouter();
  return <Application onCreated={(id) => { rememberShop(id); router.push("/shop"); }} />;
}
