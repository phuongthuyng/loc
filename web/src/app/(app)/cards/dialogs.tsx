"use client";

import { useEffect, useState } from "react";
import { AmountField, Button, Checkbox, Dialog, Facts, Notice, PinField, Problem, useAction } from "@/components/ui";
import { ApiError, bank, reloadAll } from "@/lib/api";
import { cardNumber } from "@/lib/format";
import { CHANNELS } from "@/lib/labels";
import { toNumber } from "@/lib/money";
import type { Card, CardSecrets, Channel } from "@/lib/types";

const SHOWN_FOR_SECONDS = 60;

export function SecretsDialog({ secrets, onClose }: { secrets: CardSecrets; onClose: () => void }) {
  const [left, setLeft] = useState(SHOWN_FOR_SECONDS);
  useEffect(() => {
    const timer = setInterval(() => setLeft((seconds) => seconds - 1), 1000);
    return () => clearInterval(timer);
  }, []);
  useEffect(() => {
    if (left <= 0) onClose();
  }, [left, onClose]);
  return (
    <Dialog title="Thông tin thẻ" onClose={onClose}>
      <Facts items={[["Số thẻ", cardNumber(secrets.number)], ["Hết hạn", secrets.expiry], ["Mã bảo mật", secrets.securityCode], ["Tên trên thẻ", secrets.holderName]]} />
      <p className="mt-4 text-caption text-ink-3">Tự ẩn sau {left} giây.</p>
    </Dialog>
  );
}

export function RulesDialog({ card, onClose }: { card: Card; onClose: () => void }) {
  const channels = Object.keys(CHANNELS) as Channel[];
  const [rules, setRules] = useState(() => Object.fromEntries(
    channels.map((c) => [c, { enabled: card.rules[c].enabled, dailyLimit: toNumber(card.rules[c].dailyLimit) }]),
  ) as Record<Channel, { enabled: boolean; dailyLimit: number }>);
  const [needsPin, setNeedsPin] = useState(false);
  const [pin, setPin] = useState("");
  const { busy, error, run } = useAction();

  // The backend decides which changes make a card looser, so the PIN is asked for only after it said so.
  const save = async () => {
    try {
      await bank(`/cards/${card.id}/rules`, { method: "PUT", body: { rules, ...(needsPin && { pin }) } });
    } catch (reason) {
      setPin("");
      if (reason instanceof ApiError && reason.code === "pin_required" && !needsPin) return setNeedsPin(true);
      throw reason;
    }
    await reloadAll();
    onClose();
  };

  return (
    <Dialog title="Hạn mức mỗi ngày" onClose={onClose}>
      <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); void run(save); }}>
        {channels.map((channel) => (
          <fieldset key={channel} className="border-b border-subtle pb-2">
            <Checkbox label={CHANNELS[channel]} checked={rules[channel].enabled} onChange={(enabled) => setRules({ ...rules, [channel]: { ...rules[channel], enabled } })} />
            {rules[channel].enabled && (
              <AmountField label="Tối đa mỗi ngày" value={rules[channel].dailyLimit} onChange={(dailyLimit) => setRules({ ...rules, [channel]: { ...rules[channel], dailyLimit } })} />
            )}
          </fieldset>
        ))}
        {needsPin && <><Notice>Thẻ sẽ tiêu được nhiều hơn trước, nên cần mã PIN của tài khoản.</Notice><PinField value={pin} onChange={setPin} autoFocus /></>}
        <Problem error={error} />
        <Button type="submit" className="w-full" busy={busy} disabled={needsPin && pin.length !== 6}>Lưu hạn mức</Button>
      </form>
    </Dialog>
  );
}

export function CardPinDialog({ card, onClose }: { card: Card; onClose: () => void }) {
  const [pin, setPin] = useState("");
  const [cardPin, setCardPin] = useState("");
  const { busy, error, run } = useAction();
  return (
    <Dialog title={card.hasPin ? "Đổi PIN thẻ" : "Đặt PIN thẻ"} onClose={onClose}>
      <form className="space-y-4" onSubmit={(e) => {
        e.preventDefault();
        void run(async () => {
          await bank(`/cards/${card.id}/pin`, { method: "PUT", body: { pin, cardPin } });
          await reloadAll();
          onClose();
        });
      }}>
        <p className="text-sm text-ink-2">PIN thẻ dùng khi rút tiền và quẹt thẻ. Nên khác mã PIN của tài khoản.</p>
        <PinField label="PIN thẻ mới, 6 số" value={cardPin} onChange={setCardPin} autoFocus />
        <PinField label="Mã PIN tài khoản" value={pin} onChange={setPin} />
        <Problem error={error} />
        <Button type="submit" className="w-full" busy={busy} disabled={pin.length !== 6 || cardPin.length !== 6}>Lưu PIN thẻ</Button>
      </form>
    </Dialog>
  );
}
