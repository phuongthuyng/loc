import { useLocalSearchParams, useRouter } from "expo-router";
import { useEffect } from "react";
import { Button } from "@/components/button";
import { ResultHead } from "@/components/result";
import { Screen } from "@/components/screen";
import { Card, Facts, Pending, Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { dateTime, monthName, phone } from "@/lib/format";
import { billTitle, FAILURES, SOURCES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import { useBalances } from "@/components/source-picker";
import type { Bill, ServicePayment } from "@/lib/types";

const isWaiting = (p: ServicePayment) => p.status === "PROCESSING" || p.status === "UNKNOWN";

const lower = (text: string) => (/^(Tiền|Học|Phí|Vé)/.test(text) ? text[0]!.toLowerCase() + text.slice(1) : text);

export default function ServicePaymentResult() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: payment, error, mutate } = useBank<ServicePayment>(`/service-payments/${encodeURIComponent(id)}`, { refreshInterval: (latest) => (latest && isWaiting(latest) ? 2000 : 0) });
  const balances = useBalances();
  const finished = !!payment && !isWaiting(payment);
  useEffect(() => {
    if (finished) void reloadAll();
  }, [finished]);
  if (!payment) return <Screen title="Biên lai"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;

  const topUp = payment.category === "PREPAID";
  const title = topUp ? "Nạp điện thoại" : billTitle(payment);
  const discount = toNumber(payment.discount);
  return (
    <Screen title={title} footer={
      <>
        <Button onPress={() => router.dismissTo(topUp ? "/" : "/bills")}>{topUp ? "Về trang chủ" : "Xong"}</Button>
        {topUp ? <Button variant="outline" onPress={() => router.replace("/phone-top-up")}>Nạp thêm</Button>
          : payment.status === "SUCCEEDED" && payment.billId && <Remind billId={payment.billId} />}
      </>
    }>
      <Head payment={payment} title={title} />
      <Card>
        <Facts items={[
          topUp ? ["Số được nạp", phone(payment.customerCode)] : ["Khách hàng", payment.customerName ?? payment.customerCode],
          topUp ? ["Nhà mạng", payment.providerName] : ["Mã khách hàng", payment.customerCode],
          !!payment.month && ["Kỳ", monthName(payment.month)],
          [topUp ? "Mệnh giá" : "Tiền hoá đơn", vnd(toNumber(payment.money))],
          discount > 0 && ["Ưu đãi", vnd(-discount), "positive"],
          [topUp ? "Nguồn tiền" : "Từ", SOURCES[payment.source]],
          !!balances && [payment.source === "WALLET" ? "Số dư ví" : "Còn dùng được", vnd(balances[payment.source])],
          ["Thời gian", dateTime(payment.createdAt)], ["Mã giao dịch", payment.reference],
          payment.automatic && ["Cách trả", "Tự trả"],
        ]} />
      </Card>
    </Screen>
  );
}

function Head({ payment, title }: { payment: ServicePayment; title: string }) {
  const amount = vnd(toNumber(payment.paid));
  const topUp = payment.category === "PREPAID";
  switch (payment.status) {
    case "SUCCEEDED":
      return <ResultHead kind="success" title={topUp ? `Đã nạp ${vnd(toNumber(payment.money))}` : `Đã trả ${lower(title)}`} amount={amount} />;
    case "FAILED":
      return <ResultHead kind="failed" title={topUp ? "Chưa nạp được" : "Chưa trả được"} amount={amount}>{`${FAILURES[payment.failureCode ?? ""] ?? "Nhà cung cấp từ chối lệnh này."} Tiền đã về lại ${SOURCES[payment.source]}.`}</ResultHead>;
    case "UNKNOWN":
      return <ResultHead kind="unclear" title="Chưa rõ kết quả" amount={amount}>Đừng trả lại lần nữa. Lộc đang tự hỏi lại nhà cung cấp.</ResultHead>;
    default:
      return <ResultHead kind="waiting" title="Đang chờ nhà cung cấp" amount={amount}>Màn hình tự cập nhật, bạn có thể rời đi.</ResultHead>;
  }
}

function Remind({ billId }: { billId: string }) {
  const { data: bill, mutate } = useBank<Bill>(`/bills/${billId}`, { shouldRetryOnError: false });
  const { busy, error, run } = useAction();
  if (!bill) return null;
  return (
    <>
      <Problem error={error} />
      <Button variant="outline" busy={busy} disabled={bill.reminds} onPress={() => run(async () => mutate(await bank<Bill>(`/bills/${billId}/reminder`, { method: "PUT", body: { reminds: true } }), false))}>
        {bill.reminds ? "Lộc sẽ nhắc bạn kỳ sau" : "Nhắc tôi kỳ sau"}
      </Button>
    </>
  );
}
