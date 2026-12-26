"use client";

import { useEffect, useRef, useState } from "react";
import { ApiError, request } from "@/lib/api";
import { PHONE } from "./auth";
import { Qr } from "./qr";
import { clock, useSecondsLeft } from "./time-left";
import { Button, Field, linkClass, Loading, Problem, useAction } from "./ui";

type Asked = { id: string; secret: string; until: number };

/** Lets a customer in who says yes in the app, after a push to a known number or after scanning a code. */
export function PhoneLogin({ way, next, given, onBack }: { way: "qr" | "phone"; next: string; given: string; onBack: () => void }) {
  const [phone, setPhone] = useState(given);
  const [asked, setAsked] = useState<Asked | null>(null);
  const [refusal, setRefusal] = useState<unknown>(null);
  const { busy, error, run } = useAction();
  const started = useRef(false);

  const ask = () => run(async () => {
    setRefusal(null);
    const answer = await request<{ id: string; secret: string; expiresInSeconds: number }>("/api/session/request", { method: "POST", body: way === "qr" ? {} : { phone } });
    setAsked({ id: answer.id, secret: answer.secret, until: Date.now() + answer.expiresInSeconds * 1000 });
  });

  useEffect(() => {
    if (way !== "qr" || started.current) return;
    started.current = true;
    void ask();
  });

  useEffect(() => {
    if (!asked) return;
    let timer: ReturnType<typeof setTimeout>;
    let stopped = false;
    const look = async () => {
      try {
        // The answer is empty once the cookies of the session are set, and {} while nobody has decided.
        const waiting = await request<object | undefined>(`/api/session/request/${asked.id}`, { method: "POST", body: { secret: asked.secret } });
        if (!waiting) return window.location.assign(next);
      } catch (reason) {
        if (reason instanceof ApiError && !reason.isUnclear) {
          setAsked(null);
          return setRefusal(reason);
        }
      }
      if (!stopped) timer = setTimeout(look, 2000);
    };
    timer = setTimeout(look, 2000);
    return () => { stopped = true; clearTimeout(timer); };
  }, [asked, next]);

  const problem = <Problem error={error ?? refusal} />;
  const back = <p className="mt-6 text-center"><button type="button" className={linkClass} onClick={onBack}>Đăng nhập bằng mã PIN</button></p>;
  if (way === "qr") {
    return (
      <>
        <h1 className="text-center text-h1 font-bold tracking-tight">Quét mã để đăng nhập</h1>
        <p className="mt-1 mb-6 text-center text-sm text-ink-2">Mở app Lộc, bấm Quét QR rồi đưa máy ảnh vào mã này.</p>
        {asked ? <><Qr content={`${window.location.origin}/sign-in/${asked.id}`} label="Mã QR đăng nhập" className="mx-auto max-w-[264px] rounded-lg border border-line p-4" /><Left until={asked.until} prefix="Mã hết hạn sau" /></>
          : refusal || error ? <div className="grid gap-4">{problem}<Button size="lg" busy={busy} onClick={ask}>Tạo mã mới</Button></div> : <Loading rows={4} />}
        {back}
      </>
    );
  }
  return (
    <>
      <h1 className="text-center text-h1 font-bold tracking-tight">Duyệt trên điện thoại</h1>
      <div className="mt-1 mb-6 text-center text-sm text-ink-2">{asked ? <Left until={asked.until} prefix="Mở app Lộc và bấm Đúng là tôi. Yêu cầu hết hạn sau" /> : "Lộc gửi yêu cầu tới app trên điện thoại của bạn."}</div>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); void ask(); }}>
        <Field label="Số điện thoại" type="tel" inputMode="tel" autoComplete="username" value={phone} maxLength={14} onChange={(e) => { setPhone(e.target.value.replace(/\D/g, "")); setAsked(null); }} />
        {problem}
        <Button type="submit" size="lg" className="w-full" busy={busy} disabled={!PHONE.test(phone)}>{asked ? "Gửi lại yêu cầu" : "Gửi yêu cầu"}</Button>
      </form>
      {back}
    </>
  );
}

function Left({ until, prefix }: { until: number; prefix: string }) {
  const left = useSecondsLeft(until);
  return <p role="status" className="mt-4 text-center text-sm text-ink-2 first:mt-0">{prefix} {left === null ? "2 phút" : clock(left)}.</p>;
}
