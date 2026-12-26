"use client";

import Link from "next/link";
import { useState } from "react";
import { ApiError, request } from "@/lib/api";
import { PHONE } from "./auth";
import { Qr } from "./qr";
import { clock, useSecondsLeft } from "./time-left";
import { Button, Field, linkClass, Notice, PinField, Problem, useAction } from "./ui";

/** Tells how to run the app. It is in no store, because this is not a real bank. */
const APP_GUIDE = "https://github.com/phuongthuyng/loc#mobile-app-on-a-phone";

export function GetApp({ next }: { next: string }) {
  const [here, setHere] = useState(false);
  if (here) return <RegisterForm next={next} onBack={() => setHere(false)} />;
  return (
    <div className="text-center">
      <h1 className="text-h1 font-bold tracking-tight">Quét mã để tải Lộc</h1>
      <p className="mt-1 mb-6 text-sm text-ink-2">Dùng camera điện thoại. Có trên iPhone và Android.</p>
      <Qr content={APP_GUIDE} label="Mã QR tải app Lộc" className="mx-auto max-w-[264px] rounded-lg border border-line p-4" />
      <p className="mt-6 text-sm font-semibold">Cần CCCD gắn chip và số điện thoại chính chủ</p>
      <p className="my-5 flex items-center gap-4 text-caption text-ink-3 before:h-px before:flex-1 before:bg-line after:h-px after:flex-1 after:bg-line">hoặc</p>
      <div className="grid gap-3">
        <Link href={`/login?next=${encodeURIComponent(next)}`} className="flex min-h-13 items-center justify-center rounded-md border border-line-strong font-semibold hover:bg-page">Tôi đã có tài khoản</Link>
        <button type="button" className={linkClass} onClick={() => setHere(true)}>Mở tài khoản thử ngay trên web</button>
      </div>
      <p className="mt-6 text-caption text-ink-3">Bản thử chưa có trên App Store và Google Play. Mã dẫn tới hướng dẫn chạy app trên GitHub.</p>
    </div>
  );
}

type Sent = { id: string; resendAt: number; demoCode: string | null };

/** Opens an account without a citizen card. The customer can show the card in the app later. */
function RegisterForm({ next, onBack }: { next: string; onBack: () => void }) {
  const [phone, setPhone] = useState("");
  const [fullName, setFullName] = useState("");
  const [pin, setPin] = useState("");
  const [again, setAgain] = useState("");
  const [code, setCode] = useState("");
  const [sent, setSent] = useState<Sent | null>(null);
  const [phoneProof, setPhoneProof] = useState("");
  const { busy, error, run } = useAction();
  const wait = useSecondsLeft(sent?.resendAt ?? 0) ?? 0;
  const differs = again.length === 6 && again !== pin;

  const send = () => run(async () => {
    const answer = await request<{ id: string; resendInSeconds: number; demoCode: string | null }>("/api/registration/codes", { method: "POST", body: { phone } });
    setCode("");
    setPhoneProof("");
    setSent({ id: answer.id, demoCode: answer.demoCode, resendAt: Date.now() + answer.resendInSeconds * 1000 });
  });
  const open = () => run(async () => {
    let proof = phoneProof;
    if (!proof) {
      try {
        proof = (await request<{ proof: string }>(`/api/registration/codes/${sent!.id}`, { method: "POST", body: { code } })).proof;
      } catch (reason) {
        setCode("");
        throw reason;
      }
      setPhoneProof(proof);
    }
    try {
      await request("/api/registration", { method: "POST", body: { phoneProof: proof, fullName: fullName.trim(), pin } });
    } catch (reason) {
      if (reason instanceof ApiError && reason.code === "pin_too_easy") {
        setPin("");
        setAgain("");
        setSent(null);
      }
      throw reason;
    }
    window.location.assign(next);
  });

  if (sent) {
    return (
      <>
        <h1 className="text-center text-h1 font-bold tracking-tight">Nhập mã OTP</h1>
        <p className="mt-1 mb-6 text-center text-sm text-ink-2">Mã 6 số vừa gửi tới {phone.replace(/^(\d{4})(\d{3})/, "$1 $2 ")}.</p>
        <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); void open(); }}>
          <Field label="Mã OTP" inputMode="numeric" autoComplete="one-time-code" autoFocus maxLength={6} value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))} hint={sent.demoCode ? `Bản thử không gửi tin nhắn. Mã của bạn là ${sent.demoCode}.` : undefined} />
          <Problem error={error} />
          <Notice>Nhân viên Lộc không bao giờ hỏi mã này. Đừng đọc mã cho bất kỳ ai.</Notice>
          <Button type="submit" size="lg" className="w-full" busy={busy} disabled={code.length !== 6}>Xác nhận</Button>
        </form>
        <p className="mt-6 flex justify-center gap-6 text-sm">
          {wait > 0 ? <span className="text-ink-2">Gửi lại mã sau {clock(wait)}</span> : <button type="button" className={linkClass} disabled={busy} onClick={send}>Gửi lại mã</button>}
          <button type="button" className={linkClass} onClick={() => setSent(null)}>Sửa thông tin</button>
        </p>
      </>
    );
  }
  const ready = !!fullName.trim() && PHONE.test(phone) && pin.length === 6 && again === pin;
  return (
    <>
      <h1 className="text-center text-h1 font-bold tracking-tight">Mở tài khoản thử</h1>
      <p className="mt-1 mb-6 text-center text-sm text-ink-2">Số điện thoại cũng là số tài khoản của bạn.</p>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); void (phoneProof ? open() : send()); }}>
        <Field label="Họ và tên" autoComplete="name" maxLength={100} value={fullName} onChange={(e) => setFullName(e.target.value)} />
        <Field label="Số điện thoại" type="tel" inputMode="tel" autoComplete="username" maxLength={14} value={phone} onChange={(e) => { setPhone(e.target.value.replace(/\D/g, "")); setPhoneProof(""); }}
          hint={phone.length >= 10 && !PHONE.test(phone) ? "Số di động Việt Nam có 10 số, bắt đầu bằng 03, 05, 07, 08 hoặc 09." : undefined} />
        <PinField label="Đặt mã PIN 6 số" value={pin} onChange={setPin} autoComplete="new-password" hint="Không dùng số lặp lại hoặc số liền nhau" />
        <PinField label="Nhập lại mã PIN" value={again} onChange={setAgain} autoComplete="new-password" hint={differs ? "Hai mã PIN chưa giống nhau." : undefined} />
        <Problem error={error} />
        <Notice>Đây là sản phẩm portfolio, không phải ngân hàng thật. Đừng dùng mã PIN bạn đang dùng ở nơi khác.</Notice>
        <Button type="submit" size="lg" className="w-full" busy={busy} disabled={!ready}>{phoneProof ? "Mở tài khoản" : "Nhận mã OTP"}</Button>
      </form>
      <p className="mt-6 text-center"><button type="button" className={linkClass} onClick={onBack}>Quay lại</button></p>
    </>
  );
}
