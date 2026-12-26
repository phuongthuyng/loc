import { useRouter } from "expo-router";
import { Pressable, View } from "react-native";
import { BILL_ICONS } from "@/components/bill-icons";
import { Plus, ReceiptText, RefreshCw } from "@/components/icons";
import { IconButton, Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Badge, Card, Empty, Pending, Row, Tile } from "@/components/ui";
import { useBank } from "@/lib/api";
import { date, dayOf, daysUntil, shortDate } from "@/lib/format";
import { BILL_CATEGORIES, billTitle } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Bill, BillCategory, Bills } from "@/lib/types";

const SOON_DAYS = 7;

const isDue = (bill: Bill) => !!bill.period && bill.period.status !== "PAID";

export default function BillList() {
  const router = useRouter();
  const { data, error, mutate } = useBank<Bills>("/bills");
  if (!data) return <Screen title="Hoá đơn"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  const due = data.bills.filter(isDue).sort((a, b) => a.period!.dueOn.localeCompare(b.period!.dueOn));
  const settled = data.bills.filter((b) => !isDue(b));
  const days = due[0]?.period ? daysUntil(due[0].period.dueOn) : Infinity;
  const automatic = data.bills.filter((b) => b.autopay).length;
  const open = (bill: Bill) => router.push(`/bills/${bill.id}`);
  return (
    <Screen title="Hoá đơn" refreshable right={<IconButton Icon={Plus} label="Thêm hoá đơn" onPress={() => router.push("/bills/new")} />}>
      <Card title="Cần trả" action={days <= SOON_DAYS && <Badge tone={days < 0 ? "negative" : "warning"}>{days < 0 ? "Quá hạn" : days === 0 ? "Hạn hôm nay" : `Còn ${days} ngày`}</Badge>}>
        {due.length ? due.map((b) => (
          <Row key={b.id} left={<Tile Icon={BILL_ICONS[b.category]} />} title={billTitle(b)} text={b.period!.status === "PAYING" ? "Đang trả" : `Hạn ${date(b.period!.dueOn)}`} right={vnd(toNumber(b.period!.money))} onPress={() => open(b)} />
        )) : <Empty Icon={ReceiptText} title={data.bills.length ? "Không còn hoá đơn nào" : "Chưa có hoá đơn"}>{data.bills.length ? "Có hoá đơn mới, Lộc báo bạn ngay." : "Thêm mã khách hàng một lần, các kỳ sau Lộc tự lấy về."}</Empty>}
      </Card>
      {!!data.bills.length && (
        <Card><Row left={<Tile Icon={RefreshCw} />} title="Tự trả hoá đơn" text={automatic ? `Đang bật cho ${automatic} hoá đơn` : "Lộc trả trước hạn, có mức tối đa"} onPress={() => router.push("/bills/autopay")} /></Card>
      )}
      <Card title="Thêm hoá đơn">
        <View style={{ flexDirection: "row", flexWrap: "wrap", rowGap: 16 }}>
          {(Object.keys(BILL_CATEGORIES) as BillCategory[]).map((category) => (
            <Pressable key={category} role="button" aria-label={BILL_CATEGORIES[category]} onPress={() => router.push({ pathname: "/bills/new", params: { category } })} style={({ pressed }) => [{ width: "25%", alignItems: "center", gap: 6 }, pressed && { opacity: 0.6 }]}>
              <Tile Icon={BILL_ICONS[category]} tone="brand" /><T size="caption" weight="medium" center>{BILL_CATEGORIES[category]}</T>
            </Pressable>
          ))}
        </View>
      </Card>
      {!!settled.length && (
        <Card title="Đã lưu">{settled.map((b) => <Row key={b.id} left={<Tile Icon={BILL_ICONS[b.category]} />} title={billTitle(b)} text={`${b.customerCode}, kỳ này đã trả`} onPress={() => open(b)} />)}</Card>
      )}
      {!!data.paid.length && (
        <Card title="Đã trả">
          {data.paid.map((p) => (
            <Row key={p.id} left={<Tile Icon={BILL_ICONS[p.category]} />} title={billTitle(p)} text={`${shortDate(dayOf(p.createdAt))}${p.month ? `, kỳ tháng ${Number(p.month.slice(5, 7))}` : ""}`}
              right={vnd(-toNumber(p.paid))} onPress={() => router.push(`/service-payments/${p.id}`)} />
          ))}
        </Card>
      )}
    </Screen>
  );
}
