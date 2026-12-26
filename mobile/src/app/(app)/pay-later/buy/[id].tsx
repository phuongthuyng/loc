import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { Calendar } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { ResultHead } from "@/components/result";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Choice, Facts, Pending, Problem } from "@/components/ui";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useBank } from "@/lib/api";
import { date } from "@/lib/format";
import { toNumber, vnd } from "@/lib/money";
import { planText, planTitle } from "@/lib/pay-later";
import type { PayLaterPlan, PayLaterPurchase, Payment } from "@/lib/types";

const USUAL = 3;

/** Buys the order of a shop now and pays Lộc back later. */
export default function BuyNow() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: payment, error, mutate } = useBank<Payment>(`/payments/${encodeURIComponent(id)}`);
  const paid = payment?.status === "SUCCEEDED";
  const { data: plans, error: noPlans, mutate: planAgain } = useBank<PayLaterPlan[]>(payment && !paid ? `/pay-later/plans?amount=${payment.amount}` : null);
  const { data: purchase, error: notMine } = useBank<PayLaterPurchase>(paid ? `/payments/${encodeURIComponent(id)}/pay-later` : null);
  if (payment && purchase) return <Bought purchase={purchase} />;
  if (payment && plans && !paid) return <Form payment={payment} plans={plans} onPaid={() => mutate()} />;
  return <Screen title="Mua trả sau"><Card><Pending error={error ?? noPlans ?? notMine} retry={() => { void mutate(); void planAgain(); }} /></Card></Screen>;
}

function Form({ payment, plans, onPaid }: { payment: Payment; plans: PayLaterPlan[]; onPaid: () => Promise<unknown> }) {
  const send = useMoneyRequest();
  const [installments, setInstallments] = useState(USUAL);
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const plan = plans.find((p) => p.installments === installments)!;
  const each = vnd(toNumber(plan.parts[0]!.money));
  return (
    <Screen title="Mua trả sau" footer={<><Problem error={error} /><Button onPress={() => { setError(null); setAsking(true); }}>{installments === 1 ? `Mua, trả ${each} một lần` : `Mua, trả ${each} mỗi kỳ`}</Button></>}>
      <View style={{ alignItems: "center", gap: 4, paddingVertical: 8 }}>
        <T size="body" weight="semibold" color="ink2" center>{payment.shopName}</T>
        <T size="amount" weight="bold" adjustsFontSizeToFit numberOfLines={1}>{vnd(payment.amount)}</T>
        <T color="ink2" center>{payment.description || `Đơn ${payment.orderId}`}</T>
      </View>
      <View role="radiogroup" aria-label="Cách trả" style={{ gap: 12 }}>
        {plans.map((p) => <Choice key={p.installments} Icon={Calendar} title={planTitle(p)} text={planText(p)} checked={p === plan} onPress={() => setInstallments(p.installments)} />)}
      </View>
      <Card><Facts items={plan.parts.map((p) => [`Kỳ ${p.number}, ${date(p.dueOn)}`, vnd(toNumber(p.money))])} /></Card>
      {asking && (
        <PinSheet text={installments === 1 ? `Vay ${vnd(payment.amount)}, trả ngày ${date(plan.parts[0]!.dueOn)}` : `Vay ${vnd(payment.amount)}, trả ${installments} kỳ`} onClose={() => setAsking(false)} onFail={setError}
          onPin={async (pin) => { await send(`/payments/${payment.id}/attempts`, { method: "LOC", installments, pin }); await onPaid(); }} />
      )}
    </Screen>
  );
}

function Bought({ purchase }: { purchase: PayLaterPurchase }) {
  const router = useRouter();
  const [first] = purchase.installments;
  const count = purchase.installments.length;
  return (
    <Screen title="Mua trả sau" onBack={null} footer={<><Button onPress={() => router.dismissTo("/pay-later")}>Xem lịch trả</Button><Button variant="outline" onPress={() => router.dismissTo("/")}>Về trang chủ</Button></>}>
      <ResultHead kind="success" title="Đã mua, chưa trừ tiền" amount={vnd(toNumber(purchase.price))} />
      <Card><Facts items={[
        ["Cửa hàng", purchase.shopName], ["Cách trả", count === 1 ? "Trả một lần" : `${count} kỳ, mỗi kỳ ${vnd(toNumber(first!.money))}`],
        ["Tổng phải trả", vnd(toNumber(purchase.total))], [count === 1 ? "Ngày trả" : "Kỳ đầu", date(first!.dueOn)], ["Mã giao dịch", purchase.reference],
      ]} /></Card>
    </Screen>
  );
}
