import { ArrowLeft } from "lucide-react";
import { useState } from "react";
import { useParams } from "react-router";
import { LoadFailure } from "@/components/failure";
import { ProposeDialog } from "@/components/propose";
import { columns, Page, stack } from "@/components/shell";
import { Table } from "@/components/table";
import { Timeline } from "@/components/timeline";
import { Badge, Button, ButtonLink, Chips, Facts, Loading, Notice, Panel, Stat } from "@/components/ui";
import { useApi } from "@/lib/api";
import { count, date, shortTime, vnd } from "@/lib/format";
import { bankName, SETTLEMENT_STATUS } from "@/lib/labels";
import { useMay } from "@/lib/session";
import type { Settlement, SettlementDetail, SettlementStatus } from "@/lib/types";

const FILTERS = {
  ALL: { name: "Tất cả", statuses: null },
  WAITING: { name: "Cần xem", statuses: ["CALCULATED", "HELD", "FAILED"] },
  MOVING: { name: "Đang chuyển", statuses: ["APPROVED", "PROCESSING", "UNKNOWN", "RETRYING"] },
  PAID: { name: "Đã trả", statuses: ["PAID"] },
} satisfies Record<string, { name: string; statuses: SettlementStatus[] | null }>;
type Filter = keyof typeof FILTERS;

export function PayoutsPage() {
  const [filter, setFilter] = useState<Filter>("ALL");
  const { data, error } = useApi<Settlement[]>("/settlements?limit=200");
  const matching = (name: Filter) => {
    const statuses: SettlementStatus[] | null = FILTERS[name].statuses;
    return data?.filter((payout) => !statuses || statuses.includes(payout.status));
  };
  const tile = (name: Filter) => {
    const payouts = matching(name);
    return { value: payouts ? vnd(payouts.reduce((sum, payout) => sum + payout.net, 0)) : "…", text: payouts && `${count(payouts.length)} kỳ` };
  };
  return (
    <Page title="Tiền về cửa hàng" needs="VIEW_SETTLEMENTS" action={<ButtonLink to="/merchants" variant="outline"><ArrowLeft size={18} aria-hidden /> Về cửa hàng</ButtonLink>}>
      <div className={stack}>
        <div className="grid gap-4 sm:grid-cols-3 lg:gap-6">
          <Stat name="Cần xem" {...tile("WAITING")} />
          <Stat name="Đang chuyển" {...tile("MOVING")} />
          <Stat name="Đã trả" {...tile("PAID")} />
        </div>
        <Panel>
          <Chips label="Lọc kỳ tiền về" value={filter} onChange={setFilter} options={(Object.keys(FILTERS) as Filter[]).map((name) => [name, FILTERS[name].name])} />
          <Table
            rows={matching(filter)} error={error} id={(payout) => payout.id} to={(payout) => `/merchants/payouts/${payout.id}`} empty="Không có kỳ tiền về nào."
            columns={[
              { name: "Cửa hàng", cell: (payout) => payout.merchantName },
              { name: "Ngày bán", hide: "sm", cell: (payout) => date(payout.periodDate) },
              { name: "Bán được", right: true, hide: "md", cell: (payout) => vnd(payout.gross) },
              { name: "Phí", right: true, hide: "md", cell: (payout) => vnd(payout.fee) },
              { name: "Thực nhận", right: true, cell: (payout) => vnd(payout.net) },
              { name: "Trạng thái", cell: (payout) => <Badge label={SETTLEMENT_STATUS[payout.status]} /> },
            ]}
          />
          {data?.length === 200 && <p className="mt-4 text-caption text-ink-2">Danh sách và các tổng tính trên 200 kỳ mới nhất.</p>}
        </Panel>
      </div>
    </Page>
  );
}

export function PayoutPage() {
  const { id } = useParams();
  const { data, error } = useApi<SettlementDetail>(`/settlements/${id}`);
  return (
    <Page
      title={data?.settlement.merchantName ?? "Tiền về cửa hàng"} needs="VIEW_SETTLEMENTS" badge={data && <Badge label={SETTLEMENT_STATUS[data.settlement.status]} />}
      action={<ButtonLink to="/merchants/payouts" variant="outline"><ArrowLeft size={18} aria-hidden /> Về danh sách</ButtonLink>}
    >
      {data ? <Payout {...data} /> : error ? <LoadFailure error={error} /> : <Loading />}
    </Page>
  );
}

const SOURCES = { PAYMENT: "Đơn hàng", REFUND: "Hoàn tiền", ADJUSTMENT: "Điều chỉnh" };

const ACTIONS = {
  hold: { title: "Giữ lại kỳ này", text: "Tiền chưa chuyển đi cho tới khi hai người đồng ý trả.", action: "Giữ lại", done: "Đã giữ lại", danger: false },
  cancellation: { title: "Huỷ kỳ này", text: "Các đơn trong kỳ này được tính lại vào kỳ sau.", action: "Huỷ kỳ", done: "Đã huỷ kỳ", danger: true },
  "payout-request": { title: "Đề nghị trả tiền", text: "Quản trị duyệt xong thì Lộc mới gửi lệnh cho ngân hàng.", action: "Gửi yêu cầu", done: undefined, danger: false },
};

function Payout({ settlement: payout, items, history }: SettlementDetail) {
  const may = useMay();
  const [action, setAction] = useState<keyof typeof ACTIONS>();
  const manage = may("MANAGE_SETTLEMENTS");
  const payable = ["CALCULATED", "HELD", "FAILED"].includes(payout.status);
  const cancellable = ["CALCULATED", "HELD"].includes(payout.status);
  return (
    <div className={columns}>
      <div className={stack}>
        <Panel title={`Kỳ ${date(payout.periodDate)}`}>
          <Facts
            items={[
              ["Bán được", vnd(payout.gross)],
              ["Phí", vnd(-payout.fee)],
              ["Hoàn tiền", vnd(-payout.refund)],
              ["Điều chỉnh", vnd(payout.adjustment)],
              ["Thực nhận", <span className="text-lg font-bold">{vnd(payout.net)}</span>],
              ["Mã lệnh", payout.reference],
              payout.toBank ? ["Tài khoản nhận", `${bankName(payout.toBank)} ${payout.toAccountNo}`] : null,
              payout.failureCode ? ["Lý do", payout.failureCode] : null,
            ]}
          />
        </Panel>
        <Panel title={`Gồm ${count(items.length)} khoản`}>
          <Table
            rows={items.map((item, i) => ({ ...item, key: String(i) }))} id={(item) => item.key} empty="Kỳ này không còn khoản nào."
            columns={[
              { name: "Khoản", cell: (item) => item.orderCode ?? item.reason ?? SOURCES[item.sourceType] },
              { name: "Loại", hide: "sm", cell: (item) => SOURCES[item.sourceType] },
              { name: "Phí", right: true, hide: "sm", cell: (item) => vnd(item.fee) },
              { name: "Số tiền", right: true, cell: (item) => vnd(item.sourceType === "REFUND" ? -item.amount : item.amount) },
            ]}
          />
        </Panel>
      </div>
      <div className={stack}>
        <Panel title="Diễn biến">
          <Timeline
            steps={history.map((change, i) => ({
              title: change.toStatus === "CALCULATED" ? "Đã tính tiền" : SETTLEMENT_STATUS[change.toStatus].text,
              text: [shortTime(change.createdAt), change.staffName, change.reason].filter(Boolean).join(", "),
              state: i === history.length - 1 && !["PAID", "CANCELLED"].includes(change.toStatus) ? "current" : "done",
            }))}
          />
        </Panel>
        {payable && (
          <Panel title="Quyết định">
            <div className="grid gap-3">
              <Notice tone="warning">Kỳ này không tự trả. Xem lại số tiền, tài khoản nhận và dòng lệch trước khi đề nghị.</Notice>
              {manage && <Button onClick={() => setAction("payout-request")}>Đề nghị trả {vnd(payout.net)}</Button>}
              {payout.status === "CALCULATED" && may("HOLD_SETTLEMENTS") && <Button variant="outline" onClick={() => setAction("hold")}>Giữ lại</Button>}
              {cancellable && manage && <Button variant="outline" onClick={() => setAction("cancellation")}>Huỷ kỳ này</Button>}
            </div>
          </Panel>
        )}
      </div>
      {action && <ProposeDialog {...ACTIONS[action]} path={`/settlements/${payout.id}/${action}`} body={(reason) => ({ reason })} onClose={() => setAction(undefined)} />}
    </div>
  );
}
