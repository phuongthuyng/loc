import { useRouter } from "expo-router";
import { MessageSquare } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Badge, Card, Empty, Pending, Row } from "@/components/ui";
import { useBank } from "@/lib/api";
import { shortTime } from "@/lib/format";
import { DISPUTE_REASONS, DISPUTE_STATUS } from "@/lib/labels";
import type { Dispute } from "@/lib/types";

export default function Disputes() {
  const router = useRouter();
  const { data: disputes, error, mutate } = useBank<Dispute[]>("/disputes");
  return (
    <Screen title="Yêu cầu tra soát" refreshable>
      <Card>
        {!disputes ? <Pending error={error} retry={() => mutate()} /> : !disputes.length
          ? <Empty Icon={MessageSquare} title="Chưa có yêu cầu nào">Khi một lệnh chuyển tiền có vấn đề, mở lệnh đó và chọn gửi tra soát.</Empty>
          : disputes.map((d) => (
            <Row key={d.id} title={DISPUTE_REASONS[d.reason]} text={`Gửi ${shortTime(d.createdAt).toLowerCase()}`} onPress={() => router.push(`/disputes/${d.id}`)}
              right={<Badge tone={d.status === "CLOSED" ? "neutral" : "warning"}>{DISPUTE_STATUS[d.status]}</Badge>} />
          ))}
      </Card>
    </Screen>
  );
}
