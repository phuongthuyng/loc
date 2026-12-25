"use client";

import { Download } from "lucide-react";
import Link from "next/link";
import { PageTitle, stack } from "@/components/shell";
import { Stat } from "@/components/shop/stat";
import { Table } from "@/components/table";
import { Badge, Button, Empty, Loading, Notice, Panel, Problem } from "@/components/ui";
import { csv, downloadCsv } from "@/lib/csv";
import { date } from "@/lib/format";
import { bankName } from "@/lib/labels";
import { vnd } from "@/lib/money";
import { SETTLEMENT_STATUS } from "@/lib/orders";
import type { Settlement, UpcomingSettlement } from "@/lib/types";
import { useShop, useShopData } from "@/lib/use-shop";

const exportPayouts = (rows: Settlement[]) => downloadCsv(csv(
  ["Ngày", "Đơn đã trả", "Phí cổng", "Hoàn tiền", "Điều chỉnh", "Về tài khoản", "Trạng thái"],
  rows.map((s) => [date(s.periodDate), s.gross, s.fee, s.refund, s.adjustment, s.net, SETTLEMENT_STATUS[s.status].text]),
), "tien-ve.csv");

export function Payouts() {
  const { shop, may } = useShop();
  const allowed = may("VIEW_SETTLEMENTS");
  const { data: upcoming } = useShopData<UpcomingSettlement>(allowed ? "/settlements/upcoming" : null);
  const { data: rows, error } = useShopData<Settlement[]>(allowed ? "/settlements?limit=100" : null);
  const account = shop.payoutAccount;
  if (!allowed) return <Notice tone="warning">Vai trò của bạn không xem được tiền về của cửa hàng.</Notice>;
  return (
    <>
      <PageTitle action={<Button variant="outline" disabled={!rows?.length} onClick={() => exportPayouts(rows!)}><Download size={18} aria-hidden /> Tải cho Excel</Button>}>Tiền về ngân hàng</PageTitle>
      <div className={stack}>
        <div className="grid gap-4 md:grid-cols-3 lg:gap-6">
          <Stat name="Đang chờ về" value={upcoming && vnd(upcoming.net)} text={upcoming ? `${vnd(upcoming.gross)} đơn đã trả, trừ phí ${vnd(upcoming.fee)} và hoàn ${vnd(upcoming.refund)}` : ""} />
          <Stat name="Chờ khớp sao kê" value={upcoming && vnd(upcoming.waitingForStatement)} text="Khách đã trả, ngân hàng chưa gửi sao kê" />
          <Stat name="Chuyển tới" value={account ? bankName(account.bank) : "Chưa có"} text={account ? account.accountNo : "Thêm tài khoản ở mục Cài đặt"} />
        </div>
        <Panel title="Các kỳ tiền về">
          <Problem error={error} />
          {!rows ? !error && <Loading rows={5} /> : !rows.length ? <Empty>Chưa có kỳ nào. Tiền của mỗi ngày được chuyển sau khi khớp với sao kê ngân hàng.</Empty> : (
            <Table rows={rows} id={(s) => s.id} columns={[
              { name: "Ngày", cell: (s) => <Link href={`/shop/payouts/${s.id}`} className="hover:text-brand hover:underline">{date(s.periodDate)}</Link> },
              { name: "Đơn đã trả", right: true, hide: "md", cell: (s) => vnd(s.gross) },
              { name: "Phí cổng", right: true, hide: "md", cell: (s) => vnd(s.fee) },
              { name: "Hoàn tiền", right: true, hide: "md", cell: (s) => vnd(s.refund) },
              { name: "Về tài khoản", right: true, cell: (s) => vnd(s.net) },
              { name: "Trạng thái", cell: (s) => <Badge tone={SETTLEMENT_STATUS[s.status].tone}>{SETTLEMENT_STATUS[s.status].text}</Badge> },
            ]} />
          )}
          <div className="mt-4"><Notice>Tiền về bằng tổng đơn đã trả, trừ phí cổng và tiền đã hoàn cho khách.</Notice></div>
        </Panel>
      </div>
    </>
  );
}
