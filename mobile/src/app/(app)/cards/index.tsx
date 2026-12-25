import { useRouter } from "expo-router";
import { useEffect, useState } from "react";
import { AppState } from "react-native";
import { Button, TextButton } from "@/components/button";
import { CardFace } from "@/components/card-face";
import { HideFromScreenshots } from "@/components/hide-from-screenshots";
import { Eye, EyeOff, Lock, ReceiptText, SlidersHorizontal, Snowflake, TriangleAlert } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Badge, Card, Chips, Pending, Problem, Row, Switch, Tile } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { bank, reloadAll, useBank } from "@/lib/api";
import type { Card as BankCard, CardSecrets } from "@/lib/types";

const SHOWN_FOR_SECONDS = 30;

export default function Cards() {
  const router = useRouter();
  const send = useMoneyRequest();
  const { data: cards, error, mutate } = useBank<BankCard[]>("/cards");
  const [chosen, setChosen] = useState("");
  const [asking, setAsking] = useState<"new" | "secrets" | null>(null);
  const [failure, setFailure] = useState<unknown>(null);
  const [secrets, setSecrets] = useState<{ cardId: string; values: CardSecrets } | null>(null);
  const freeze = useAction();
  const usable = cards?.filter((c) => c.status !== "CANCELLED") ?? [];
  const card = usable.find((c) => c.id === chosen) ?? usable[0];
  const shown = secrets?.cardId === card?.id ? secrets?.values : null;
  const ask = (what: "new" | "secrets") => { setFailure(null); setAsking(what); };

  return (
    <Screen title="Thẻ" refreshable>
      {!cards && <Card><Pending error={error} retry={() => mutate()} /></Card>}
      {cards && !card && (
        <>
          <CardFace />
          <T size="h3" weight="semibold" center style={{ marginTop: 12 }}>Mở thẻ ảo đầu tiên</T>
          <T color="ink2" center>Miễn phí, có ngay, dùng để trả trên mạng, ở cửa hàng và rút tiền. Bạn tự đặt hạn mức cho từng nơi.</T>
          <Button onPress={() => ask("new")}>Mở thẻ</Button>
        </>
      )}
      <Problem error={failure} />
      {card && (
        <>
          {usable.length > 1 && <Chips value={card.id} onChange={setChosen} options={usable.map((c) => [c.id, `•••• ${c.last4}`] as const)} />}
          <CardFace card={card} secrets={shown} />
          {card.status === "FROZEN" && <Badge tone="warning">Đang đóng băng, không trả được ở đâu</Badge>}
          {shown && <Countdown onEnd={() => setSecrets(null)} />}
          <Card>
            <Row left={<Tile Icon={shown ? EyeOff : Eye} />} title={shown ? "Ẩn số thẻ" : "Xem số thẻ"} text="Để trả trên mạng" onPress={() => (shown ? setSecrets(null) : ask("secrets"))} />
            <Row left={<Tile Icon={Snowflake} />} title="Đóng băng thẻ" text="Tạm khoá, bật lại lúc nào cũng được" right={
              <Switch label="Đóng băng thẻ" value={card.status === "FROZEN"} disabled={freeze.busy} onChange={(on) => freeze.run(async () => {
                await bank(`/cards/${card.id}/freeze`, { method: on ? "PUT" : "DELETE" });
                await reloadAll();
              })} />
            } />
            <Problem error={freeze.error} />
            <Row left={<Tile Icon={SlidersHorizontal} />} title="Hạn mức mỗi ngày" text="Trên mạng, cửa hàng và ATM" onPress={() => router.push(`/cards/${card.id}/limits`)} />
            <Row left={<Tile Icon={Lock} />} title={card.hasPin ? "Đổi PIN thẻ" : "Đặt PIN thẻ"} text="Dùng khi quẹt thẻ và rút tiền" onPress={() => router.push(`/cards/${card.id}/pin`)} />
            <Row left={<Tile Icon={ReceiptText} />} title="Lịch sử thẻ" text="Giao dịch và các lần thay đổi" onPress={() => router.push(`/cards/${card.id}/history`)} />
            <Row left={<Tile Icon={TriangleAlert} tone="negative" />} title="Mất thẻ hoặc không dùng nữa" onPress={() => router.push(`/cards/${card.id}/lost`)} />
          </Card>
          <TextButton onPress={() => ask("new")}>Mở thêm thẻ</TextButton>
        </>
      )}
      {asking === "new" && (
        <PinSheet title="Mở thẻ ảo" text="Thẻ gắn với tài khoản Lộc và dùng được ngay." onClose={() => setAsking(null)} onFail={setFailure}
          onPin={async (pin) => { setChosen((await send<BankCard>("/cards", { pin })).id); setAsking(null); }} />
      )}
      {asking === "secrets" && card && (
        <PinSheet title="Xem số thẻ" text="Đừng để người khác nhìn thấy màn hình của bạn." onClose={() => setAsking(null)} onFail={setFailure}
          onPin={async (pin) => { setSecrets({ cardId: card.id, values: await bank<CardSecrets>(`/cards/${card.id}/secrets`, { method: "POST", body: { pin } }) }); setAsking(null); }} />
      )}
    </Screen>
  );
}

/** Hides the number after a while, and at once when the app leaves the screen, as the app switcher keeps a picture of it. */
function Countdown({ onEnd }: { onEnd: () => void }) {
  const [left, setLeft] = useState(SHOWN_FOR_SECONDS);
  useEffect(() => {
    const timer = setInterval(() => setLeft((seconds) => seconds - 1), 1000);
    const listener = AppState.addEventListener("change", (state) => { if (state !== "active") setLeft(0); });
    return () => { clearInterval(timer); listener.remove(); };
  }, []);
  useEffect(() => { if (left <= 0) onEnd(); }, [left, onEnd]);
  return <><HideFromScreenshots /><T size="caption" color="ink3" center>Tự ẩn sau {Math.max(left, 0)} giây</T></>;
}
