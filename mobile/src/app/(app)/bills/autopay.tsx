import { useRouter } from "expo-router";
import { BILL_ICONS } from "@/components/bill-icons";
import { RefreshCw } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Badge, Card, Empty, Notice, Pending, Row, Tile } from "@/components/ui";
import { useBank } from "@/lib/api";
import { billTitle } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Bills } from "@/lib/types";

export default function AutopayList() {
  const router = useRouter();
  const { data, error, mutate } = useBank<Bills>("/bills");
  return (
    <Screen title="Tự trả hoá đơn" refreshable>
      <Card>
        {!data ? <Pending error={error} retry={() => mutate()} /> : !data.bills.length ? <Empty Icon={RefreshCw} title="Chưa có hoá đơn" action="Thêm hoá đơn" onAction={() => router.push("/bills/new")} />
          : data.bills.map((b) => (
            <Row key={b.id} left={<Tile Icon={BILL_ICONS[b.category]} />} title={billTitle(b)} text={b.autopay ? `Tối đa ${vnd(toNumber(b.autopay.max))} mỗi kỳ` : b.customerCode}
              right={<Badge tone={b.autopay ? "positive" : "neutral"}>{b.autopay ? "Đang bật" : "Đang tắt"}</Badge>} onPress={() => router.push(`/bills/${b.id}/autopay`)} />
          ))}
      </Card>
      <Notice>Lộc báo trước một ngày. Không đủ tiền thì chưa trả và nhắc bạn ngay.</Notice>
    </Screen>
  );
}
