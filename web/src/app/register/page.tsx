import type { Metadata } from "next";
import { AuthFrame, RegisterForm } from "@/components/auth";
import { safeNext } from "@/lib/routes";

export const metadata: Metadata = { title: "Mở tài khoản" };

export default async function Page({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const { next } = await searchParams;
  return (
    <AuthFrame slogan={<>Mở tài khoản<br />trong một phút</>}>
      <RegisterForm next={safeNext(typeof next === "string" ? next : null)} />
    </AuthFrame>
  );
}
