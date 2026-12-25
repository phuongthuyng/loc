"use client";

import { Check, Undo2 } from "lucide-react";
import { useState } from "react";
import { CopyButton } from "@/components/copy-button";
import { Qr } from "@/components/qr";
import { columns, PageTitle, stack } from "@/components/shell";
import { OrderBadge } from "@/components/shop/orders";
import { Table } from "@/components/table";
import { Badge, Button, ButtonLink, Dialog, Facts, Loading, Notice, Panel, Problem, useAction } from "@/components/ui";
import { bank, reloadAll } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { vnd } from "@/lib/money";
import { isRunning, METHODS, orderState, REFUND_STATUS } from "@/lib/orders";
import type { Order } from "@/lib/types";
import { useMoneyRequest } from "@/lib/use-money-request";
import { useShop, useShopData } from "@/lib/use-shop";
import { RefundDialog } from "./refund";

const DAY = 24 * 60;

export function OrderDetail({ id }: { id: string }) {
  const { may } = useShop();
  const [refunding, setRefunding] = useState(false);
  const { data: order, error } = useShopData<Order>(`/payment-requests/${encodeURIComponent(id)}`, {
    refreshInterval: (latest) => (latest && (latest.status === "PENDING" || latest.refunds.some((refund) => isRunning(refund.status))) ? 3000 : 0),
  });
  if (!order) return <><PageTitle action={<ButtonLink href="/shop/orders" variant="outline">Về Giao dịch</ButtonLink>}>Đơn hàng</PageTitle>{error ? <Problem error={error} /> : <Loading />}</>;

  const paid = order.status === "SUCCEEDED";
  return (
    <>
      <PageTitle badge={<OrderBadge order={order} />} action={
        <div className="no-print flex flex-wrap gap-3">
          <ButtonLink href="/shop/orders" variant="outline">Về Giao dịch</ButtonLink>
          {paid && <Button variant="outline" onClick={() => window.print()}>In biên lai</Button>}
          {may("REFUND") && order.refundableAmount > 0 && <Button onClick={() => setRefunding(true)}><Undo2 size={18} aria-hidden /> Hoàn tiền</Button>}
        </div>
      }>Đơn {order.orderId}</PageTitle>
      <div className={columns}>
        <div className={stack}>
          <Panel>
            <p className="text-sm text-ink-2">{paid ? "Khách đã trả" : "Cần thanh toán"}</p>
            <p className="mb-2 text-amount font-bold tracking-tight tabular-nums">{vnd(order.amount)}</p>
            {paid && <Facts items={[
              ["Phí cổng", vnd(-(order.feeAmount ?? 0))],
              ["Vào ví cửa hàng", vnd(order.amount - (order.feeAmount ?? 0))],
              order.refundableAmount < order.amount && ["Còn có thể hoàn", vnd(order.refundableAmount)],
            ]} />}
          </Panel>
          {!paid && <LinkPanel order={order} />}
          {order.refunds.length > 0 && (
            <Panel title="Các lần hoàn tiền">
              <Table rows={order.refunds} id={(refund) => refund.id} columns={[
                { name: "Lý do", cell: (refund) => refund.reason ?? "Không ghi" },
                { name: "Thời gian", hide: "sm", cell: (refund) => dateTime(refund.createdAt) },
                { name: "Số tiền", right: true, cell: (refund) => vnd(refund.amount) },
                { name: "Trạng thái", cell: (refund) => <Badge tone={REFUND_STATUS[refund.status].tone}>{REFUND_STATUS[refund.status].text}</Badge> },
              ]} />
              {order.refunds.some((refund) => refund.status === "FAILED") && <div className="mt-4"><Notice tone="warning">Lần không hoàn được đã trả tiền về ví cửa hàng. Bạn có thể hoàn lại lần nữa.</Notice></div>}
            </Panel>
          )}
        </div>
        <div className={stack}>
          <Panel title="Diễn biến"><History order={order} /></Panel>
          <Panel title="Thông tin">
            <Facts items={[
              ["Nội dung", order.description ?? "Không ghi"],
              ["Hình thức", order.lastAttempt ? METHODS[order.lastAttempt.method] : "Khách chưa chọn"],
              order.lastAttempt && ["Mã giao dịch", order.lastAttempt.reference],
              order.status === "PENDING" && ["Hạn trả", dateTime(order.expiresAt)],
            ]} />
          </Panel>
        </div>
      </div>
      {refunding && <RefundDialog order={order} onClose={() => setRefunding(false)} />}
    </>
  );
}

function LinkPanel({ order }: { order: Order }) {
  const { shop, may } = useShop();
  const { busy, error, run } = useAction();
  const [closing, setClosing] = useState(false);
  const send = useMoneyRequest(shop.id);
  const state = orderState(order);

  if (state === "WAITING") return <Notice tone="warning">Khách đang trả đơn này. Trang tự cập nhật khi ngân hàng báo kết quả.</Notice>;
  if (state === "EXPIRED") {
    return (
      <Panel title="Link thanh toán đã hết hạn">
        <p className="mb-4 text-sm text-ink-2">Khách không trả được nữa. Mở lại thì đường link cũ dùng được thêm 24 giờ.</p>
        <Problem error={error} />
        {may("CREATE_PAYMENT") && (
          <Button busy={busy} onClick={() => run(() => send("/payment-requests", {
            orderId: order.orderId, amount: order.amount, currency: "VND", description: order.description, expiresInMinutes: DAY,
          }))}>Mở lại link</Button>
        )}
      </Panel>
    );
  }
  return (
    <Panel title="Gửi link này cho khách" className="no-print">
      <div className="grid items-center gap-6 sm:grid-cols-[180px_minmax(0,1fr)]">
        <Qr content={order.checkoutUrl} label="Mã QR mở trang thanh toán" className="mx-auto w-full max-w-[180px]" />
        <div className="space-y-4">
          <p className="rounded-md bg-page p-3 text-sm break-all">{order.checkoutUrl}</p>
          <div className="flex flex-wrap gap-3">
            <CopyButton text={order.checkoutUrl} label="Sao chép link" />
            {may("CREATE_PAYMENT") && <Button variant="outline" onClick={() => setClosing(true)}>Tắt link</Button>}
          </div>
          <p className="text-caption text-ink-2">Quét mã này để mở trang thanh toán. Khách chọn trả bằng VietQR hoặc tài khoản Lộc ở đó.</p>
        </div>
      </div>
      {closing && (
        <Dialog title="Tắt link thanh toán?" onClose={() => setClosing(false)}>
          <p className="mb-4 text-sm text-ink-2">Khách mở link sẽ thấy đơn đã hết hạn. Bạn mở lại được bất cứ lúc nào.</p>
          <Problem error={error} />
          <Button className="mt-4 w-full" variant="danger" busy={busy} onClick={() => run(async () => {
            await bank(`/payment-requests/${order.id}/expiry`, { method: "POST", shop: shop.id });
            await reloadAll();
            setClosing(false);
          })}>Tắt link</Button>
        </Dialog>
      )}
    </Panel>
  );
}

function History({ order }: { order: Order }) {
  const steps: [string, string][] = [["Tạo yêu cầu thanh toán", order.createdAt]];
  if (order.paidAt) steps.push(["Đã nhận tiền của khách", order.paidAt]);
  for (const refund of order.refunds) steps.push([`Hoàn ${vnd(refund.amount)}`, refund.createdAt]);
  return (
    <ol>
      {steps.map(([name, at], i) => (
        <li key={i} className="flex gap-3">
          <span className="flex flex-col items-center">
            <span className="grid size-6 shrink-0 place-items-center rounded-full bg-brand text-white"><Check size={14} aria-hidden /></span>
            {i < steps.length - 1 && <span className="w-0.5 flex-1 bg-brand" />}
          </span>
          <span className="pb-4 text-sm"><span className="block font-semibold">{name}</span><span className="block text-ink-2">{dateTime(at)}</span></span>
        </li>
      ))}
    </ol>
  );
}
