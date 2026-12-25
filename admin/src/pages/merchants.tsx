import { useState } from "react";
import { Link, useParams } from "react-router";
import { ProposeDialog } from "@/components/propose";
import { columns, Page } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, ButtonLink, Chips, Choices, Facts, Field, linkClass, Notice, Panel, Side } from "@/components/ui";
import { useApi } from "@/lib/api";
import { count, date, dayOf, percent, vnd } from "@/lib/format";
import { bankName, MERCHANT_STATUS } from "@/lib/labels";
import { useMay } from "@/lib/session";
import type { Merchant, MerchantStatus } from "@/lib/types";

type Filter = "ALL" | "ACTIVE" | "SUSPENDED" | "WAITING";

const FILTERS: Record<Filter, { name: string; statuses: MerchantStatus[] }> = {
  ALL: { name: "Tất cả", statuses: ["ACTIVE", "SUSPENDED", "PENDING_REVIEW", "CHANGES_REQUESTED", "REJECTED"] },
  ACTIVE: { name: "Đang hoạt động", statuses: ["ACTIVE"] },
  SUSPENDED: { name: "Tạm khoá", statuses: ["SUSPENDED"] },
  WAITING: { name: "Chờ duyệt", statuses: ["PENDING_REVIEW", "CHANGES_REQUESTED"] },
};

export function MerchantsPage() {
  const { id } = useParams();
  const may = useMay();
  const [filter, setFilter] = useState<Filter>("ALL");
  const { data, error } = useApi<Merchant[]>("/merchants?limit=200");
  const matching = (name: Filter) => data?.filter((shop) => FILTERS[name].statuses.includes(shop.status));
  const chosen = data?.find((shop) => shop.id === id);
  return (
    <Page title="Cửa hàng" needs="VIEW_MERCHANTS" action={may("VIEW_SETTLEMENTS") && <ButtonLink to="/merchants/payouts" variant="outline">Tiền về cửa hàng</ButtonLink>}>
      <div className={columns}>
        <Panel>
          <Chips
            label="Lọc cửa hàng" value={filter} onChange={setFilter}
            options={(Object.keys(FILTERS) as Filter[]).map((name) => [name, `${FILTERS[name].name}${data ? `, ${count(matching(name)!.length)}` : ""}`])}
          />
          <Table
            rows={matching(filter)} error={error} id={(shop) => shop.id} selected={chosen?.id} to={(shop) => `/merchants/${shop.id}`} empty="Không có cửa hàng nào."
            columns={[
              { name: "Cửa hàng", cell: (shop) => shop.name },
              { name: "Mở từ", hide: "sm", cell: (shop) => date(dayOf(shop.createdAt)) },
              { name: "Phí", right: true, hide: "sm", cell: (shop) => percent(shop.feeRate) },
              { name: "Trạng thái", cell: (shop) => <Badge label={MERCHANT_STATUS[shop.status]} /> },
            ]}
          />
          {data?.length === 200 && <p className="mt-4 text-caption text-ink-2">Chỉ hiện 200 cửa hàng đầu tiên.</p>}
        </Panel>
        <Side chosen={chosen?.id}>
          {chosen ? <Shop key={chosen.id} shop={chosen} /> : <Panel><p className="text-sm text-ink-2">Chọn một cửa hàng để xem hồ sơ.</p></Panel>}
          <Panel title="Kết nối của cửa hàng">
            <p className="text-sm text-ink-2">Thông báo Lộc gửi tới máy chủ của cửa hàng mà không tới nơi.</p>
            <Link to="/merchants/webhooks" className={`${linkClass} mt-2 inline-block text-sm`}>Xem thông báo lỗi</Link>
          </Panel>
        </Side>
      </div>
    </Page>
  );
}

function Shop({ shop }: { shop: Merchant }) {
  const may = useMay();
  const [dialog, setDialog] = useState<"status" | "adjustment">();
  const close = () => setDialog(undefined);
  const active = shop.status === "ACTIVE";
  const switchable = (active || shop.status === "SUSPENDED") && may("SUSPEND_MERCHANTS");
  return (
    <Panel title={shop.name} action={<Badge label={MERCHANT_STATUS[shop.status]} />}>
      <Facts
        items={[
          ["Mã số thuế", shop.taxCode ?? "Chưa có"],
          ["Người đại diện", shop.representative ?? "Chưa có"],
          ["Tiền về", shop.payoutAccount ? `${bankName(shop.payoutAccount.bank)} ${shop.payoutAccount.accountNo}` : "Chưa có tài khoản"],
          ["Trang web", shop.website ?? "Không có"],
          ["Phí", percent(shop.feeRate)],
          shop.reviewNote ? ["Ghi chú gần nhất", shop.reviewNote] : null,
        ]}
      />
      <div className="mt-3 grid gap-3">
        {switchable && active && <Notice tone="warning">Tạm khoá thì cửa hàng không nhận thanh toán mới. Tiền đã nhận vẫn được giữ nguyên.</Notice>}
        {switchable && <Button variant={active ? "danger" : "primary"} onClick={() => setDialog("status")}>{active ? "Tạm khoá cổng" : "Mở lại cổng"}</Button>}
        {active && may("MANAGE_SETTLEMENTS") && <Button variant="outline" onClick={() => setDialog("adjustment")}>Điều chỉnh tiền</Button>}
      </div>
      {dialog === "status" && (
        <ProposeDialog
          title={active ? `Tạm khoá ${shop.name}` : `Mở lại ${shop.name}`} text="Cần Quản trị duyệt trước khi có hiệu lực." danger={active}
          path={`/merchants/${shop.id}/${active ? "suspension" : "reactivation"}`} body={(reason) => ({ reason })} onClose={close}
        />
      )}
      {dialog === "adjustment" && <Adjustment shop={shop} onClose={close} />}
    </Panel>
  );
}

function Adjustment({ shop, onClose }: { shop: Merchant; onClose: () => void }) {
  const [direction, setDirection] = useState<"GIVE" | "TAKE">("GIVE");
  const [amount, setAmount] = useState(0);
  return (
    <ProposeDialog
      title={`Điều chỉnh tiền ${shop.name}`} text="Khoản này đi vào kỳ tiền về kế tiếp, sau khi Quản trị duyệt." path={`/merchants/${shop.id}/adjustments`}
      body={(reason) => ({ amount: direction === "GIVE" ? amount : -amount, reason })} onClose={onClose}
    >
      <Choices label="Hướng" value={direction} onChange={setDirection} options={[{ value: "GIVE", name: "Trả thêm cho cửa hàng" }, { value: "TAKE", name: "Thu lại từ cửa hàng" }]} />
      <Field
        label="Số tiền" inputMode="numeric" autoComplete="off" required placeholder="0" value={amount ? vnd(amount).slice(0, -1) : ""}
        onChange={(e) => setAmount(Number(e.target.value.replace(/\D/g, "").slice(0, 13)))}
      />
    </ProposeDialog>
  );
}
