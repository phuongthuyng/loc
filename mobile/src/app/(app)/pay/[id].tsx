import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { DemoDeposit } from "@/components/demo-deposit";
import { PinSheet } from "@/components/pin";
import { ResultHead } from "@/components/result";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Avatar, Card, Facts, Notice, Pending, Problem } from "@/components/ui";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useAccount } from "@/hooks/use-statement";
import { ApiError, useBank } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { FAILURES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Payment } from "@/lib/types";

/** Somebody paid or started a try elsewhere. The screen loads the payment again and shows that instead. */
const CHANGED = ["payment_paid", "payment_expired", "attempt_in_progress"];

const isRunning = (payment: Payment) => payment.lastAttempt?.status === "PROCESSING" || payment.lastAttempt?.status === "UNKNOWN";

export default function Pay() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const send = useMoneyRequest();
  const { data: account } = useAccount();
  const { data: payment, error, mutate } = useBank<Payment>(`/payments/${encodeURIComponent(id)}`, {
    refreshInterval: (latest) => (latest?.status !== "PENDING" ? 0 : isRunning(latest) ? 1500 : 10_000),
  });
  const [asking, setAsking] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  if (!payment) return <Screen title="Thanh toán"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;

  const amount = vnd(payment.amount);
  const attempt = payment.lastAttempt;
  const order = <Card><Facts items={[["Cửa hàng", payment.shopName], ["Đơn hàng", payment.orderId], !!payment.description && ["Nội dung", payment.description], !!attempt && ["Mã giao dịch", attempt.reference]]} /></Card>;
  const home = <Button onPress={() => router.dismissTo("/")}>Về trang chủ</Button>;

  if (payment.status === "SUCCEEDED") {
    return <Screen title="Thanh toán" footer={home}><ResultHead kind="success" title="Đã thanh toán" amount={amount}>{payment.shopName} đã được báo và đang chuẩn bị đơn.</ResultHead>{order}</Screen>;
  }
  if (isRunning(payment)) {
    const unknown = attempt?.status === "UNKNOWN";
    return (
      <Screen title="Thanh toán" footer={home}>
        <ResultHead kind={unknown ? "unclear" : "waiting"} title={unknown ? "Chưa rõ kết quả" : "Đang chờ kết quả"} amount={amount}>
          Đừng trả lại lần nữa. Nếu tiền đã trừ, đơn tự được xác nhận hoặc tiền tự hoàn lại. Màn hình tự cập nhật.
        </ResultHead>
        {order}
      </Screen>
    );
  }
  if (payment.status === "EXPIRED") {
    return <Screen title="Thanh toán" footer={home}><ResultHead kind="failed" title="Yêu cầu đã hết hạn" amount={amount}>Bạn chưa bị trừ tiền. Quay lại cửa hàng để đặt lại đơn.</ResultHead>{order}</Screen>;
  }
  const available = toNumber(account?.availableBalance);
  const short = !!account && available < payment.amount;
  return (
    <Screen title="Thanh toán" footer={<Button disabled={!account || short} onPress={() => { setFailure(null); setAsking(true); }}>{`Trả ${amount}`}</Button>}>
      <View style={{ alignItems: "center", gap: 8, paddingVertical: 16 }}>
        <Avatar name={payment.shopName} size={64} />
        <T size="body" weight="semibold" center>{payment.shopName}</T>
        <T size="amount" weight="bold" adjustsFontSizeToFit numberOfLines={1}>{amount}</T>
      </View>
      {attempt?.status === "FAILED" && <Notice tone="negative">Lần trả trước không thành công. {FAILURES[attempt.failureCode ?? ""] ?? "Ngân hàng từ chối."} Bạn chưa bị trừ tiền.</Notice>}
      <Card>
        <Facts items={[
          ["Đơn hàng", payment.orderId], !!payment.description && ["Nội dung", payment.description], ["Hạn trả", dateTime(payment.expiresAt)],
          ["Nguồn tiền", "Tài khoản Lộc"], ["Phí", "Miễn phí", "positive"], !!account && ["Còn lại sau khi trả", short ? "Không đủ số dư" : vnd(available - payment.amount), short ? "negative" : undefined],
        ]} />
      </Card>
      {short && <DemoDeposit />}
      <Problem error={failure} />
      {asking && (
        <PinSheet title={`Trả ${amount}`} text={`Cho ${payment.shopName}. Nhập mã PIN để xác nhận.`} onClose={() => setAsking(false)}
          onFail={(reason) => { if (!(reason instanceof ApiError && CHANGED.includes(reason.code))) setFailure(reason); }}
          onPin={async (pin) => {
            await send(`/payments/${payment.id}/attempts`, { method: "LOC", pin });
            await mutate();
            setAsking(false);
          }} />
      )}
    </Screen>
  );
}
