"use client";

import { Download } from "lucide-react";
import { columns, PageTitle } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, ButtonLink, Facts, Loading, Notice, Panel, Problem } from "@/components/ui";
import { csv, downloadCsv } from "@/lib/csv";
import { date, dateTime } from "@/lib/format";
import { bankName } from "@/lib/labels";
import { vnd } from "@/lib/money";
import { SETTLEMENT_STATUS } from "@/lib/orders";
import type { Settlement, SettlementItem } from "@/lib/types";
import { useShopData } from "@/lib/use-shop";

const KINDS = { PAYMENT: "Đơn đã trả", REFUND: "Hoàn cho khách", ADJUSTMENT: "Lộc điều chỉnh" };

/** What an item adds to the payout. Adjustments already carry their sign. */
const effect = (item: SettlementItem) => (item.sourceType === "REFUND" ? -item.amount : item.amount - item.fee);

export function PayoutDetail({ id }: { id: string }) {
  const { data, error } = useShopData<{ settlement: Settlement; items: SettlementItem[] }>(`/settlements/${encodeURIComponent(id)}`);
  const back = <ButtonLink href="/shop/payouts" variant="outline">Về Tiền về</ButtonLink>;
  if (!data) return <><PageTitle action={back}>Kỳ tiền về</PageTitle>{error ? <Problem error={error} /> : <Loading />}</>;

  const { settlement: s, items } = data;
  const name = (item: SettlementItem) => item.orderCode ?? item.reason ?? KINDS[item.sourceType];
  return (
    <>
      <PageTitle badge={<Badge tone={SETTLEMENT_STATUS[s.status].tone}>{SETTLEMENT_STATUS[s.status].text}</Badge>} action={
        <div className="flex flex-wrap gap-3">
          {back}
          <Button variant="outline" onClick={() => downloadCsv(csv(
            ["Mã đơn", "Khoản", "Số tiền", "Phí", "Về tài khoản"], items.map((item) => [name(item), KINDS[item.sourceType], item.amount, item.fee, effect(item)]),
          ), `ky-${s.periodDate}.csv`)}><Download size={18} aria-hidden /> Tải cho Excel</Button>
        </div>
      }>Kỳ {date(s.periodDate)}</PageTitle>
      <div className={columns}>
        <Panel title={`${items.length} khoản trong kỳ`}>
          <Table rows={items.map((item, i) => ({ ...item, key: String(i) }))} id={(item) => item.key} columns={[
            { name: "Mã đơn", cell: name },
            { name: "Khoản", hide: "sm", cell: (item) => KINDS[item.sourceType] },
            { name: "Số tiền", right: true, hide: "md", cell: (item) => vnd(item.amount) },
            { name: "Phí", right: true, hide: "md", cell: (item) => vnd(item.fee) },
            { name: "Về tài khoản", right: true, cell: (item) => vnd(effect(item)) },
          ]} />
        </Panel>
        <div className="grid min-w-0 gap-4 lg:gap-6">
          <Panel title="Tiền về được tính thế nào">
            <Facts items={[
              ["Đơn đã khớp sao kê", vnd(s.gross)],
              ["Phí cổng", vnd(-s.fee)],
              ["Hoàn cho khách", vnd(-s.refund)],
              s.adjustment !== 0 && ["Lộc điều chỉnh", vnd(s.adjustment)],
              ["Tiền về tài khoản", vnd(s.net)],
            ]} />
          </Panel>
          <Panel title="Thông tin">
            <Facts items={[
              ["Mã kỳ", s.reference],
              ["Nơi nhận", s.toBank ? `${bankName(s.toBank)} · ${s.toAccountNo}` : "Chưa chuyển"],
              ["Tiền về lúc", s.paidAt ? dateTime(s.paidAt) : "Chưa về"],
            ]} />
          </Panel>
          {s.status === "HELD" && <Notice tone="warning">Có khoản chưa khớp sao kê nên Lộc giữ kỳ này lại để kiểm tra.</Notice>}
          {s.status === "FAILED" && <Notice tone="warning">Ngân hàng nhận từ chối. Tiền vẫn ở ví cửa hàng, Lộc sẽ chuyển lại.</Notice>}
        </div>
      </div>
    </>
  );
}
