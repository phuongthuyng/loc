import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { DemoDeposit } from "@/components/demo-deposit";
import { Calendar, CreditCard, Store, Ticket } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { ResultHead } from "@/components/result";
import { Screen } from "@/components/screen";
import { SOURCE_ICONS, useBalances } from "@/components/source-picker";
import { T } from "@/components/text";
import { Card, Choice, Facts, Notice, Pending, Problem, Row, Tile } from "@/components/ui";
import { VoucherList } from "@/components/voucher-list";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useWallet } from "@/hooks/use-statement";
import { ApiError, useBank } from "@/lib/api";
import { FAILURES, SOURCES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import { refusal } from "@/lib/pay-later";
import type { Card as BankCard, Offers, PayLater, Payment, PaySource, Voucher } from "@/lib/types";
import { usable } from "@/lib/vouchers";
import { colors } from "@/theme";

/** Somebody paid or started a try elsewhere. The screen loads the payment again and shows that instead. */
const CHANGED = ["payment_paid", "payment_expired", "attempt_in_progress"];

const LOWEST_TOP_UP = 10_000;

const cardName = (card: BankCard) => `Thẻ ghi nợ Lộc •••• ${card.last4}`;

const isRunning = (payment: Payment) => payment.lastAttempt?.status === "PROCESSING" || payment.lastAttempt?.status === "UNKNOWN";

export default function Pay() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: payment, error, mutate } = useBank<Payment>(`/payments/${encodeURIComponent(id)}`, {
    refreshInterval: (latest) => (latest?.status !== "PENDING" ? 0 : isRunning(latest) ? 1500 : 10_000),
  });
  const [paidFrom, setPaidFrom] = useState("");
  if (!payment) return <Screen title="Thanh toán"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;

  const amount = vnd(payment.amount);
  const attempt = payment.lastAttempt;
  const order = <Card><Facts items={[["Cửa hàng", payment.shopName], ["Đơn hàng", payment.orderId], !!payment.description && ["Nội dung", payment.description], !!paidFrom && ["Nguồn tiền", paidFrom], !!attempt && ["Mã giao dịch", attempt.reference]]} /></Card>;
  const home = <Button onPress={() => router.dismissTo("/")}>Về trang chủ</Button>;

  if (payment.status === "SUCCEEDED") {
    return <Screen title="Thanh toán" footer={<>{home}<Button variant="outline" onPress={() => router.push({ pathname: "/groups", params: { title: payment.shopName, amount: String(payment.amount) } })}>Chia tiền khoản này</Button></>}><ResultHead kind="success" title="Đã thanh toán" amount={amount}>{payment.shopName} đã được báo và đang chuẩn bị đơn.</ResultHead>{order}</Screen>;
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
  return <Form payment={payment} onPaid={async (source) => { setPaidFrom(source); await mutate(); }} />;
}

type Source = PaySource | "LATER" | { card: BankCard };

function Form({ payment, onPaid }: { payment: Payment; onPaid: (source: string) => Promise<unknown> }) {
  const router = useRouter();
  const send = useMoneyRequest();
  const balances = useBalances();
  const { data: wallet } = useWallet();
  const { data: cards } = useBank<BankCard[]>("/cards");
  const { data: offers } = useBank<Offers>("/offers");
  const { data: payLater } = useBank<PayLater>("/pay-later");
  const [picked, setPicked] = useState<Source>();
  const [voucher, setVoucher] = useState<Voucher | null>(null);
  const [choosing, setChoosing] = useState(false);
  const [asking, setAsking] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  if (!balances || !wallet) return <Screen title="Thanh toán"><Card><Pending error={null} retry={() => undefined} /></Card></Screen>;

  const amount = vnd(payment.amount);
  const attempt = payment.lastAttempt;
  const missing = payment.amount - balances.WALLET;
  // The customer chose the wallet for payments, so another source is only proposed, together with the reason.
  const walletTooLow = wallet.defaultSource === "WALLET" && missing > 0;
  const usual = wallet.defaultSource === "ASK" ? undefined : walletTooLow ? "ACCOUNT" : wallet.defaultSource;
  const source = picked ?? usual;
  const from = typeof source === "object" ? "ACCOUNT" : source;
  const later = source === "LATER";
  const short = !!from && from !== "LATER" && balances[from] < payment.amount;
  const name = typeof source === "object" ? cardName(source.card) : source && source !== "LATER" ? SOURCES[source] : undefined;
  const lending = payLater?.status === "ACTIVE";
  const noLoan = lending ? refusal(payLater, payment.amount) : undefined;
  const vouchers = usable(offers?.vouchers ?? [], "SHOP", payment.amount);
  const canTopUp = walletTooLow && toNumber(wallet.limit) >= payment.amount;
  const order: PaySource[] = walletTooLow || wallet.defaultSource === "ACCOUNT" ? ["ACCOUNT", "WALLET"] : ["WALLET", "ACCOUNT"];
  if (choosing) return <VoucherList vouchers={vouchers} value={voucher} onChange={setVoucher} onClose={() => setChoosing(false)} />;
  return (
    <Screen title="Thanh toán" footer={
      <>
        <Problem error={failure} />
        {later ? <Button disabled={!!noLoan} onPress={() => (lending ? router.replace(`/pay-later/buy/${payment.id}`) : router.push("/pay-later"))}>{lending ? "Chọn cách trả" : "Xem hạn mức Trả sau"}</Button> : <Button disabled={!source || short} onPress={() => { setFailure(null); setAsking(true); }}>{walletTooLow && source === "ACCOUNT" ? "Trả bằng Tài khoản Lộc" : `Thanh toán ${amount}`}</Button>}
        {canTopUp && !later && <Button variant="outline" onPress={() => router.push({ pathname: "/wallet/top-up", params: { amount: String(Math.max(missing, LOWEST_TOP_UP)) } })}>{`Nạp thêm ${vnd(Math.max(missing, LOWEST_TOP_UP))} vào ví`}</Button>}
      </>
    }>
      <View style={{ alignItems: "center", gap: 6, paddingVertical: 12 }}>
        <Tile Icon={Store} tone="accent" />
        <T size="body" weight="semibold" center>{payment.shopName}</T>
        <T size="amount" weight="bold" adjustsFontSizeToFit numberOfLines={1}>{amount}</T>
        <T color="ink2" center>{payment.description || `Đơn ${payment.orderId}`}</T>
      </View>
      {attempt?.status === "FAILED" && <Notice tone="negative">Lần trả trước không thành công. {FAILURES[attempt.failureCode ?? ""] ?? "Ngân hàng từ chối."} Bạn chưa bị trừ tiền.</Notice>}
      {walletTooLow && !later && <Notice tone="warning">{`Ví Lộc còn ${vnd(balances.WALLET)}, thiếu ${vnd(missing)}. Lộc không tự trừ sang tài khoản khi bạn chưa đồng ý.`}</Notice>}
      <T size="body" weight="semibold" role="heading">Trả bằng</T>
      <View role="radiogroup" aria-label="Trả bằng" style={{ gap: 12 }}>
        {order.map((one) => (
          <Choice key={one} Icon={SOURCE_ICONS[one]} title={SOURCES[one]} text={`Còn ${vnd(balances[one])}${balances[one] < payment.amount ? ", không đủ" : ""}`} checked={source === one} onPress={() => setPicked(one)} />
        ))}
        {cards?.filter((c) => c.status === "ACTIVE" && c.rules.ONLINE.enabled).map((c) => (
          <Choice key={c.id} Icon={CreditCard} title={cardName(c)} text="Trừ vào Tài khoản Lộc, hoàn 1%" checked={typeof source === "object" && source.card.id === c.id} onPress={() => setPicked({ card: c })} />
        ))}
        {payLater && payment.amount >= toNumber(payLater.smallestOrder) && (
          <Choice Icon={Calendar} title="Trả sau" checked={later} onPress={() => setPicked("LATER")}
            text={!lending ? "Chia 3 hoặc 6 kỳ, xét hạn mức ngay trong app" : noLoan ?? `Còn ${vnd(toNumber(payLater.available))}, trả hết kỳ đầu không mất phí`} />
        )}
      </View>
      {!later && <Card><Row left={<Ticket size={20} color={colors.brand} />} title={voucher ? voucher.title : "Chọn mã giảm giá"} text={voucher?.description} onPress={() => setChoosing(true)} /></Card>}
      {balances.ACCOUNT < payment.amount && balances.WALLET < payment.amount && <DemoDeposit />}
      {asking && (
        <PinSheet text={`Trả ${amount} từ ${name}`} onClose={() => setAsking(false)}
          onFail={(reason) => { if (!(reason instanceof ApiError && CHANGED.includes(reason.code))) setFailure(reason); }}
          onPin={async (pin) => {
            const paidWith = typeof source === "object" ? { cardId: source.card.id } : { source };
            await send(`/payments/${payment.id}/attempts`, { method: "LOC", ...paidWith, voucher: voucher?.code ?? null, pin });
            await onPaid(name ?? "");
          }} />
      )}
    </Screen>
  );
}
