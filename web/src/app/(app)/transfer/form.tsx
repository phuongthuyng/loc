"use client";

import { ChevronRight, Lock } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { columns, PageTitle, stack } from "@/components/shell";
import { AmountField, Avatar, Button, Empty, Facts, Field, Loading, Notice, Panel, PinDialog, Select } from "@/components/ui";
import { useBank } from "@/lib/api";
import { errorText } from "@/lib/errors";
import { initials, maskAccount } from "@/lib/format";
import { BANKS, bankName } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import { recentRecipients } from "@/lib/statement";
import type { Transfer } from "@/lib/types";
import { useMoneyRequest } from "@/lib/use-money-request";
import { useAccount, useTransfers } from "@/lib/use-statement";

type Recipient = { bank: string; accountNo: string; name: string };

export function TransferForm({ repeatId }: { repeatId?: string }) {
  const router = useRouter();
  const send = useMoneyRequest();
  const { data: account } = useAccount();
  const { data: transfers } = useTransfers();
  const [typed, setTyped] = useState<Recipient | null>(null);
  const [amount, setAmount] = useState(0);
  const [note, setNote] = useState("");
  const [asking, setAsking] = useState(false);

  const repeated = transfers?.find((t) => t.id === repeatId);
  const recipient = typed ?? (repeated ? toRecipient(repeated) : { bank: "LOC", accountNo: "", name: "" });
  const change = (part: Partial<Recipient>) => setTyped({ ...recipient, ...part });
  const inside = recipient.bank === "LOC";
  const complete = inside ? /^0\d{9}$/.test(recipient.accountNo) : /^\d{6,19}$/.test(recipient.accountNo);
  const { data: owner, error: ownerError, isLoading } = useBank<{ ownerName: string }>(
    inside && complete ? `/accounts/${recipient.accountNo}/owner` : null, { shouldRetryOnError: false });
  const name = inside ? (owner?.ownerName ?? "") : recipient.name.trim();
  const own = inside && recipient.accountNo === account?.accountNo;

  const available = toNumber(account?.availableBalance);
  const short = !!account && amount > available;
  const ready = complete && !!name && !own && amount > 0 && !short && !!account;
  const others = recentRecipients(transfers ?? [], 5);

  return (
    <>
      <PageTitle>Chuyển tiền</PageTitle>
      <div className={columns}>
        <Panel title="Chuyển tới">
          <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); if (ready) setAsking(true); }}>
            <div className="grid gap-4 sm:grid-cols-2">
              <Select label="Ngân hàng" value={recipient.bank} onChange={(bank) => change({ bank, name: "" })} options={Object.entries(BANKS)} />
              <Field
                label="Số tài khoản" inputMode="numeric" autoComplete="off" maxLength={19} value={recipient.accountNo}
                placeholder={inside ? "Số điện thoại người nhận" : ""}
                onChange={(e) => change({ accountNo: e.target.value.replace(/\D/g, "") })}
              />
            </div>
            <div aria-live="polite">
              {inside && complete && (own ? <Notice tone="warning">Đây là tài khoản của chính bạn.</Notice>
                : ownerError ? <Notice tone="negative">{errorText(ownerError)}</Notice>
                : isLoading ? <Loading rows={1} />
                : name && (
                  <div className="flex items-center gap-3">
                    <Avatar text={initials(name)} tone="accent" />
                    <div><p className="text-sm font-semibold">{name}</p><p className="text-caption text-ink-3">Lộc · {recipient.accountNo}</p></div>
                  </div>
                ))}
            </div>
            {!inside && (
              <Field label="Tên người nhận" autoComplete="off" maxLength={100} value={recipient.name} onChange={(e) => change({ name: e.target.value })} hint="Kiểm tra kỹ: Lộc không tra được tên ở ngân hàng khác." />
            )}
            <AmountField value={amount} onChange={setAmount} />
            <Field label="Nội dung" autoComplete="off" maxLength={140} value={note} onChange={(e) => setNote(e.target.value)} placeholder="Không bắt buộc" />
            <Facts items={[
              ["Nguồn tiền", "Tài khoản Lộc"],
              ["Dùng được", account ? vnd(available) : "…"],
              ["Phí", "Miễn phí"],
              ["Còn lại sau khi chuyển", !account ? "…" : short ? <span className="text-negative">Không đủ số dư</span> : vnd(available - amount)],
            ]} />
            <Button type="submit" className="w-full" disabled={!ready}>Tiếp tục</Button>
          </form>
        </Panel>
        <div className={stack}>
          <Panel title="Người nhận gần đây">
            {!transfers ? <Loading rows={2} /> : !others.length ? <Empty>Chưa chuyển tiền cho ai.</Empty> : (
              <ul>
                {others.map((t) => (
                  <li key={t.id}>
                    <button type="button" onClick={() => setTyped(toRecipient(t))} className="-mx-2 flex w-[calc(100%+16px)] items-center gap-3 rounded-md px-2 py-2.5 text-left hover:bg-page">
                      <Avatar text={initials(t.toName)} />
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-sm font-semibold">{t.toName}</span>
                        <span className="block text-caption text-ink-3">{bankName(t.toBank)} · {maskAccount(t.toAccountNo)}</span>
                      </span>
                      <ChevronRight size={20} aria-hidden className="text-ink-3" />
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </Panel>
          <Notice icon={<Lock size={18} aria-hidden />}>Lệnh chỉ chạy khi bạn nhập mã PIN. Lộc không bao giờ hỏi PIN qua điện thoại hay tin nhắn.</Notice>
        </div>
      </div>
      {asking && (
        <PinDialog
          title="Xác nhận chuyển tiền" action={`Chuyển ${vnd(amount)}`} onClose={() => setAsking(false)}
          text={<Facts items={[["Người nhận", name], ["Tới", `${bankName(recipient.bank)} · ${recipient.accountNo}`], ["Số tiền", vnd(amount)], !!note.trim() && ["Nội dung", note.trim()]]} />}
          onSubmit={async (pin) => {
            const transfer = await send<Transfer>("/transfers", {
              toBank: recipient.bank, toAccountNo: recipient.accountNo, toName: name, amount, note: note.trim() || null, pin,
            });
            router.push(`/transfer/${transfer.id}`);
          }}
        />
      )}
    </>
  );
}

const toRecipient = (t: Transfer): Recipient => ({ bank: t.toBank, accountNo: t.toAccountNo, name: t.toName });
