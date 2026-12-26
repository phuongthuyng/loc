import { useState } from "react";
import { Button, TextButton } from "@/components/button";
import { Confirm } from "@/components/confirm";
import { AmountField } from "@/components/field";
import { Bell, RefreshCw } from "@/components/icons";
import { Screen, useBack } from "@/components/screen";
import { Card, Notice, Pending, Problem, Row, Switch, Tile } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { toNumber, vnd } from "@/lib/money";
import type { PayLater } from "@/lib/types";

export default function PayLaterSettings() {
  const { data: view, error, mutate } = useBank<PayLater>("/pay-later");
  if (!view) return <Screen title="Cài đặt Trả sau"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  return <Form view={view} />;
}

function Form({ view }: { view: PayLater }) {
  const back = useBack();
  const { busy, error, run } = useAction();
  const [limit, setLimit] = useState(toNumber(view.limit));
  const [closing, setClosing] = useState(false);
  const used = toNumber(view.used);
  const granted = toNumber(view.grantedLimit);
  const problem = limit > granted ? `Tối đa ${vnd(granted)}` : limit < used && `Bạn đang dùng ${vnd(used)}`;
  const change = (body: object) => run(async () => { await bank("/pay-later", { method: "PATCH", body }); await reloadAll(); });
  return (
    <Screen title="Cài đặt Trả sau" footer={<><Problem error={!closing && error} /><Button busy={busy} disabled={!!problem || limit === toNumber(view.limit)} onPress={() => void change({ limit })}>Lưu hạn mức</Button></>}>
      <AmountField label="Hạn mức muốn dùng" value={limit} onChange={setLimit} problem={problem} />
      <Card>
        <Row left={<Tile Icon={RefreshCw} />} title="Tự động trả" text="Trừ từ tài khoản Lộc vào ngày trả" right={<Switch label="Tự động trả" value={view.autopay} disabled={busy} onChange={(autopay) => void change({ autopay })} />} />
        <Row left={<Tile Icon={Bell} />} title="Nhắc lịch trả" text="Trước 3 ngày và đúng ngày trả" right={<Switch label="Nhắc lịch trả" value={view.reminds} disabled={busy} onChange={(reminds) => void change({ reminds })} />} />
      </Card>
      {used > 0 ? <Notice>{`Trả hết ${vnd(used)} đang nợ thì mới tắt được Trả sau.`}</Notice> : <TextButton color="negative" onPress={() => setClosing(true)}>Tắt Trả sau</TextButton>}
      {closing && (
        <Confirm title="Tắt Trả sau?" action="Tắt Trả sau" busy={busy} error={error} onClose={() => setClosing(false)}
          onConfirm={() => run(async () => { await bank("/pay-later", { method: "DELETE" }); setClosing(false); await reloadAll(); back(); })}>
          Lần sau muốn dùng lại, bạn cần xin xét hạn mức từ đầu.
        </Confirm>
      )}
    </Screen>
  );
}
