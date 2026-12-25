"use client";

import { Check, Clock, CircleX, PenLine } from "lucide-react";
import Link from "next/link";
import { useState, type ReactNode } from "react";
import { Logo } from "@/components/brand";
import { useSignedIn } from "@/components/shell";
import { Button, ButtonLink, Facts, Field, linkClass, Notice, Panel, Problem, useAction } from "@/components/ui";
import { bank, reloadAll } from "@/lib/api";
import { bankName } from "@/lib/labels";
import type { Shop } from "@/lib/types";
import { useAccount } from "@/lib/use-statement";
import { PayoutForm } from "./payout-form";

const STEPS = [
  ["Thông tin cửa hàng", "Tên, mã số thuế, người đại diện"],
  ["Tài khoản nhận tiền", "Nơi tiền bán hàng chuyển về"],
  ["Lộc duyệt hồ sơ", "Kiểm tra trước khi nhận tiền thật"],
] as const;

/** Opening a shop, from the first form until an employee has decided. */
export function Application({ shop, chooser, onCreated }: { shop?: Shop; chooser?: ReactNode; onCreated: (id: string) => void }) {
  useSignedIn();
  const [editing, setEditing] = useState<0 | 1 | null>(null);
  const owner = !shop || shop.role === "OWNER";
  const step = !shop ? 0 : editing ?? (owner && !shop.payoutAccount && shop.status !== "REJECTED" ? 1 : 2);
  return (
    <div className="min-h-dvh bg-page">
      <header className="border-b border-line bg-white">
        <div className="mx-auto flex max-w-[1160px] items-center justify-between gap-4 px-4 py-4 sm:px-6">
          <Link href="/" aria-label="Lộc, về trang chủ"><Logo /></Link>
          <Link href="/overview" className={linkClass}>Về tài khoản cá nhân</Link>
        </div>
      </header>
      <main className="mx-auto grid max-w-[1160px] items-start gap-8 px-4 py-8 sm:px-6 lg:grid-cols-[320px_minmax(0,1fr)] lg:gap-16 lg:py-12">
        <div>
          <h1 className="mb-6 text-h1 font-bold tracking-tight">Mở cổng thanh toán</h1>
          <ol>{STEPS.map(([name, text], i) => <Step key={name} name={name} text={text} state={i < step ? "done" : i === step ? "now" : "next"} last={i === STEPS.length - 1} />)}</ol>
          {chooser && <div className="mt-6">{chooser}</div>}
        </div>
        {step === 0 && <InfoStep shop={shop} onSaved={(id) => { setEditing(null); onCreated(id); }} />}
        {step === 1 && (
          <Panel title="Tài khoản nhận tiền">
            <p className="mb-4 text-sm text-ink-2">Tiền bán hàng được đối soát rồi chuyển về tài khoản này mỗi ngày.</p>
            <PayoutForm shop={shop!} action="Gửi hồ sơ" onSaved={() => setEditing(null)} />
          </Panel>
        )}
        {step === 2 && <ReviewStep shop={shop!} owner={owner} onEdit={setEditing} />}
      </main>
    </div>
  );
}

function Step({ name, text, state, last }: { name: string; text: string; state: "done" | "now" | "next"; last: boolean }) {
  const color = { done: "bg-brand text-white", now: "bg-accent", next: "bg-line" }[state];
  return (
    <li className="flex gap-3" aria-current={state === "now" ? "step" : undefined}>
      <span className="flex flex-col items-center">
        <span className={`grid size-6 shrink-0 place-items-center rounded-full ${color}`}>
          {state === "done" ? <Check size={14} aria-hidden /> : state === "now" && <span className="size-2 rounded-full bg-on-accent" />}
        </span>
        {!last && <span className={`w-0.5 flex-1 ${state === "done" ? "bg-brand" : "bg-line"}`} />}
      </span>
      <span className="pb-6">
        <span className={`block font-semibold ${state === "next" ? "text-ink-2" : ""}`}>{name}{state === "done" && <span className="sr-only">, đã xong</span>}</span>
        <span className="block text-sm text-ink-2">{text}</span>
      </span>
    </li>
  );
}

function InfoStep({ shop, onSaved }: { shop?: Shop; onSaved: (id: string) => void }) {
  const { data: account } = useAccount();
  const [name, setName] = useState(shop?.name ?? "");
  const [taxCode, setTaxCode] = useState(shop?.taxCode ?? "");
  const [website, setWebsite] = useState(shop?.website ?? "");
  const [person, setPerson] = useState(shop?.representative ?? null);
  const representative = person ?? account?.ownerName ?? "";
  const { busy, error, run } = useAction();
  return (
    <Panel title="Thông tin cửa hàng">
      <form className="space-y-4" onSubmit={(e) => {
        e.preventDefault();
        void run(async () => {
          const body = { name: name.trim(), taxCode, website: website.trim() || null, representative: representative.trim() };
          const saved = await bank<Shop>(shop ? `/merchants/${shop.id}/application` : "/merchants", { method: shop ? "PUT" : "POST", body });
          await reloadAll();
          onSaved(saved.id);
        });
      }}>
        <Field label="Tên cửa hàng" maxLength={100} value={name} onChange={(e) => setName(e.target.value)} hint="Tên này hiện trên trang thanh toán của khách" />
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Mã số thuế" inputMode="numeric" maxLength={14} value={taxCode} onChange={(e) => setTaxCode(e.target.value.replace(/[^\d-]/g, ""))} hint="10 số, hoặc 13 số với chi nhánh" />
          <Field label="Người đại diện" autoComplete="name" maxLength={100} value={representative} onChange={(e) => setPerson(e.target.value)} hint="Theo giấy đăng ký kinh doanh" />
        </div>
        <Field label="Website hoặc trang bán hàng (không bắt buộc)" maxLength={255} value={website} onChange={(e) => setWebsite(e.target.value)} />
        <Notice>Phí cổng 0,8% mỗi giao dịch thành công. Không phí mở, không phí duy trì.</Notice>
        <Notice>Đây là sản phẩm portfolio. Dùng thông tin bịa ra, ví dụ mã số thuế 0318000215.</Notice>
        <Problem error={error} />
        <Button type="submit" busy={busy} disabled={!name.trim() || !representative.trim() || !/^\d{10}(-?\d{3})?$/.test(taxCode)}>Tiếp tục</Button>
      </form>
    </Panel>
  );
}

const STATES = {
  PENDING_REVIEW: [Clock, "bg-warning-soft text-warning", "Lộc đang duyệt hồ sơ", "Trang này tự cập nhật khi có kết quả."],
  CHANGES_REQUESTED: [PenLine, "bg-warning-soft text-warning", "Hồ sơ cần bổ sung", "Sửa lại theo ghi chú bên dưới rồi gửi lại."],
  REJECTED: [CircleX, "bg-negative-soft text-negative", "Hồ sơ không được duyệt", "Cửa hàng này không mở được cổng thanh toán."],
} as const;

function ReviewStep({ shop, owner, onEdit }: { shop: Shop; owner: boolean; onEdit: (step: 0 | 1) => void }) {
  const { busy, error, run } = useAction();
  if (shop.status === "ACTIVE" || shop.status === "SUSPENDED") return null;
  const [Icon, color, title, text] = STATES[shop.status];
  const account = shop.payoutAccount;
  return (
    <Panel>
      <div role="status" className="mb-4 flex items-center gap-4">
        <span className={`grid size-14 shrink-0 place-items-center rounded-full ${color}`}><Icon size={26} aria-hidden /></span>
        <div><h2 className="text-h3 font-semibold">{title}</h2><p className="text-sm text-ink-2">{text}</p></div>
      </div>
      {shop.reviewNote && <Notice tone="warning">{shop.reviewNote}</Notice>}
      <Facts items={[
        ["Cửa hàng", shop.name],
        ["Người đại diện", shop.representative ?? "Chưa có"],
        ["Mã số thuế", shop.taxCode ?? "Chưa có"],
        ["Tài khoản nhận tiền", account ? `${bankName(account.bank)} · ${account.accountNo}` : "Chưa có"],
      ]} />
      {owner && shop.status !== "REJECTED" && (
        <div className="mt-4 space-y-4">
          {shop.status === "PENDING_REVIEW" && <Notice>Bản thử không có nhân viên trực, nên bạn tự bấm duyệt để dùng tiếp.</Notice>}
          <Problem error={error} />
          <div className="flex flex-wrap gap-3">
            {shop.status === "PENDING_REVIEW" && (
              <Button busy={busy} onClick={() => run(async () => {
                await bank(`/demo/merchants/${shop.id}/approval`, { method: "POST" });
                await reloadAll();
              })}>Duyệt ngay (bản thử)</Button>
            )}
            <Button variant="outline" onClick={() => onEdit(0)}>Sửa thông tin</Button>
            <Button variant="outline" onClick={() => onEdit(1)}>Đổi tài khoản nhận tiền</Button>
          </div>
        </div>
      )}
      {owner && shop.status === "REJECTED" && <ButtonLink href="/shop/new" className="mt-4">Nộp hồ sơ mới</ButtonLink>}
    </Panel>
  );
}
