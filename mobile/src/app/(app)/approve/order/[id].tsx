import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { Approval } from "@/components/approval";
import { Button } from "@/components/button";
import { PinSheet } from "@/components/pin";
import { ResultHead } from "@/components/result";
import { Screen, useBack } from "@/components/screen";
import { Card, Facts, Pending } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { bankName } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { WebOrder } from "@/lib/types";

export default function ApproveOrder() {
  const router = useRouter();
  const back = useBack();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: order, error, mutate } = useBank<WebOrder>(`/web-orders/${id}`);
  const [asking, setAsking] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  const { busy, error: refusal, run } = useAction();
  if (!order) return <Screen><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;

  const amount = vnd(toNumber(order.money));
  const shop = order.kind === "PAYMENT";
  if (order.status !== "WAITING") {
    const approved = order.status === "APPROVED";
    return (
      <Screen onBack={null} footer={
        <>
          {order.transferId && <Button onPress={() => router.replace(`/transfer/${order.transferId}`)}>Xem giao dịch</Button>}
          <Button variant={order.transferId ? "outline" : "brand"} onPress={back}>Xong</Button>
        </>
      }>
        <ResultHead kind={approved ? "success" : "failed"} amount={amount}
          title={approved ? (order.installments ? "Đã mua bằng Trả sau" : shop ? "Đã trả tiền đơn hàng" : "Đã duyệt lệnh chuyển") : order.status === "EXPIRED" ? "Lệnh đã hết hạn" : "Lệnh đã huỷ"}>
          {approved ? "Trang web tự cập nhật kết quả." : "Tiền chưa bị trừ."}
        </ResultHead>
        <Card><Facts items={[[shop ? "Cửa hàng" : "Người nhận", order.toName], !!order.orderCode && ["Đơn hàng", order.orderCode]]} /></Card>
      </Screen>
    );
  }
  return (
    <Approval title={order.installments ? "Mua bằng Trả sau?" : shop ? "Trả tiền đơn hàng?" : "Duyệt lệnh chuyển?"} text={shop ? "Trang thanh toán của cửa hàng đang chờ bạn duyệt." : "Lệnh này vừa được lập trên web bằng tài khoản của bạn."}
      yes="Đúng, nhập mã PIN" no="Từ chối" busy={busy} error={failure ?? refusal} warning={shop ? "Chỉ duyệt khi chính bạn đang mua ở cửa hàng này." : "Tên hoặc số tiền khác với trên web thì bấm Từ chối."}
      onYes={() => { setFailure(null); setAsking(true); }}
      onNo={() => run(async () => { await mutate(await bank<WebOrder>(`/web-orders/${id}/rejection`, { method: "POST" }), { revalidate: false }); })}
      facts={[
        [shop ? "Cửa hàng" : "Người nhận", order.toName], !!order.toBank && ["Tài khoản", `${bankName(order.toBank)} · ${order.toAccountNo}`], ["Số tiền", amount], !!order.orderCode && ["Đơn hàng", order.orderCode],
        !!order.note && ["Nội dung", order.note], [order.installments ? "Cách trả" : "Trừ từ", order.installments ? (order.installments === 1 ? "Trả sau, trả một lần" : `Trả sau, ${order.installments} kỳ`) : "Tài khoản Lộc"], ["Lập từ", order.browser ?? "Trình duyệt"], ["Thời gian", dateTime(order.createdAt)],
      ]}>
      {asking && (
        <PinSheet text={`${amount} ${shop ? "cho" : "tới"} ${order.toName}`} onClose={() => setAsking(false)} onFail={(reason) => { setFailure(reason); void mutate(); }} onPin={async (pin) => {
          await mutate(await bank<WebOrder>(`/web-orders/${id}/approval`, { method: "POST", body: { pin } }), { revalidate: false });
          setAsking(false);
          void reloadAll();
        }} />
      )}
    </Approval>
  );
}
