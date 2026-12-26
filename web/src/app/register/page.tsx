import type { Metadata } from "next";
import { AuthFrame } from "@/components/auth";
import { GetApp } from "@/components/register";
import { safeNext } from "@/lib/routes";

export const metadata: Metadata = { title: "Mở tài khoản" };

export default async function Page({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const { next } = await searchParams;
  return (
    <AuthFrame slogan={<>Mở tài khoản bằng CCCD<br />ngay trên điện thoại</>}>
      <GetApp next={safeNext(typeof next === "string" ? next : null)} />
    </AuthFrame>
  );
}
