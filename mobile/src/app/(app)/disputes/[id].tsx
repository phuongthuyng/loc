import { useLocalSearchParams } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Badge, Card, Facts, Notice, Pending, Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { DISPUTE_REASONS, DISPUTE_STATUS } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Dispute, Transfer } from "@/lib/types";
import { colors, radius } from "@/theme";

const AUTHORS = { CUSTOMER: "Bạn", STAFF: "Nhân viên Lộc", SYSTEM: "Lộc" };

export default function DisputeThread() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: dispute, error, mutate } = useBank<Dispute>(`/disputes/${encodeURIComponent(id)}`, { refreshInterval: 15_000 });
  const { data: transfer } = useBank<Transfer>(dispute ? `/transfers/${dispute.transferId}` : null);
  const [text, setText] = useState("");
  const action = useAction();
  if (!dispute) return <Screen title="Tra soát"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  const answerable = dispute.status === "EVIDENCE_REQUIRED" || dispute.status === "RESOLVED";
  const post = (path: string, body?: unknown) => action.run(async () => {
    await bank(`/disputes/${dispute.id}/${path}`, { method: "POST", body });
    setText("");
    await reloadAll();
  });
  return (
    <Screen title="Tra soát" refreshable>
      <Card title={DISPUTE_REASONS[dispute.reason]} action={<Badge tone={dispute.status === "CLOSED" ? "neutral" : "warning"}>{DISPUTE_STATUS[dispute.status]}</Badge>}>
        <Facts items={[
          !!transfer && ["Người nhận", transfer.toName], !!transfer && ["Số tiền", vnd(toNumber(transfer.money))], ["Ngày gửi", dateTime(dispute.createdAt)],
          !!dispute.outcome && ["Kết quả", dispute.outcome === "REVERSED" ? "Đã hoàn tiền" : "Không hoàn tiền"], !!dispute.dueAt && ["Bạn trả lời trước", dateTime(dispute.dueAt)],
        ]} />
      </Card>
      {dispute.messages?.filter((m) => m.text && m.author !== "SYSTEM").map((m, i) => (
        <View key={i} style={{ padding: 14, borderRadius: radius.lg, gap: 4, ...(m.author === "CUSTOMER" ? { marginLeft: 32, backgroundColor: colors.brandSoft } : { marginRight: 32, backgroundColor: colors.surface }) }}>
          <T size="caption" color="ink3">{AUTHORS[m.author]} · {dateTime(m.createdAt)}</T><T>{m.text}</T>
        </View>
      ))}
      {dispute.status === "OPEN" && <Notice>Lộc đã nhận yêu cầu và sẽ trả lời tại đây.</Notice>}
      <Problem error={action.error} />
      {answerable && (
        <Card style={{ gap: 12 }}>
          <Field label={dispute.status === "RESOLVED" ? "Chưa đồng ý? Nói thêm để Lộc xem lại" : "Bổ sung thông tin"} multiline maxLength={1000} value={text} onChangeText={setText} />
          <Button busy={action.busy} disabled={!text.trim()} onPress={() => post("messages", { text: text.trim() })}>Gửi</Button>
          {dispute.status === "RESOLVED" && <Button variant="outline" disabled={action.busy} onPress={() => post("acceptance")}>Đồng ý với kết quả</Button>}
        </Card>
      )}
    </Screen>
  );
}
