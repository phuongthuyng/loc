"use client";

import { Plus } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { CopyButton } from "@/components/copy-button";
import { PageTitle } from "@/components/shell";
import { OrderBadge } from "@/components/shop/orders";
import { Table } from "@/components/table";
import { ButtonLink, Chips, Empty, Loading, Panel, Problem } from "@/components/ui";
import { shortTime } from "@/lib/format";
import { vnd } from "@/lib/money";
import { orderState } from "@/lib/orders";
import { useOrders, useShop } from "@/lib/use-shop";

export function Links() {
  const { may } = useShop();
  const [filter, setFilter] = useState<"OPEN" | "EXPIRED" | "ALL">("OPEN");
  const { data, error } = useOrders();
  const links = data?.filter((order) => filter === "ALL" || orderState(order) === filter);
  return (
    <>
      <PageTitle action={may("CREATE_PAYMENT") && <ButtonLink href="/shop/links/new"><Plus size={18} aria-hidden /> Tạo link thanh toán</ButtonLink>}>Link thanh toán</PageTitle>
      <Panel>
        <p className="mb-4 text-sm text-ink-2">Mỗi đơn có một link riêng và chỉ trả được một lần, kể cả đơn website của bạn tạo qua API.</p>
        <div className="mb-4"><Chips label="Trạng thái" value={filter} onChange={setFilter} options={[["OPEN", "Đang mở"], ["EXPIRED", "Hết hạn"], ["ALL", "Tất cả"]]} /></div>
        <Problem error={error} />
        {!links ? !error && <Loading rows={4} /> : !links.length ? <Empty>Chưa có link nào ở mục này.</Empty> : (
          <Table rows={links} id={(order) => order.id} columns={[
            { name: "Tên khoản thu", cell: (order) => <Link href={`/shop/orders/${order.id}`} className="hover:text-brand hover:underline">{order.description ?? `Đơn ${order.orderId}`}</Link> },
            { name: "Số tiền", right: true, cell: (order) => vnd(order.amount) },
            { name: "Hạn trả", hide: "md", cell: (order) => <span className="whitespace-nowrap">{shortTime(order.expiresAt)}</span> },
            { name: "Trạng thái", hide: "sm", cell: (order) => <OrderBadge order={order} /> },
            { name: "Đường dẫn", cell: (order) => orderState(order) === "OPEN" ? <CopyButton text={order.checkoutUrl} label="Sao chép" /> : "Đã đóng" },
          ]} />
        )}
      </Panel>
    </>
  );
}
