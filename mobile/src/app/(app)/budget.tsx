import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { AmountField } from "@/components/field";
import { Screen, useBack } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Pending, Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { monthName, monthOf } from "@/lib/format";
import { CATEGORIES, SPENDING } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Category, Report } from "@/lib/types";
import { colors, radius } from "@/theme";

export default function Budget() {
  const { data: report, error, mutate } = useBank<Report>(`/finance/months/${monthOf(new Date())}`);
  return report ? <Form report={report} /> : <Screen title="Ngân sách"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
}

function Form({ report }: { report: Report }) {
  const back = useBack();
  const { busy, error, run } = useAction();
  const used = Object.fromEntries(report.categories.map((line) => [line.category, toNumber(line.spent)])) as Partial<Record<Category, number>>;
  const [budget, setBudget] = useState<Partial<Record<Category, number>>>(() => Object.fromEntries(report.categories.map((line) => [line.category, toNumber(line.budget)])));
  const lines = Object.entries(budget).filter(([, amount]) => amount);
  const total = lines.reduce((sum, [, amount]) => sum + amount, 0);
  return (
    <Screen title={`Ngân sách ${monthName(report.month).toLowerCase()}`} footer={
      <>
        <Problem error={error} />
        <Button busy={busy} onPress={() => run(async () => {
          await bank("/finance/budget", { method: "PUT", body: { categories: Object.fromEntries(lines) } });
          await reloadAll();
          back();
        })}>Lưu ngân sách</Button>
      </>
    }>
      <View style={{ backgroundColor: colors.brand, borderRadius: radius.lg, padding: 20 }}>
        <T color="onBrandMuted">Cả tháng</T>
        <T size="h1" weight="bold" color="surface">{vnd(total)}</T>
        <T color="surface">Đã tiêu {vnd(toNumber(report.spent))}</T>
      </View>
      <Card style={{ gap: 16 }}>
        {SPENDING.map((category) => (
          <AmountField key={category} label={CATEGORIES[category]} value={budget[category] ?? 0} hint={used[category] ? `Đã tiêu ${vnd(used[category])}` : undefined}
            onChange={(amount) => setBudget({ ...budget, [category]: amount })} />
        ))}
      </Card>
      <T size="caption" color="ink3" center>Để trống nếu không giới hạn. Các tháng sau giữ nguyên tới khi bạn đổi.</T>
    </Screen>
  );
}
