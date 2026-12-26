"use client";

import Link from "next/link";
import { useState, type ReactNode } from "react";
import { Leaves, Logo } from "./brand";
import { PhoneLogin } from "./phone-login";
import { Button, Field, linkClass, Notice, PinField, Problem, useAction } from "./ui";
import { request } from "@/lib/api";

export const PHONE = /^0[35789]\d{8}$/;

export function AuthFrame({ slogan, children }: { slogan: ReactNode; children: ReactNode }) {
  return (
    <div className="grid min-h-dvh lg:grid-cols-[minmax(0,4fr)_minmax(0,5fr)]">
      <div className="relative overflow-hidden bg-brand p-6 text-white lg:p-16">
        <Leaves accent className="top-[15%] left-[33%] h-[74%] max-lg:hidden" />
        <Link href="/" aria-label="Lộc, về trang chủ" className="relative"><Logo onBrand /></Link>
        <p className="absolute bottom-16 left-16 text-h1 font-bold tracking-tight max-lg:hidden">{slogan}</p>
      </div>
      <main className="flex items-start justify-center px-5 py-10 lg:items-center"><div className="w-full max-w-[400px]">{children}</div></main>
    </div>
  );
}

export function LoginForm({ next, ended }: { next: string; ended: boolean }) {
  const [phone, setPhone] = useState("");
  const [pin, setPin] = useState("");
  const [way, setWay] = useState<"pin" | "qr" | "phone">("pin");
  const { busy, error, run } = useAction();
  if (way !== "pin") return <PhoneLogin key={way} way={way} next={next} given={phone} onBack={() => setWay("pin")} />;
  return (
    <>
      <h1 className="text-center text-h1 font-bold tracking-tight">Đăng nhập</h1>
      <p className="mt-1 mb-6 text-center text-sm text-ink-2">Dùng số điện thoại và mã PIN, hoặc duyệt trên điện thoại.</p>
      <form className="space-y-4" onSubmit={(e) => {
        e.preventDefault();
        void run(async () => {
          try {
            await request("/api/session", { method: "POST", body: { phone, pin } });
          } catch (reason) {
            setPin("");
            throw reason;
          }
          window.location.assign(next);
        });
      }}>
        {ended && <Notice tone="warning">Phiên đăng nhập đã hết. Đăng nhập lại để tiếp tục.</Notice>}
        <Field label="Số điện thoại" type="tel" inputMode="tel" autoComplete="username" value={phone} maxLength={14} onChange={(e) => setPhone(e.target.value.replace(/\D/g, ""))} />
        <PinField value={pin} onChange={setPin} autoComplete="current-password" />
        <Problem error={error} />
        <Button type="submit" size="lg" className="w-full" busy={busy} disabled={!PHONE.test(phone) || pin.length !== 6}>Đăng nhập</Button>
      </form>
      <p className="my-5 flex items-center gap-4 text-caption text-ink-3 before:h-px before:flex-1 before:bg-line after:h-px after:flex-1 after:bg-line">hoặc</p>
      <div className="grid gap-3">
        <Button variant="outline" size="lg" onClick={() => setWay("qr")}>Đăng nhập bằng mã QR</Button>
        <Button variant="outline" size="lg" onClick={() => setWay("phone")}>Duyệt trên điện thoại</Button>
      </div>
      <p className="mt-5 text-center text-caption text-ink-3">Quên mã PIN? Đặt lại trong app Lộc.</p>
      <p className="mt-6 text-center text-sm text-ink-2">Chưa có tài khoản? <Link className={linkClass} href={`/register?next=${encodeURIComponent(next)}`}>Mở tài khoản</Link></p>
    </>
  );
}
