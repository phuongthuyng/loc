import { useLocalSearchParams } from "expo-router";
import { View } from "react-native";
import { ReceiptText } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Badge, Card, Empty, Pending, Row } from "@/components/ui";
import { useBank } from "@/lib/api";
import { shortTime } from "@/lib/format";
import { CHANNELS, type Tone } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { CardChange, CardPayment, Channel } from "@/lib/types";

const STATUS: Record<CardPayment["status"], [string, Tone]> = {
  AUTHORIZED: ["Đang giữ tiền", "warning"], CAPTURED: ["Đã trả", "positive"], RELEASED: ["Đã trả lại tiền giữ", "neutral"], DECLINED: ["Bị từ chối", "negative"],
};

const DECLINED: Record<string, string> = {
  CARD_NOT_ACTIVE: "Thẻ đang khoá", CARD_EXPIRED: "Thẻ hết hạn", WRONG_DETAILS: "Sai thông tin thẻ", WRONG_PIN: "Sai PIN thẻ",
  CHANNEL_OFF: "Bạn đã tắt cách trả này", OVER_DAILY_LIMIT: "Vượt hạn mức ngày", INSUFFICIENT_FUNDS: "Không đủ số dư",
};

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

export default function CardHistory() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const payments = useBank<CardPayment[]>(`/cards/${id}/payments`);
  const changes = useBank<CardChange[]>(`/cards/${id}/changes`);
  return (
    <Screen title="Lịch sử thẻ" refreshable>
      <Card title="Giao dịch bằng thẻ">
        {!payments.data ? <Pending error={payments.error} retry={() => payments.mutate()} /> : !payments.data.length ? <Empty Icon={ReceiptText} title="Thẻ này chưa có giao dịch" /> : payments.data.map((p) => (
          <Row key={p.id} title={p.merchantName} text={`${shortTime(p.createdAt)} · ${CHANNELS[p.channel]}${p.declineReason ? ` · ${DECLINED[p.declineReason] ?? "Không hợp lệ"}` : ""}`} right={
            <View style={{ alignItems: "flex-end", gap: 4 }}>
              <T weight="semibold">{vnd(toNumber(p.money))}</T>
              {toNumber(p.refunded) > 0 && <T size="caption" color="positive">Đã hoàn {vnd(toNumber(p.refunded))}</T>}
              <Badge tone={STATUS[p.status][1]}>{STATUS[p.status][0]}</Badge>
            </View>
          } />
        ))}
      </Card>
      <Card title="Lần thay đổi gần đây">
        {!changes.data ? <Pending error={changes.error} retry={() => changes.mutate()} /> : changes.data.slice(0, 10).map((c, i) => <Row key={i} title={describe(c)} text={shortTime(c.createdAt)} />)}
      </Card>
    </Screen>
  );
}
