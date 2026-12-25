import { useState } from "react";
import { Button, TextButton } from "@/components/button";
import { Confirm } from "@/components/confirm";
import { Smartphone } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Badge, Card, Pending, Problem, Row, Tile } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { shortTime } from "@/lib/format";
import type { OpenSession } from "@/lib/types";

/** A session may be older than the names, or come from a program that sent none. */
const nameOf = (session: OpenSession) => session.device ?? "Thiết bị không rõ tên";

export default function Devices() {
  const { data: sessions, error, mutate } = useBank<OpenSession[]>("/security/sessions");
  const [asking, setAsking] = useState(false);
  const { busy, error: failure, run } = useAction();
  const end = (path: string) => run(async () => {
    await bank(`/security/sessions${path}`, { method: "DELETE" });
    setAsking(false);
    await reloadAll();
  });
  const current = sessions?.find((s) => s.current);
  const others = sessions?.filter((s) => !s.current) ?? [];
  return (
    <Screen title="Thiết bị đăng nhập" refreshable>
      {!sessions && <Card><Pending error={error} retry={() => mutate()} /></Card>}
      {current && <Card title="Máy bạn đang dùng"><Row left={<Tile Icon={Smartphone} tone="brand" />} title={nameOf(current)} text="Đang dùng" right={<Badge tone="positive">Máy này</Badge>} /></Card>}
      {others.length > 0 && (
        <Card title="Thiết bị khác">
          {others.map((s) => <Row key={s.id} left={<Tile Icon={Smartphone} />} title={nameOf(s)} text={`Dùng lần cuối: ${shortTime(s.lastUsedAt).toLowerCase()}`} right={<TextButton disabled={busy} onPress={() => end(`/${s.id}`)}>Đăng xuất</TextButton>} />)}
        </Card>
      )}
      <Problem error={!asking && failure} />
      {others.length > 0 && <Button variant="danger" onPress={() => setAsking(true)}>Đăng xuất mọi thiết bị khác</Button>}
      {asking && <Confirm title="Đăng xuất mọi thiết bị khác?" action="Đăng xuất" busy={busy} error={failure} onConfirm={() => end("")} onClose={() => setAsking(false)}>Chỉ máy này còn đăng nhập. Nếu thấy thiết bị lạ, hãy đổi cả mã PIN.</Confirm>}
    </Screen>
  );
}
