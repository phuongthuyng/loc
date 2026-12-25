import { useLocalSearchParams } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { PinSheet } from "@/components/pin";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Total } from "@/components/total";
import { Card, Facts, Notice, Pending, Problem, Progress, Row, Switch } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { date } from "@/lib/format";
import { percent, toNumber, vnd } from "@/lib/money";
import type { Deposit } from "@/lib/types";

const DAY_MS = 86_400_000;

export default function DepositDetails() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: d, error, mutate } = useBank<Deposit>(`/savings/${encodeURIComponent(id)}`);
  const [closing, setClosing] = useState(false);
  const [asking, setAsking] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  const renewal = useAction();
  if (!d) return <Screen title="Sổ tiết kiệm"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  const principal = toNumber(d.principal);
  const interest = toNumber(d.interestAtMaturity);
  const days = Math.max(1, (Date.parse(d.maturesOn) - Date.parse(d.openedOn)) / DAY_MS);

  if (d.status !== "OPEN") {
    return <Screen title={`Sổ ${d.termMonths} tháng`}><Card><Facts items={[["Tiền gốc", vnd(principal)], ["Lãi đã nhận", vnd(toNumber(d.interest))], !!d.closedOn && ["Ngày đóng", date(d.closedOn)]]} /></Card></Screen>;
  }
  if (closing) {
    return (
      <Screen title="Tất toán trước hạn" onBack={() => setClosing(false)} footer={
        <><Button onPress={() => setClosing(false)}>Giữ sổ đến hạn</Button><Button variant="outline" onPress={() => { setFailure(null); setAsking(true); }}>Vẫn tất toán</Button></>
      }>
        <Card title="Nếu giữ đến hạn"><Facts items={[["Đến hạn", `${date(d.maturesOn)}, còn ${d.daysLeft} ngày`], ["Lãi", vnd(interest), "positive"], ["Nhận về", vnd(principal + interest)]]} /></Card>
        <Notice tone="warning">Rút trước {date(d.maturesOn)} thì chỉ được lãi 0,1%/năm cho những ngày đã gửi, thay vì {vnd(interest)}.</Notice>
        <Problem error={failure} />
        {asking && (
          <PinSheet title="Tất toán sổ" text={`Gốc ${vnd(principal)} về tài khoản Lộc ngay.`} onClose={() => setAsking(false)} onFail={setFailure} onPin={async (pin) => {
            await bank(`/savings/${d.id}/closure`, { method: "POST", body: { pin } });
            await reloadAll();
            setAsking(false);
          }} />
        )}
      </Screen>
    );
  }
  return (
    <Screen title={`Sổ ${d.termMonths} tháng`} refreshable footer={<Button variant="outline" onPress={() => setClosing(true)}>Tất toán trước hạn</Button>}>
      <Total label="Tiền gốc" value={vnd(principal)}><T color="surface">Lãi đến hôm nay {vnd(toNumber(d.interest))}</T></Total>
      <Card style={{ gap: 8 }}>
        <T weight="semibold">Còn {d.daysLeft} ngày</T>
        <Progress percent={((days - d.daysLeft) / days) * 100} label="Thời gian đã gửi" />
        <T size="caption" color="ink3">{date(d.openedOn)} đến {date(d.maturesOn)}</T>
      </Card>
      <Card>
        <Facts items={[["Lãi suất", `${percent(Number(d.rate))}/năm`], ["Lãi khi đến hạn", vnd(interest)], ["Nhận khi đến hạn", vnd(principal + interest)]]} />
        <Row title="Tự gửi tiếp" text={d.renews ? "Đến hạn thì gửi tiếp cả gốc và lãi" : "Đến hạn thì trả về tài khoản"} right={
          <Switch label="Tự gửi tiếp" value={d.renews} disabled={renewal.busy} onChange={(renews) => renewal.run(async () => { await bank(`/savings/${d.id}/renewal`, { method: "PUT", body: { renews } }); await reloadAll(); })} />
        } />
        <Problem error={renewal.error} />
      </Card>
    </Screen>
  );
}
