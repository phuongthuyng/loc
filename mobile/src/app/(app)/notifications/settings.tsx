import { Screen } from "@/components/screen";
import { Card, Notice, Pending, Problem, Row, Switch } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, useBank } from "@/lib/api";
import { NEWS_SETTINGS } from "@/lib/labels";
import type { NewsCategory } from "@/lib/types";

type Settings = Partial<Record<NewsCategory, boolean>>;

export default function NewsSettings() {
  const { data: settings, error, mutate } = useBank<Settings>("/notifications/settings");
  const { busy, error: failure, run } = useAction();
  return (
    <Screen title="Cài đặt thông báo">
      <Card>
        {!settings ? <Pending error={error} retry={() => mutate()} rows={6} /> : NEWS_SETTINGS.map(([category, title, text]) => (
          <Row key={category} title={title} text={text} right={
            <Switch label={title} value={settings[category] ?? true} disabled={busy} onChange={(on) => run(async () => {
              await mutate(await bank<Settings>("/notifications/settings", { method: "PUT", body: { [category]: on } }), { revalidate: false });
            })} />
          } />
        ))}
      </Card>
      <Problem error={failure} />
      <Notice>Cảnh báo bảo mật luôn bật để giữ an toàn cho bạn.</Notice>
    </Screen>
  );
}
