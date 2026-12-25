import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { CircleHelp, Clock, ShieldCheck, User, type LucideIcon } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Choice, Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll } from "@/lib/api";
import { DISPUTE_REASONS } from "@/lib/labels";
import type { Dispute } from "@/lib/types";

const ICONS: Record<Dispute["reason"], LucideIcon> = { WRONG_RECEIVER: User, NOT_ME: ShieldCheck, NOT_RECEIVED: Clock, OTHER: CircleHelp };

export default function NewDispute() {
  const router = useRouter();
  const { transferId } = useLocalSearchParams<{ transferId: string }>();
  const [reason, setReason] = useState<Dispute["reason"]>("WRONG_RECEIVER");
  const [text, setText] = useState("");
  const { busy, error, run } = useAction();
  return (
    <Screen title="Gửi tra soát" footer={
      <Button busy={busy} disabled={!text.trim()} onPress={() => run(async () => {
        const dispute = await bank<Dispute>("/disputes", { method: "POST", body: { transferId, reason, text: text.trim() } });
        await reloadAll();
        router.replace(`/disputes/${dispute.id}`);
      })}>Gửi tra soát</Button>
    }>
      <View role="radiogroup" aria-label="Lý do" style={{ gap: 8 }}>
        {(Object.keys(DISPUTE_REASONS) as Dispute["reason"][]).map((key) => <Choice key={key} Icon={ICONS[key]} title={DISPUTE_REASONS[key]} checked={reason === key} onPress={() => setReason(key)} />)}
      </View>
      <Field label="Kể lại chuyện đã xảy ra" multiline maxLength={1000} value={text} onChangeText={setText} />
      <Problem error={error} />
    </Screen>
  );
}
