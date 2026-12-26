import { useLocalSearchParams, useRouter } from "expo-router";
import { Button } from "@/components/button";
import { Plus, ReceiptText, Users } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Empty, Pending, Row, Tile } from "@/components/ui";
import { useBank } from "@/lib/api";
import { iconFor } from "@/components/expense-icons";
import { netText, signed } from "@/lib/groups";
import { toNumber, vnd } from "@/lib/money";
import type { Groups } from "@/lib/types";

/** Opened with an amount, it asks which group a payment should be split in. */
export default function GroupList() {
  const router = useRouter();
  const { title, amount } = useLocalSearchParams<{ title?: string; amount?: string }>();
  const { data, error, mutate } = useBank<Groups>("/groups");
  const net = toNumber(data?.net);
  return (
    <Screen title="Chia tiền nhóm" refreshable footer={<Button Icon={Plus} onPress={() => router.push({ pathname: "/groups/new", params: { title, amount } })}>Tạo nhóm mới</Button>}>
      {!!amount && <T color="ink2">{`Chọn nhóm để chia khoản ${vnd(Number(amount))}.`}</T>}
      <Card>
        {!data ? <Pending error={error} retry={() => mutate()} /> : data.groups.length ? data.groups.map((g) => {
          const open = toNumber(g.net);
          const Icon = iconFor(g.name);
          return (
            <Row key={g.id} left={<Tile Icon={Icon === ReceiptText ? Users : Icon} tone={open > 0 ? "brand" : "neutral"} />} title={g.name} text={netText(open, g.withName, g.members)}
              right={open ? <T weight="semibold" color={open > 0 ? "positive" : "ink"}>{signed(open)}</T> : undefined}
              onPress={() => router.push(amount ? { pathname: "/groups/[id]/add", params: { id: g.id, title, amount } } : `/groups/${g.id}`)} />
          );
        }) : <Empty Icon={Users} title="Chưa có nhóm nào">Tạo nhóm cho chuyến đi, bữa ăn hay tiền nhà. Lộc tính ai nợ ai và nhắc giúp bạn.</Empty>}
      </Card>
      {!!data?.groups.length && net !== 0 && <T size="caption" color="ink2">{net > 0 ? `Tổng cộng bạn được nhận ${vnd(net)}.` : `Tổng cộng bạn đang nợ ${vnd(-net)}.`}</T>}
    </Screen>
  );
}
