import { useLocalSearchParams, useRouter } from "expo-router";
import { Button } from "@/components/button";
import { ResultHead } from "@/components/result";
import { Screen } from "@/components/screen";
import { useBalances } from "@/components/source-picker";
import { Card, Facts, Pending } from "@/components/ui";
import { useBank } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { SOURCES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { GroupReceipt } from "@/lib/types";

export default function GroupPayment() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: paid, error, mutate } = useBank<GroupReceipt>(`/group-payments/${id}`);
  const balances = useBalances();
  if (!paid) return <Screen title="Trả nợ nhóm"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  return (
    <Screen title="Trả nợ nhóm" footer={<><Button onPress={() => router.dismissTo(`/groups/${paid.groupId}`)}>Về nhóm</Button><Button variant="outline" onPress={() => router.dismissTo("/")}>Về trang chủ</Button></>}>
      <ResultHead kind="success" title={`Đã trả ${paid.toName}`} amount={vnd(toNumber(paid.money))} />
      <Card>
        <Facts items={[
          ["Nhóm", paid.groupName], ["Nợ còn lại", vnd(toNumber(paid.left))], ["Từ", SOURCES[paid.source]],
          !!balances && [paid.source === "WALLET" ? "Số dư ví" : "Số dư tài khoản", vnd(balances[paid.source])], ["Thời gian", dateTime(paid.createdAt)], ["Mã giao dịch", paid.reference],
        ]} />
      </Card>
    </Screen>
  );
}
