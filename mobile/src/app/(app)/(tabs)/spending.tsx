import { useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { SpendingChart } from "@/components/bar-chart";
import { TextButton } from "@/components/button";
import { ChevronLeft, ChevronRight, Pencil, Sprout } from "@/components/icons";
import { CATEGORY_ICONS } from "@/components/rows";
import { IconButton, Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Empty, Facts, Pending, Progress, Row, Tile } from "@/components/ui";
import { useBank } from "@/lib/api";
import { monthName, monthOf, shiftMonth } from "@/lib/format";
import { CATEGORIES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Report } from "@/lib/types";

const COLORS = { NO_BUDGET: "brand", OK: "brand", NEAR: "warning", OVER: "negative" } as const;
const TILES = { NO_BUDGET: "neutral", OK: "neutral", NEAR: "warning", OVER: "negative" } as const;

export default function Spending() {
  const router = useRouter();
  const now = monthOf(new Date());
  const [month, setMonth] = useState(now);
  const { data: report, error, mutate } = useBank<Report>(`/finance/months/${month}`);
  const spent = toNumber(report?.spent);
  const left = toNumber(report?.left);
  return (
    <Screen tab title="Chi tiêu" refreshable right={
      <View style={{ flexDirection: "row" }}>
        <IconButton Icon={ChevronLeft} label="Tháng trước" onPress={() => setMonth(shiftMonth(month, -1))} />
        {month < now && <IconButton Icon={ChevronRight} label="Tháng sau" onPress={() => setMonth(shiftMonth(month, 1))} />}
      </View>
    }>
      {!report ? <Card><Pending error={error} retry={() => mutate()} rows={5} /></Card> : (
        <>
          <Card>
            <T color="ink2">Đã tiêu trong {monthName(month).toLowerCase()}</T>
            <T size="h1" weight="bold">{vnd(spent)}</T>
            <T color={report.budget ? (left < 0 ? "negative" : "positive") : "ink3"}>
              {!report.budget ? "Chưa đặt ngân sách" : left < 0 ? `Vượt ngân sách ${vnd(-left)}` : `Còn ${vnd(left)} trong ngân sách ${vnd(toNumber(report.budget))}`}
            </T>
            <SpendingChart history={report.history} month={month} />
            <T size="caption" color="ink3" style={{ marginTop: 8 }}>Đơn vị: triệu đồng</T>
          </Card>
          <Card>
            {month === now && <Row left={<Tile Icon={Pencil} />} title="Đặt ngân sách tháng" text={report.budget ? `${vnd(toNumber(report.budget))} mỗi tháng` : "Lộc nhắc khi sắp tiêu quá tay"} onPress={() => router.push("/budget")} />}
            <Row left={<Tile Icon={Sprout} tone="accent" />} title="Hũ Lộc" text="Để dành cho việc sắp tới" onPress={() => router.push("/jars")} />
          </Card>
          <Card title="Theo danh mục">
            {!report.categories.length ? <Empty Icon={Pencil} title="Chưa có khoản chi nào">Khoản trả ở cửa hàng và bằng thẻ sẽ tự được xếp vào đây.</Empty> : report.categories.map((line) => {
              const used = toNumber(line.spent);
              const limit = toNumber(line.budget);
              return (
                <View key={line.category} style={{ flexDirection: "row", gap: 12, alignItems: "center", paddingVertical: 10 }}>
                  <Tile Icon={CATEGORY_ICONS[line.category]} tone={TILES[line.state]} />
                  <View style={{ flex: 1, gap: 4 }}>
                    <View style={{ flexDirection: "row", justifyContent: "space-between" }}><T weight="semibold">{CATEGORIES[line.category]}</T><T weight="semibold">{vnd(used)}</T></View>
                    <Progress percent={(used / (limit || spent || 1)) * 100} color={COLORS[line.state]} label={CATEGORIES[line.category]} />
                    <T size="caption" color={line.state === "NEAR" ? "warning" : line.state === "OVER" ? "negative" : "ink3"}>
                      {!line.budget ? `${Math.round((used / (spent || 1)) * 100)}% tổng chi` : line.state === "OVER" ? `Vượt mức ${vnd(used - limit)}` : line.state === "NEAR" ? `Sắp chạm mức ${vnd(limit)}` : `Mức ${vnd(limit)}`}
                    </T>
                  </View>
                </View>
              );
            })}
          </Card>
          <Card title="Vào và ra">
            <Facts items={[["Tiền vào", vnd(toNumber(report.income))], ["Chuyển cho người khác", vnd(toNumber(report.transfers))], ["Rút tiền mặt", vnd(toNumber(report.cash))]]} />
            <T size="caption" color="ink3">Chuyển tiền và rút tiền mặt không tính vào chi tiêu.</T>
          </Card>
          {month < now && <TextButton onPress={() => setMonth(now)}>Về tháng này</TextButton>}
        </>
      )}
    </Screen>
  );
}
