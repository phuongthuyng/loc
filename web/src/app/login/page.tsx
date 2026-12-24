import type { Metadata } from "next";
import { AuthFrame, LoginForm } from "@/components/auth";
import { safeNext } from "@/lib/routes";

export const metadata: Metadata = { title: "Đăng nhập" };

export default async function Page({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const { next, ended } = await searchParams;
  return (
    <AuthFrame slogan={<>Tiền vào nhẹ,<br />tiền ra rõ.</>}>
      <LoginForm next={safeNext(typeof next === "string" ? next : null)} ended={ended === "1"} />
    </AuthFrame>
  );
}
