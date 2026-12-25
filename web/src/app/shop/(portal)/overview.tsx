"use client";

import { Plus } from "lucide-react";
import Link from "next/link";
import { BarChart } from "@/components/bar-chart";
import { columns, PageTitle, stack } from "@/components/shell";
import { OrderTable } from "@/components/shop/orders";
import { Stat } from "@/components/shop/stat";
import { ButtonLink, Empty, linkClass, Loading, Panel, Problem, Progress } from "@/components/ui";
import { date } from "@/lib/format";
import { vnd } from "@/lib/money";
import { METHODS } from "@/lib/orders";
import type { Sales, UpcomingSettlement } from "@/lib/types";
import { useOrders, useShop, useShopData } from "@/lib/use-shop";

export function ShopOverview() {
  const { shop, may } = useShop();
  const { data: sales, error } = useShopData<Sales>("/payment-requests/summary", { refreshInterval: 15_000 });
  const { data: upcoming } = useShopData<UpcomingSettlement>(may("VIEW_SETTLEMENTS") ? "/settlements/upcoming" : null);
  const { data: orders } = useOrders();
  const [yesterday, today] = sales?.days.slice(-2) ?? [];
  const total = sales?.methods.reduce((sum, method) => sum + method.amount, 0) ?? 0;
  return (
    <>
      <PageTitle action={may("CREATE_PAYMENT") && <ButtonLink href="/shop/links/new"><Plus size={18} aria-hidden /> Tạo link thanh toán</ButtonLink>}>{shop.name}</PageTitle>
      <div className={stack}>
        <Problem error={error} />
        <div className="grid gap-4 sm:grid-cols-2 lg:gap-6 xl:auto-cols-fr xl:grid-flow-col">
          <Stat name="Doanh thu hôm nay" value={today && vnd(today.amount)} text={yesterday && `Hôm qua ${vnd(yesterday.amount)}`} />
          <Stat name="Đơn đã trả hôm nay" value={today && String(today.orders)} text={sales && `${sales.createdToday} đơn tạo hôm nay`} />
          {may("VIEW_SETTLEMENTS") && (
            <>
              <Stat name="Chờ về tài khoản" value={upcoming && vnd(upcoming.net)} text="Đã khớp sao kê, trừ phí và tiền hoàn" />
              <Stat name="Chờ khớp sao kê" value={upcoming && vnd(upcoming.waitingForStatement)} text="Vào kỳ sau khi ngân hàng xác nhận" />
            </>
          )}
        </div>
        <div className={columns}>
          <Panel title="Doanh thu 7 ngày (triệu đồng)">
            {sales ? <BarChart bars={sales.days.map((day, i) => ({ key: day.date, name: date(day.date), label: i === sales.days.length - 1 ? "Hôm nay" : date(day.date).slice(0, 5), amount: day.amount }))} /> : <Loading />}
          </Panel>
          <Panel title="Khách trả bằng gì">
            {!sales ? <Loading rows={2} /> : !total ? <Empty>Chưa có đơn nào được trả trong 7 ngày qua.</Empty> : (
              <ul className="space-y-5">
                {sales.methods.map(({ method, amount }) => {
                  const share = Math.round((amount / total) * 100);
                  return (
                    <li key={method}>
                      <div className="mb-2 flex justify-between text-sm"><span className="font-semibold">{METHODS[method]}</span><span className="text-ink-2">{share}%</span></div>
                      <Progress percent={share} label={METHODS[method]} />
                    </li>
                  );
                })}
              </ul>
            )}
          </Panel>
        </div>
        <Panel title="Giao dịch mới" action={!!orders?.length && <Link href="/shop/orders" className={linkClass}>Xem tất cả</Link>}>
          {!orders ? <Loading /> : orders.length ? <OrderTable orders={orders.slice(0, 5)} /> : <Empty>Chưa có giao dịch nào. Tạo link thanh toán rồi gửi cho khách để nhận khoản đầu tiên.</Empty>}
        </Panel>
      </div>
    </>
  );
}
