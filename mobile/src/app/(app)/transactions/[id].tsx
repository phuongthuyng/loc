import { useLocalSearchParams } from "expo-router";
import { useState } from "react";
import { Pressable, View } from "react-native";
import { TextButton } from "@/components/button";
import { ReceiptText } from "@/components/icons";
import { CATEGORY_ICONS, look } from "@/components/rows";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Badge, Card, Empty, Facts, Pending, Problem, Tile } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { dateTime, monthOf } from "@/lib/format";
import { CATEGORIES } from "@/lib/labels";
import { signed } from "@/lib/money";
import { toRows } from "@/lib/statement";
import type { Category, Entry, StatementLine } from "@/lib/types";
import { colors } from "@/theme";

export default function Transaction() {
  const params = useLocalSearchParams<{ id: string; of?: string }>();
  const id = Number(params.id);
  const wallet = params.of === "wallet";
  const { data: lines, error, mutate } = useBank<StatementLine[]>(`${wallet ? "/wallet" : "/accounts/me"}/statement?before=${id + 1}&limit=1`);
  const line = lines?.[0]?.id === id ? lines[0] : undefined;
  const { data: entries } = useBank<Entry[]>(line ? `/finance/months/${monthOf(line.createdAt)}/entries` : null);
  const row = line && toRows([line], 0, [], entries ?? [], wallet)[0];
  if (!row) {
    return <Screen title="Chi tiết giao dịch"><Card>{lines ? <Empty Icon={ReceiptText} title="Không tìm thấy giao dịch này" /> : <Pending error={error} retry={() => mutate()} />}</Card></Screen>;
  }
  const [Icon, tone] = look(row);
  return (
    <Screen title="Chi tiết giao dịch">
      <View style={{ alignItems: "center", gap: 6, paddingVertical: 12 }}>
        <Tile Icon={Icon} tone={tone} />
        <T size="body" weight="semibold" center>{row.title}</T>
        <T size="amount" weight="bold">{signed(row.amount)}</T>
        <Badge tone="positive">Thành công</Badge>
      </View>
      <Card>
        <Facts items={[["Thời gian", dateTime(row.at)], [row.amount > 0 ? "Vào" : "Nguồn tiền", wallet ? "Ví Lộc" : "Tài khoản Lộc"], ["Danh mục", row.category], ["Số bút toán", String(row.id)]]} />
      </Card>
      {row.entry?.category && <CategoryPicker entry={row.entry} />}
    </Screen>
  );
}

function CategoryPicker({ entry }: { entry: Entry }) {
  const [open, setOpen] = useState(false);
  const { busy, error, run } = useAction();
  if (!open) return <TextButton onPress={() => setOpen(true)}>Đổi danh mục</TextButton>;
  return (
    <Card title="Danh mục">
      <View role="radiogroup" style={{ flexDirection: "row", flexWrap: "wrap", rowGap: 16 }}>
        {(Object.keys(CATEGORIES) as Category[]).map((category) => {
          const on = category === entry.category;
          return (
            <Pressable key={category} role="radio" aria-checked={on} aria-label={CATEGORIES[category]} disabled={busy} style={{ width: "33.33%", alignItems: "center", gap: 6, opacity: busy ? 0.5 : 1 }}
              onPress={() => run(async () => {
                await bank(`/finance/entries/${entry.id}/category`, { method: "PUT", body: { category, remember: true } });
                await reloadAll();
                setOpen(false);
              })}>
              <Tile Icon={CATEGORY_ICONS[category]} tone={on ? "accent" : "neutral"} />
              <T size="caption" weight={on ? "semibold" : "regular"} style={{ color: colors.ink }}>{CATEGORIES[category]}</T>
            </Pressable>
          );
        })}
      </View>
      <T size="caption" color="ink3" style={{ marginTop: 16 }}>Các khoản sau tới {entry.counterparty} cũng được xếp như vậy.</T>
      <Problem error={error} />
    </Card>
  );
}
