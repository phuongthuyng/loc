"use client";

import { ChevronRight, Smartphone } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { columns, PageTitle, stack } from "@/components/shell";
import { AmountField, Avatar, Button, Empty, Facts, Field, linkClass, Loading, Notice, Panel, Problem, Select, useAction } from "@/components/ui";
import { bank, useBank } from "@/lib/api";
import { errorText } from "@/lib/errors";
import { initials, maskAccount } from "@/lib/format";
import { BANKS, bankName } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import { recentRecipients } from "@/lib/statement";
import type { Recipient as SavedRecipient, Transfer, WebOrder } from "@/lib/types";
import { useAccount, useTransfers } from "@/lib/use-statement";

type Recipient = { bank: string; accountNo: string; name: string };

export function TransferForm({ repeatId }: { repeatId?: string }) {
  const router = useRouter();
  const { busy, error, run } = useAction();
  const { data: account } = useAccount();
  const { data: transfers } = useTransfers();
  const { data: saved } = useBank<SavedRecipient[]>("/recipients");
  const [typed, setTyped] = useState<Recipient | null>(null);
  const [amount, setAmount] = useState(0);
  const [note, setNote] = useState("");

  const repeated = transfers?.find((t) => t.id === repeatId);
  const recipient = typed ?? (repeated ? toRecipient(repeated) : { bank: "LOC", accountNo: "", name: "" });
  const change = (part: Partial<Recipient>) => setTyped({ ...recipient, ...part });
  const inside = recipient.bank === "LOC";
  const complete = inside ? /^0\d{9}$/.test(recipient.accountNo) : /^\d{6,19}$/.test(recipient.accountNo);
  const { data: owner, error: ownerError, isLoading } = useBank<{ ownerName: string }>(
    complete ? `/banks/${recipient.bank}/accounts/${recipient.accountNo}` : null, { shouldRetryOnError: false });
  const name = owner?.ownerName ?? "";
  const own = inside && recipient.accountNo === account?.accountNo;

  const available = toNumber(account?.availableBalance);
  const short = !!account && amount > available;
  const ready = complete && !!name && !own && amount > 0 && !short && !!account;
  const others = recentRecipients(transfers ?? [], 5);

  const submit = () => run(async () => {
    const order = await bank<WebOrder>("/web-orders/transfers", {
      method: "POST", body: { toBank: recipient.bank, toAccountNo: recipient.accountNo, toName: name, amount, note: note.trim() || null },
    });
    router.push(`/transfer/approve/${order.id}`);
  });

  return (
    <>
      <PageTitle>Chuyển tiền</PageTitle>
      <div className={columns}>
        <Panel title="Chuyển tới">
          <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); if (ready) void submit(); }}>
            <div className="grid gap-4 sm:grid-cols-2">
              <Select label="Ngân hàng" value={recipient.bank} onChange={(bank) => change({ bank, name: "" })} options={Object.entries(BANKS)} />
              <Field
                label="Số tài khoản" inputMode="numeric" autoComplete="off" maxLength={19} value={recipient.accountNo}
                placeholder={inside ? "Số điện thoại người nhận" : ""}
                onChange={(e) => change({ accountNo: e.target.value.replace(/\D/g, "") })}
              />
            </div>
            <div aria-live="polite">
              {complete && (own ? <Notice tone="warning">Đây là tài khoản của chính bạn.</Notice>
                : ownerError ? <Notice tone="negative">{errorText(ownerError)}</Notice>
                : isLoading ? <Loading rows={1} />
                : name && (
                  <div className="flex items-center gap-3">
                    <Avatar text={initials(name)} tone="accent" />
                    <div><p className="text-sm font-semibold">{name}</p><p className="text-caption text-ink-3">{bankName(recipient.bank)} · {recipient.accountNo}</p></div>
                  </div>
                ))}
            </div>
            <AmountField value={amount} onChange={setAmount} />
            <Field label="Nội dung" autoComplete="off" maxLength={140} value={note} onChange={(e) => setNote(e.target.value)} placeholder="Không bắt buộc" />
            <Facts items={[
              ["Nguồn tiền", "Tài khoản Lộc"],
              ["Dùng được", account ? vnd(available) : "…"],
              ["Phí", "Miễn phí"],
              ["Còn lại sau khi chuyển", !account ? "…" : short ? <span className="text-negative">Không đủ số dư</span> : vnd(available - amount)],
            ]} />
            <Problem error={error} />
            <Button type="submit" className="w-full" busy={busy} disabled={!ready}>Gửi tới điện thoại để duyệt</Button>
          </form>
        </Panel>
        <div className={stack}>
          {!!saved?.length && (
            <Panel title="Người nhận đã lưu" action={<Link href="/recipients" className={linkClass}>Xem tất cả</Link>}>
              <ul>{saved.slice(0, 5).map((r) => <Pick key={r.id} bank={r.bank} accountNo={r.accountNo} name={r.nickname ?? r.name} onPick={() => setTyped(r)} />)}</ul>
            </Panel>
          )}
          <Panel title="Người nhận gần đây">
            {!transfers ? <Loading rows={2} /> : !others.length ? <Empty>Chưa chuyển tiền cho ai.</Empty> : (
              <ul>
                {others.map((t) => <Pick key={t.id} bank={t.toBank} accountNo={t.toAccountNo} name={t.toName} onPick={() => setTyped(toRecipient(t))} />)}
              </ul>
            )}
          </Panel>
          <Notice icon={<Smartphone size={18} aria-hidden />}>Lệnh lập trên web chỉ chạy khi bạn nhập mã PIN trên điện thoại.</Notice>
        </div>
      </div>
    </>
  );
}

const toRecipient = (t: Transfer): Recipient => ({ bank: t.toBank, accountNo: t.toAccountNo, name: t.toName });

const Pick = ({ bank: code, accountNo, name, onPick }: Recipient & { onPick: () => void }) => (
  <li>
    <button type="button" onClick={onPick} className="-mx-2 flex w-[calc(100%+16px)] items-center gap-3 rounded-md px-2 py-2.5 text-left hover:bg-page">
      <Avatar text={initials(name)} />
      <span className="min-w-0 flex-1">
        <span className="block truncate text-sm font-semibold">{name}</span>
        <span className="block text-caption text-ink-3">{bankName(code)} · {maskAccount(accountNo)}</span>
      </span>
      <ChevronRight size={20} aria-hidden className="text-ink-3" />
    </button>
  </li>
);
