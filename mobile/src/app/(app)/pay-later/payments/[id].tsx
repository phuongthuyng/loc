import { useLocalSearchParams, useRouter } from "expo-router";
import { Button } from "@/components/button";
import { ResultHead } from "@/components/result";
import { Screen } from "@/components/screen";
import { Card, Facts, Pending, Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { date } from "@/lib/format";
import { toNumber, vnd } from "@/lib/money";
import { dueName, remaining } from "@/lib/pay-later";
import type { PayLater, PayLaterPayment } from "@/lib/types";

export default function PaidInstallment() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: payment, error, mutate } = useBank<PayLaterPayment>(`/pay-later/payments/${encodeURIComponent(id)}`);
  const { data: view } = useBank<PayLater>("/pay-later");
  const { busy, error: failure, run } = useAction();
  if (!payment || !view) return <Screen title="Trả sau"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  const one = payment.lines.length === 1;
  const late = toNumber(payment.lateFee);
  const bought = view.purchases.filter((p) => payment.lines.some((l) => l.purchaseId === p.id));
  const home = <Button variant={late ? "outline" : "brand"} onPress={() => router.dismissTo("/")}>Về trang chủ</Button>;
  return (
    <Screen title="Trả sau" footer={
      <>
        <Problem error={failure} />
        {late > 0 && !view.autopay && <Button busy={busy} onPress={() => run(async () => { await bank("/pay-later", { method: "PATCH", body: { autopay: true } }); await reloadAll(); })}>Bật tự động trả</Button>}
        {home}
      </>
    }>
      <ResultHead kind="success" title={`Đã trả ${dueName(payment.lines)}`} amount={vnd(toNumber(payment.money))} />
      <Card><Facts items={[
        ...payment.lines.map((l): [string, string] => (one && late ? [`Tiền kỳ ${l.number}`, vnd(toNumber(l.money))] : [one ? "Khoản mua" : l.title, one ? l.title : `Kỳ ${l.number}, ${vnd(toNumber(l.money))}`])),
        late > 0 && ["Phí trễ hạn", vnd(late)],
        ["Còn lại", remaining(bought)],
        !!view.due && ["Kỳ tới", date(view.due.on)],
        view.status === "ACTIVE" && ["Hạn mức dùng được", vnd(toNumber(view.available))],
        late > 0 && view.autopay && ["Tự động trả", "Đang bật"],
        ["Mã giao dịch", payment.reference],
      ]} /></Card>
    </Screen>
  );
}
