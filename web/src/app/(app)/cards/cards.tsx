"use client";

import { useState } from "react";
import { Leaves, Logo } from "@/components/brand";
import { columns, PageTitle, stack } from "@/components/shell";
import { Badge, Button, Chips, Dialog, Empty, linkClass, Loading, Panel, PinDialog, Problem, useAction } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import { shortTime } from "@/lib/format";
import { CHANNELS, type Tone } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Card, CardChange, CardPayment, CardSecrets, Channel } from "@/lib/types";
import { useMoneyRequest } from "@/lib/use-money-request";
import { CardPinDialog, RulesDialog, SecretsDialog } from "./dialogs";

const STATUS: Record<Card["status"], [string, Tone]> = {
  ACTIVE: ["Đang hoạt động", "positive"], FROZEN: ["Đang đóng băng", "warning"], CANCELLED: ["Đã huỷ", "neutral"],
};

type Open = "new" | "secrets" | "rules" | "pin" | "replace" | "cancel" | null;

export function Cards() {
  const { data: cards, error } = useBank<Card[]>("/cards");
  const [chosen, setChosen] = useState("");
  const [open, setOpen] = useState<Open>(null);
  const [secrets, setSecrets] = useState<CardSecrets | null>(null);
  const action = useAction();
  const send = useMoneyRequest();
  const usable = cards?.filter((c) => c.status !== "CANCELLED") ?? [];
  const card = usable.find((c) => c.id === chosen) ?? usable[0];
  const close = () => setOpen(null);

  const change = (path: string, method: "PUT" | "DELETE" | "POST") => action.run(async () => {
    const result = await bank<Card>(`/cards/${card!.id}${path}`, { method });
    await reloadAll();
    if (path === "/replacement") setChosen(result.id);
    close();
  });

  return (
    <>
      <PageTitle action={usable.length > 0 && <Button variant="outline" onClick={() => setOpen("new")}>Mở thẻ mới</Button>}>Thẻ</PageTitle>
      <Problem error={error} />
      {!cards && !error && <Loading />}
      {cards && !card && (
        <Panel className="mx-auto max-w-[560px] text-center">
          <CardFace className="mx-auto mb-6" />
          <h2 className="text-h3 font-semibold">Mở thẻ ảo đầu tiên</h2>
          <p className="mt-1 mb-6 text-sm text-ink-2">Miễn phí, có ngay, dùng để trả trên mạng, ở cửa hàng và rút tiền. Bạn tự đặt hạn mức cho từng nơi.</p>
          <Button onClick={() => setOpen("new")}>Mở thẻ</Button>
        </Panel>
      )}
      {card && (
        <div className={columns}>
          <div className={stack}>
            <Panel title="Thẻ ghi nợ Lộc" action={<Badge tone={STATUS[card.status][1]}>{STATUS[card.status][0]}</Badge>}>
              {usable.length > 1 && <div className="mb-4"><Chips label="Chọn thẻ" value={card.id} onChange={setChosen} options={usable.map((c) => [c.id, `•••• ${c.last4}`] as const)} /></div>}
              <CardFace card={card} />
              <div className="mt-4 flex flex-wrap gap-3">
                {card.status === "ACTIVE"
                  ? <Button variant="danger" busy={action.busy} onClick={() => change("/freeze", "PUT")}>Đóng băng thẻ</Button>
                  : <Button busy={action.busy} onClick={() => change("/freeze", "DELETE")}>Mở băng thẻ</Button>}
                <Button variant="outline" onClick={() => setOpen("secrets")}>Xem số thẻ</Button>
                <Button variant="outline" onClick={() => setOpen("pin")}>{card.hasPin ? "Đổi PIN thẻ" : "Đặt PIN thẻ"}</Button>
              </div>
              <div className="mt-3"><Problem error={open ? null : action.error} /></div>
            </Panel>
            <Payments cardId={card.id} />
            <Changes cardId={card.id} />
          </div>
          <div className={stack}>
            <Panel title="Hạn mức mỗi ngày" action={<button type="button" className={linkClass} onClick={() => setOpen("rules")}>Thay đổi</button>}>
              <ul>
                {(Object.keys(CHANNELS) as Channel[]).map((channel) => (
                  <li key={channel} className="flex justify-between gap-4 border-b border-subtle py-3 text-sm last:border-0">
                    <span className="text-ink-2">{CHANNELS[channel]}</span>
                    <span className="font-semibold">{card.rules[channel].enabled ? vnd(toNumber(card.rules[channel].dailyLimit)) : "Đang tắt"}</span>
                  </li>
                ))}
              </ul>
            </Panel>
            <Panel title="Mất thẻ hoặc không dùng nữa">
              <p className="mb-4 text-sm text-ink-2">Báo mất thì thẻ cũ khoá vĩnh viễn và có ngay thẻ mới với số khác, giữ nguyên hạn mức.</p>
              <div className="grid gap-3">
                <Button variant="outline" onClick={() => setOpen("replace")}>Báo mất, làm thẻ mới</Button>
                <Button variant="outline" onClick={() => setOpen("cancel")}>Huỷ thẻ</Button>
              </div>
            </Panel>
          </div>
        </div>
      )}

      {open === "new" && (
        <PinDialog title="Mở thẻ ảo" action="Mở thẻ" text="Thẻ gắn với tài khoản Lộc và dùng được ngay." onClose={close}
          onSubmit={async (pin) => { setChosen((await send<Card>("/cards", { pin })).id); close(); }} />
      )}
      {card && open === "secrets" && (
        <PinDialog title="Xem số thẻ" action="Xem" text="Đừng để người khác nhìn thấy màn hình của bạn." onClose={close}
          onSubmit={async (pin) => { setSecrets(await bank<CardSecrets>(`/cards/${card.id}/secrets`, { method: "POST", body: { pin } })); close(); void reloadAll(); }} />
      )}
      {secrets && <SecretsDialog secrets={secrets} onClose={() => setSecrets(null)} />}
      {card && open === "rules" && <RulesDialog card={card} onClose={close} />}
      {card && open === "pin" && <CardPinDialog card={card} onClose={close} />}
      {card && open === "replace" && <Confirm title="Báo mất thẻ?" text={`Thẻ •••• ${card.last4} sẽ khoá vĩnh viễn.`} action="Khoá và làm thẻ mới" state={action} onConfirm={() => change("/replacement", "POST")} onClose={close} />}
      {card && open === "cancel" && <Confirm title="Huỷ thẻ?" text={`Thẻ •••• ${card.last4} sẽ khoá vĩnh viễn, không mở lại được.`} action="Huỷ thẻ" state={action} onConfirm={() => change("", "DELETE")} onClose={close} />}
    </>
  );
}

function CardFace({ card, className = "" }: { card?: Card; className?: string }) {
  return (
    <div className={`relative flex aspect-[1.6] w-full max-w-[342px] flex-col justify-between overflow-hidden rounded-xl bg-brand p-5 text-left text-white sm:p-6 ${card?.status === "FROZEN" ? "opacity-60" : ""} ${className}`}>
      <Leaves className="-top-4 right-[-36px] h-[290px]" />
      <div className="relative flex items-start justify-between"><Logo onBrand /><span className="text-caption text-on-brand-muted">Ghi nợ</span></div>
      <div className="relative">
        <p className="font-semibold tracking-wide">•••• •••• •••• {card?.last4 ?? "••••"}</p>
        <p className="flex gap-6 text-caption text-on-brand-muted"><span className="truncate">{card?.holderName ?? "TÊN CỦA BẠN"}</span><span>{card?.expiry}</span></p>
      </div>
    </div>
  );
}

function Confirm({ title, text, action, state, onConfirm, onClose }: { title: string; text: string; action: string; state: { busy: boolean; error: unknown }; onConfirm: () => void; onClose: () => void }) {
  return (
    <Dialog title={title} onClose={onClose}>
      <p className="mb-6 text-sm text-ink-2">{text}</p>
      <Problem error={state.error} />
      <Button variant="danger" className="mt-3 w-full" busy={state.busy} onClick={onConfirm}>{action}</Button>
    </Dialog>
  );
}

const PAYMENT_STATUS: Record<CardPayment["status"], [string, Tone]> = {
  AUTHORIZED: ["Đang giữ tiền", "warning"], CAPTURED: ["Đã trả", "positive"], RELEASED: ["Đã trả lại tiền giữ", "neutral"], DECLINED: ["Bị từ chối", "negative"],
};

const DECLINED: Record<string, string> = {
  CARD_NOT_ACTIVE: "Thẻ đang khoá", CARD_EXPIRED: "Thẻ hết hạn", WRONG_DETAILS: "Sai thông tin thẻ", WRONG_PIN: "Sai PIN thẻ",
  CHANNEL_OFF: "Bạn đã tắt cách trả này", OVER_DAILY_LIMIT: "Vượt hạn mức ngày", INSUFFICIENT_FUNDS: "Không đủ số dư",
};

function Payments({ cardId }: { cardId: string }) {
  const { data } = useBank<CardPayment[]>(`/cards/${cardId}/payments`);
  return (
    <Panel title="Giao dịch bằng thẻ">
      {!data ? <Loading /> : !data.length ? <Empty>Thẻ này chưa có giao dịch.</Empty> : (
        <ul>
          {data.map((p) => (
            <li key={p.id} className="flex items-center justify-between gap-4 border-b border-subtle py-3 text-sm last:border-0">
              <span className="min-w-0">
                <span className="block font-semibold break-words">{p.merchantName}</span>
                <span className="text-caption text-ink-3">{shortTime(p.createdAt)} · {CHANNELS[p.channel]}{p.declineReason && ` · ${DECLINED[p.declineReason] ?? "Không hợp lệ"}`}</span>
              </span>
              <span className="shrink-0 text-right">
                <span className="block tabular-nums">{vnd(toNumber(p.money))}</span>
                {toNumber(p.refunded) > 0 && <span className="block text-caption text-positive">Đã hoàn {vnd(toNumber(p.refunded))}</span>}
                <Badge tone={PAYMENT_STATUS[p.status][1]}>{PAYMENT_STATUS[p.status][0]}</Badge>
              </span>
            </li>
          ))}
        </ul>
      )}
    </Panel>
  );
}

const CHANGES: Record<string, string> = {
  OPENED: "Mở thẻ", FROZEN: "Đóng băng thẻ", UNFROZEN: "Mở băng thẻ", FROZEN_AFTER_WRONG_TRIES: "Lộc đóng băng vì nhập sai nhiều lần",
  REPORTED_LOST: "Báo mất thẻ", CANCELLED: "Huỷ thẻ", PIN_CHANGED: "Đổi PIN thẻ", NUMBER_SHOWN: "Xem số thẻ", RULE_CHANGED: "Đổi hạn mức",
};

/** Details of a changed limit look like "ONLINE: 5000000 -> off". */
function describe(change: CardChange) {
  const [, channel, before, after] = /^(\w+): (\w+) -> (\w+)$/.exec(change.detail ?? "") ?? [];
  if (!channel || !before || !after) return CHANGES[change.action] ?? change.action;
  const say = (value: string) => (value === "off" ? "tắt" : vnd(Number(value)));
  return `${CHANNELS[channel as Channel] ?? channel}: ${say(before)} thành ${say(after)}`;
}

function Changes({ cardId }: { cardId: string }) {
  const { data } = useBank<CardChange[]>(`/cards/${cardId}/changes`);
  return (
    <Panel title="Lần thay đổi gần đây">
      {!data ? <Loading /> : (
        <ul>
          {data.slice(0, 8).map((c, i) => (
            <li key={i} className="flex justify-between gap-4 border-b border-subtle py-3 text-sm last:border-0">
              <span className="font-semibold">{describe(c)}</span><span className="shrink-0 text-ink-2">{shortTime(c.createdAt)}</span>
            </li>
          ))}
        </ul>
      )}
    </Panel>
  );
}
