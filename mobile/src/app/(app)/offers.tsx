import { useRouter, type Href } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { Ticket } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Chips, Empty, Pending, Tile } from "@/components/ui";
import { VOUCHER_ICONS } from "@/components/voucher-list";
import { useBank } from "@/lib/api";
import { date, dateTime, daysUntil } from "@/lib/format";
import { toNumber, vnd } from "@/lib/money";
import type { Offers, Voucher } from "@/lib/types";
import { colors, radius } from "@/theme";

const FILTERS = [["USABLE", "Dùng được"], ["USED", "Đã dùng"], ["EXPIRED", "Hết hạn"]] as const;
const USE_AT: Record<Voucher["scope"], Href> = { BILL: "/bills", PHONE_TOP_UP: "/phone-top-up", SHOP: "/scan" };
const SOON_DAYS = 14;

export default function OfferList() {
  const [filter, setFilter] = useState<Voucher["status"]>("USABLE");
  const { data: offers, error, mutate } = useBank<Offers>("/offers");
  if (!offers) return <Screen title="Ưu đãi"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  const shown = offers.vouchers.filter((v) => v.status === filter);
  return (
    <Screen title="Ưu đãi" refreshable>
      <View style={{ backgroundColor: colors.accent, borderRadius: radius.lg, padding: 20, gap: 4 }}>
        <T color="onAccent">Tiền hoàn tháng này</T>
        <T size="h2" weight="bold" color="onAccent" aria-label="Tiền hoàn tháng này">{vnd(toNumber(offers.cashback))}</T>
        <T color="onAccent">Tự cộng vào ví ngày {date(offers.paidOn)}</T>
      </View>
      <Chips options={FILTERS} value={filter} onChange={setFilter} />
      {!shown.length && <Card><Empty Icon={Ticket} title={filter === "USABLE" ? "Bạn đã dùng hết mã" : "Chưa có mã nào"}>{filter === "USABLE" ? "Mã mới có vào đầu tháng sau." : undefined}</Empty></Card>}
      {shown.map((v) => <VoucherCard key={v.code} voucher={v} />)}
    </Screen>
  );
}

function VoucherCard({ voucher: v }: { voucher: Voucher }) {
  const router = useRouter();
  const days = daysUntil(v.validUntil);
  const until = days <= 0 ? "Hết hạn tối nay" : days <= SOON_DAYS ? `Còn ${days} ngày` : `Đến ${date(v.validUntil)}`;
  return (
    <Card style={{ flexDirection: "row", alignItems: "center", gap: 12 }}>
      <Tile Icon={VOUCHER_ICONS[v.scope]} tone={v.status === "USABLE" ? "accent" : "neutral"} />
      <View style={{ flex: 1 }}>
        <T weight="semibold">{v.title}</T>
        <T size="caption" color="ink2">{v.description}</T>
        <T size="caption" color={v.status === "USABLE" && days <= 0 ? "warning" : "ink3"}>{v.usedAt ? `Dùng lúc ${dateTime(v.usedAt)}` : v.status === "EXPIRED" ? `Hết hạn ${date(v.validUntil)}` : until}</T>
      </View>
      {v.status === "USABLE" && <Button small variant="soft" onPress={() => router.push(USE_AT[v.scope])}>Dùng</Button>}
    </Card>
  );
}
