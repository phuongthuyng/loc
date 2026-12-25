"use client";

import { Download } from "lucide-react";
import { useState } from "react";
import { PageTitle } from "@/components/shell";
import { OrderTable } from "@/components/shop/orders";
import { Button, Chips, Empty, Loading, Panel, Problem } from "@/components/ui";
import { csv, downloadCsv } from "@/lib/csv";
import { dateTime, dayOf } from "@/lib/format";
import { METHODS, ORDER_STATES, orderState, type OrderState } from "@/lib/orders";
import type { Order } from "@/lib/types";
import { ORDER_LIMIT, useOrders } from "@/lib/use-shop";

const FILTERS = {
  ALL: ["Tất cả", null],
  PAID: ["Thành công", ["PAID"]],
  OPEN: ["Chờ trả", ["OPEN", "WAITING"]],
  REFUNDED: ["Hoàn tiền", ["REFUNDING", "PARTLY_REFUNDED", "REFUNDED"]],
  EXPIRED: ["Hết hạn", ["EXPIRED"]],
} as const satisfies Record<string, readonly [string, readonly OrderState[] | null]>;

type Filter = keyof typeof FILTERS;

const exportOrders = (orders: Order[]) => downloadCsv(csv(
  ["Mã đơn", "Nội dung", "Hình thức", "Tạo lúc", "Trả lúc", "Số tiền", "Phí", "Trạng thái"],
  orders.map((o) => [
    o.orderId, o.description ?? "", o.lastAttempt ? METHODS[o.lastAttempt.method] : "", dateTime(o.createdAt), o.paidAt ? dateTime(o.paidAt) : "",
    o.amount, o.feeAmount ?? 0, ORDER_STATES[orderState(o)].text,
  ]),
), `giao-dich-${dayOf(new Date())}.csv`);

export function Orders() {
  const [filter, setFilter] = useState<Filter>("ALL");
  const { data, error } = useOrders();
  const states: readonly OrderState[] | null = FILTERS[filter][1];
  const orders = data?.filter((order) => !states || states.includes(orderState(order)));
  return (
    <>
      <PageTitle action={<Button variant="outline" disabled={!orders?.length} onClick={() => exportOrders(orders!)}><Download size={18} aria-hidden /> Tải cho Excel</Button>}>Giao dịch</PageTitle>
      <Panel>
        <div className="mb-4"><Chips label="Trạng thái" value={filter} onChange={setFilter} options={Object.entries(FILTERS).map(([code, [name]]) => [code as Filter, name] as const)} /></div>
        <Problem error={error} />
        {orders ? orders.length ? <OrderTable orders={orders} /> : <Empty>Chưa có đơn nào ở mục này.</Empty> : !error && <Loading rows={6} />}
        {data?.length === ORDER_LIMIT && <p className="mt-4 text-sm text-ink-2">Đang hiện {ORDER_LIMIT} đơn mới nhất.</p>}
      </Panel>
    </>
  );
}
