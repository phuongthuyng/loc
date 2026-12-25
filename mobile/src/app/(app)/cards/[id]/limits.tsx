import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { AmountField } from "@/components/field";
import { PinSheet } from "@/components/pin";
import { Screen, useBack } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Pending, Problem, Switch } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useCard } from "@/hooks/use-card";
import { ApiError, bank, reloadAll } from "@/lib/api";
import { CHANNELS } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Card as BankCard, Channel } from "@/lib/types";

const HIGHEST = 100_000_000;
const channels = Object.keys(CHANNELS) as Channel[];

export default function Limits() {
  const { card, error, retry } = useCard();
  return card ? <Form card={card} /> : <Screen title="Hạn mức mỗi ngày"><Card><Pending error={error} retry={retry} /></Card></Screen>;
}

function Form({ card }: { card: BankCard }) {
  const back = useBack();
  const { busy, error, run } = useAction();
  const [asking, setAsking] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  const [rules, setRules] = useState(() => Object.fromEntries(channels.map((c) => [c, { enabled: card.rules[c].enabled, dailyLimit: toNumber(card.rules[c].dailyLimit) }])) as Record<Channel, { enabled: boolean; dailyLimit: number }>);

  const save = async (pin?: string) => {
    await bank(`/cards/${card.id}/rules`, { method: "PUT", body: { rules, pin } });
    await reloadAll();
    setAsking(false);
    back();
  };
  // The backend decides which changes make a card looser, so the PIN is asked for only after it said so.
  const press = () => run(async () => {
    setFailure(null);
    try {
      await save();
    } catch (reason) {
      if (!(reason instanceof ApiError && reason.code === "pin_required")) throw reason;
      setAsking(true);
    }
  });
  return (
    <Screen title="Hạn mức mỗi ngày" footer={<><Problem error={error ?? failure} /><Button busy={busy} disabled={channels.some((c) => rules[c].enabled && rules[c].dailyLimit > HIGHEST)} onPress={press}>Lưu hạn mức</Button></>}>
      {channels.map((channel) => (
        <Card key={channel} style={{ gap: 12 }}>
          <View style={{ flexDirection: "row", alignItems: "center", gap: 12 }}>
            <T weight="semibold" style={{ flex: 1 }}>{CHANNELS[channel]}</T>
            <Switch label={CHANNELS[channel]} value={rules[channel].enabled} onChange={(enabled) => setRules({ ...rules, [channel]: { ...rules[channel], enabled } })} />
          </View>
          {rules[channel].enabled && <AmountField label="Tối đa mỗi ngày" aria-label={`Hạn mức: ${CHANNELS[channel]}`} value={rules[channel].dailyLimit} problem={rules[channel].dailyLimit > HIGHEST && `Tối đa ${vnd(HIGHEST)}`} onChange={(dailyLimit) => setRules({ ...rules, [channel]: { ...rules[channel], dailyLimit } })} />}
        </Card>
      ))}
      <T size="caption" color="ink3" center>Giảm hạn mức có hiệu lực ngay. Tăng hạn mức cần mã PIN.</T>
      {asking && <PinSheet title="Tăng hạn mức" text="Thẻ sẽ tiêu được nhiều hơn trước, nên cần mã PIN của tài khoản." onPin={save} onClose={() => setAsking(false)} onFail={setFailure} />}
    </Screen>
  );
}
