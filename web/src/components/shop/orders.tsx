import Link from "next/link";
import { Table, type Column } from "@/components/table";
import { Badge } from "@/components/ui";
import { shortTime } from "@/lib/format";
import { vnd } from "@/lib/money";
import { METHODS, ORDER_STATES, orderState } from "@/lib/orders";
import type { Order } from "@/lib/types";

export function OrderBadge({ order }: { order: Order }) {
  const { text, tone } = ORDER_STATES[orderState(order)];
  return <Badge tone={tone}>{text}</Badge>;
}

const COLUMNS: Column<Order>[] = [
  {
    name: "Mã đơn",
    cell: (order) => (
      <>
        <Link href={`/shop/orders/${order.id}`} className="hover:text-brand hover:underline">{order.orderId}</Link>
        <div className="text-caption font-normal text-ink-3 sm:hidden">{shortTime(order.createdAt)}</div>
      </>
    ),
  },
  { name: "Nội dung", hide: "md", cell: (order) => <span className="line-clamp-2 [overflow-wrap:anywhere]">{order.description ?? "Không ghi"}</span> },
  { name: "Hình thức", hide: "md", cell: (order) => (order.lastAttempt ? METHODS[order.lastAttempt.method] : "Chưa chọn") },
  { name: "Thời gian", hide: "sm", cell: (order) => <span className="whitespace-nowrap">{shortTime(order.createdAt)}</span> },
  { name: "Số tiền", right: true, cell: (order) => vnd(order.amount) },
  { name: "Trạng thái", cell: (order) => <OrderBadge order={order} /> },
];

export const OrderTable = ({ orders }: { orders: Order[] }) => <Table columns={COLUMNS} rows={orders} id={(order) => order.id} />;
