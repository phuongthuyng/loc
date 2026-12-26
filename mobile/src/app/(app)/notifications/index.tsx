import { useRouter, type Href } from "expo-router";
import { useEffect, useState } from "react";
import { BadgePercent, Bell, ChartPie, CreditCard, Landmark, ReceiptText, ShieldCheck, SlidersHorizontal, Sprout, Users, type LucideIcon } from "@/components/icons";
import { IconButton, Screen } from "@/components/screen";
import { Card, Chips, Empty, Pending, Row, Tile, type TileTone } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import { shortTime } from "@/lib/format";
import type { News, NewsCategory } from "@/lib/types";

const LOOKS: Record<NewsCategory, [LucideIcon, TileTone]> = {
  MONEY: [Landmark, "positive"], SECURITY: [ShieldCheck, "negative"], BUDGET: [ChartPie, "warning"], CREDIT: [CreditCard, "warning"],
  BILL: [ReceiptText, "warning"], SAVINGS: [Sprout, "accent"], OFFER: [BadgePercent, "accent"], GROUP: [Users, "brand"],
};

const FILTERS = [["ALL", "Tất cả"], ["MONEY", "Giao dịch"], ["SECURITY", "Bảo mật"]] as const;

export default function NewsList() {
  const router = useRouter();
  const [filter, setFilter] = useState<(typeof FILTERS)[number][0]>("ALL");
  const { data: news, error, mutate } = useBank<News[]>(`/notifications${filter === "ALL" ? "" : `?category=${filter}`}`);
  // Whoever leaves the list has seen it. While it is open, new lines stay marked.
  useEffect(() => () => { void bank("/notifications/read", { method: "POST" }).then(reloadAll).catch(() => undefined); }, []);
  return (
    <Screen title="Thông báo" tone="surface" refreshable right={<IconButton Icon={SlidersHorizontal} label="Cài đặt thông báo" onPress={() => router.push("/notifications/settings")} />}>
      <Chips options={FILTERS} value={filter} onChange={setFilter} />
      {!news ? <Pending error={error} retry={() => mutate()} rows={6} /> : !news.length ? <Empty Icon={Bell} title="Chưa có thông báo">Tiền vào, tiền ra và cảnh báo bảo mật sẽ hiện ở đây.</Empty> : (
        <Card style={{ padding: 0 }}>
          {news.map((n) => (
            <Row key={n.id} left={<Tile Icon={LOOKS[n.category][0]} tone={LOOKS[n.category][1]} />} title={n.read ? n.title : `${n.title} •`}
              text={[n.body, shortTime(n.createdAt).toLowerCase()].filter(Boolean).join(", ")} onPress={n.link ? () => router.push(n.link as Href) : undefined} />
          ))}
        </Card>
      )}
    </Screen>
  );
}
