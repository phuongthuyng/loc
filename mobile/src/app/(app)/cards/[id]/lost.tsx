import { useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { Confirm } from "@/components/confirm";
import { CreditCard, Trash2 } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Choice, Notice, Pending } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useCard } from "@/hooks/use-card";
import { bank, reloadAll } from "@/lib/api";

export default function Lost() {
  const router = useRouter();
  const { card, error, retry } = useCard();
  const [replace, setReplace] = useState(true);
  const [asking, setAsking] = useState(false);
  const { busy, error: failure, run } = useAction();
  if (!card) return <Screen title="Khoá thẻ"><Card><Pending error={error} retry={retry} /></Card></Screen>;
  const end = (path: string, method: "PUT" | "POST" | "DELETE") => run(async () => {
    await bank(`/cards/${card.id}${path}`, { method });
    setAsking(false);
    await reloadAll();
    router.dismissTo("/cards");
  });
  return (
    <Screen title="Khoá thẻ" footer={
      <>
        <Button variant="danger" onPress={() => setAsking(true)}>Khoá thẻ vĩnh viễn</Button>
        {card.status === "ACTIVE" && <Button variant="outline" busy={busy} onPress={() => end("/freeze", "PUT")}>Chỉ đóng băng tạm</Button>}
      </>
    }>
      <T color="ink2" style={{ paddingHorizontal: 8 }}>Thẻ •••• {card.last4}</T>
      <View role="radiogroup" style={{ gap: 8 }}>
        <Choice Icon={CreditCard} title="Mất thẻ, cần thẻ mới" text="Có ngay thẻ với số khác, giữ nguyên hạn mức" checked={replace} onPress={() => setReplace(true)} />
        <Choice Icon={Trash2} title="Không dùng nữa" text="Huỷ thẻ, không làm thẻ mới" checked={!replace} onPress={() => setReplace(false)} />
      </View>
      <Notice tone="warning">Thẻ đã khoá vĩnh viễn thì không mở lại được. Nơi nào đang lưu thẻ này sẽ không trừ tiền được nữa.</Notice>
      {asking && (
        <Confirm title={replace ? "Báo mất thẻ?" : "Huỷ thẻ?"} action={replace ? "Khoá và làm thẻ mới" : "Huỷ thẻ"} busy={busy} error={failure} onClose={() => setAsking(false)} onConfirm={() => (replace ? end("/replacement", "POST") : end("", "DELETE"))}>
          Thẻ •••• {card.last4} sẽ khoá vĩnh viễn.
        </Confirm>
      )}
    </Screen>
  );
}
