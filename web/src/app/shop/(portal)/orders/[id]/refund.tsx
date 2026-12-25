import { useState } from "react";
import { AmountField, Button, Chips, Dialog, Facts, Field, Notice, Problem, useAction } from "@/components/ui";
import { useBank } from "@/lib/api";
import { toNumber, vnd } from "@/lib/money";
import type { Order, Shop } from "@/lib/types";
import { useMoneyRequest } from "@/lib/use-money-request";
import { useShop } from "@/lib/use-shop";

export function RefundDialog({ order, onClose }: { order: Order; onClose: () => void }) {
  const { shop } = useShop();
  // Sales may have come in since the list of shops was read.
  const { data: fresh = shop } = useBank<Shop>(`/merchants/${shop.id}`);
  const [most] = useState(order.refundableAmount);
  const [part, setPart] = useState<"ALL" | "SOME">("ALL");
  const [typed, setTyped] = useState(0);
  const [reason, setReason] = useState("");
  const send = useMoneyRequest(shop.id);
  const { busy, error, run } = useAction();
  const balance = toNumber(fresh.availableBalance);
  const amount = part === "ALL" ? most : typed;
  return (
    <Dialog title={`Hoàn tiền đơn ${order.orderId}`} onClose={onClose}>
      <form className="space-y-4" onSubmit={(e) => {
        e.preventDefault();
        void run(async () => {
          await send("/refunds", { paymentId: order.id, amount, reason: reason.trim() });
          onClose();
        });
      }}>
        <Chips label="Hoàn bao nhiêu" value={part} onChange={setPart} options={[["ALL", most < order.amount ? "Hoàn hết phần còn lại" : "Hoàn toàn bộ"], ["SOME", "Hoàn một phần"]]} />
        {part === "SOME" && <AmountField label="Số tiền hoàn" value={typed} onChange={setTyped} hint={`Tối đa ${vnd(most)}`} />}
        <Field label="Lý do" maxLength={140} value={reason} onChange={(e) => setReason(e.target.value)} />
        <Facts items={[
          ["Trừ từ", `Ví cửa hàng, còn ${vnd(balance)}`],
          ["Khách nhận", "Vào tài khoản đã trả"],
          ["Phí cổng đã thu", "Không hoàn lại"],
        ]} />
        {amount > most && <p role="alert" className="text-sm text-negative">Chỉ còn hoàn được tối đa {vnd(most)}.</p>}
        {amount <= most && amount > balance && <Notice tone="warning">Ví cửa hàng không đủ tiền để hoàn khoản này, vì tiền đã chuyển về ngân hàng. Bạn hoàn được khi có đơn mới.</Notice>}
        <Problem error={error} />
        <Button type="submit" className="w-full" busy={busy} disabled={!amount || amount > most || amount > balance || !reason.trim()}>Hoàn {vnd(amount)}</Button>
      </form>
    </Dialog>
  );
}
