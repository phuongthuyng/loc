import { View } from "react-native";
import { Button } from "@/components/button";
import { Bell, Clock } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Facts, Notice, Problem, Tile } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { dateTime, sameDay, timeOf } from "@/lib/format";
import { CHECK_REASON } from "@/lib/labels";
import type { IdentityCheck } from "@/lib/types";

/** @param onDemo approves the check at once, because nobody looks at the photos while the product is being tried */
export function CheckInReview({ check, onClose, onDemo }: { check: IdentityCheck; onClose: () => void; onDemo: () => Promise<unknown> }) {
  const { busy, error, run } = useAction();
  const by = check.answerBy!;
  return (
    <Screen onBack={null} footer={
      <>
        <Button onPress={onClose}>Đã hiểu</Button>
        <Button variant="outline" busy={busy} onPress={() => run(onDemo)}>Duyệt ngay (bản thử)</Button>
      </>
    }>
      <View style={{ alignItems: "center", gap: 12, paddingTop: 16, paddingBottom: 8 }}>
        <Tile Icon={Clock} tone="warning" size={72} round />
        <T size="h2" weight="semibold" role="heading" center>Lộc cần xem lại hồ sơ của bạn</T>
      </View>
      <Card><Facts items={[["Lý do", check.reason ? CHECK_REASON[check.reason] : "Hồ sơ mới"], ["Trả lời trước", sameDay(by) ? `${timeOf(by)} hôm nay` : dateTime(by)], ["Mã hồ sơ", check.reference]]} /></Card>
      <Notice Icon={Bell}>Bạn đóng app được. Lộc sẽ nhắn khi có kết quả.</Notice>
      <Problem error={error} />
    </Screen>
  );
}
