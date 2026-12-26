import { ArrowLeft, Search } from "lucide-react";
import { useState } from "react";
import { useParams, useSearchParams } from "react-router";
import { LoadFailure } from "@/components/failure";
import { columns, Page, stack } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, ButtonLink, Chips, Empty, Facts, Field, Loading, Panel, ReasonDialog, useToast } from "@/components/ui";
import { post, reloadAll, useApi } from "@/lib/api";
import { shortTime, vnd } from "@/lib/format";
import { IDENTITY_STATUS, MERCHANT_STATUS, TRANSFER_STATUS, type Label } from "@/lib/labels";
import { useMay } from "@/lib/session";
import type { CustomerDetail, CustomerLine, TransferLine } from "@/lib/types";

const SHOP_ROLES: Record<string, string> = { OWNER: "Chủ cửa hàng", MANAGER: "Quản lý", ACCOUNTANT: "Kế toán", STAFF: "Nhân viên" };

const status = (code: string): Label => (code === "ACTIVE" ? { text: "Đang hoạt động", tone: "positive" } : { text: "Tạm khoá", tone: "negative" });

type Filter = "ALL" | "ACTIVE" | "LOCKED" | "UNVERIFIED";
const FILTERS: (readonly [Filter, string])[] = [["ALL", "Tất cả"], ["ACTIVE", "Đang hoạt động"], ["LOCKED", "Tạm khoá"], ["UNVERIFIED", "Chưa định danh"]];

const BALANCES = { ACCOUNT: "Tài khoản", WALLET: "Ví Lộc", JARS: "Hũ", SAVINGS: "Tiết kiệm" };

export function CustomersPage() {
  const [params, setParams] = useSearchParams();
  const query = params.get("q") ?? "";
  const [text, setText] = useState(query);
  const filter = (params.get("filter") ?? "ALL") as Filter;
  const { data, error } = useApi<CustomerLine[]>(`/customers?filter=${filter}&query=${encodeURIComponent(query)}`);
  const show = (q: string, chosen: Filter) => setParams({ ...(q && { q }), ...(chosen !== "ALL" && { filter: chosen }) });
  return (
    <Page title="Khách hàng" needs="VIEW_TRANSACTIONS">
      <Panel>
        <form
          role="search" className="mb-5 flex items-end gap-3"
          onSubmit={(e) => {
            e.preventDefault();
            show(text.trim(), filter);
          }}
        >
          <Field label="Tìm khách hàng" type="search" placeholder="Số điện thoại đầy đủ, tên hoặc mã giao dịch" maxLength={100} className="max-w-md flex-1" value={text} onChange={(e) => setText(e.target.value)} />
          <Button type="submit" className="min-h-12"><Search size={18} aria-hidden /> Tìm</Button>
        </form>
        <Chips label="Lọc khách hàng" value={filter} onChange={(to) => show(query, to)} options={FILTERS} />
        <Table
          rows={data} error={error} id={(customer) => customer.id} to={(customer) => `/customers/${customer.id}`} empty="Không có khách hàng nào khớp."
          columns={[
            { name: "Khách hàng", cell: (customer) => customer.fullName },
            { name: "Số điện thoại", cell: (customer) => customer.maskedPhone },
            { name: "Định danh", hide: "sm", cell: (customer) => IDENTITY_STATUS[customer.kycStatus]?.text ?? customer.kycStatus },
            { name: "Lần cuối vào app", hide: "md", cell: (customer) => (customer.lastSignInAt ? shortTime(customer.lastSignInAt) : "Chưa vào lại") },
            { name: "Trạng thái", hide: "sm", cell: (customer) => <Badge label={status(customer.status)} /> },
          ]}
        />
      </Panel>
    </Page>
  );
}

export function CustomerPage() {
  const { id } = useParams();
  // Every look at a customer is logged, so the page must not ask again by itself.
  const { data, error } = useApi<CustomerDetail>(`/customers/${id}`, { revalidateOnFocus: false, revalidateOnReconnect: false });
  const back = <ButtonLink to="/customers" variant="outline"><ArrowLeft size={18} aria-hidden /> Về danh sách</ButtonLink>;
  return (
    <Page title={data?.customer.fullName ?? "Khách hàng"} badge={data && <Badge label={status(data.customer.status)} />} action={back} needs="VIEW_TRANSACTIONS">
      {data ? <Profile {...data} /> : error ? <LoadFailure error={error} /> : <Loading />}
    </Page>
  );
}

function Profile({ customer, balances, devices, shops }: CustomerDetail) {
  const { data, error } = useApi<TransferLine[]>(`/transfers?userId=${customer.id}&limit=20`);
  const may = useMay();
  const toast = useToast();
  const [asking, setAsking] = useState(false);
  return (
    <div className={columns}>
      <div className={stack}>
        <Panel title="Số dư">
          <Table
            rows={balances} error={undefined} id={(line) => line.kind} empty="Khách chưa có tài khoản."
            columns={[
              { name: "Tài khoản", cell: (line) => BALANCES[line.kind] },
              { name: "Sổ cái", right: true, cell: (line) => vnd(line.balance) },
              { name: "Đang giữ", right: true, hide: "sm", cell: (line) => vnd(line.reserved) },
              { name: "Dùng được", right: true, cell: (line) => vnd(line.balance - line.reserved) },
            ]}
          />
        </Panel>
        <Panel title="Lệnh chuyển gần đây">
          <Table
            rows={data} error={error} id={(transfer) => transfer.id} to={(transfer) => `/transfers/${transfer.reference}`} empty="Khách chưa chuyển tiền lần nào."
            columns={[
              { name: "Người nhận", cell: (transfer) => transfer.toName },
              { name: "Lúc", hide: "sm", cell: (transfer) => shortTime(transfer.createdAt) },
              { name: "Số tiền", right: true, cell: (transfer) => vnd(transfer.amount) },
              { name: "Trạng thái", cell: (transfer) => <Badge label={TRANSFER_STATUS[transfer.status]} /> },
            ]}
          />
        </Panel>
      </div>
      <div className={stack}>
        <Panel title="Hồ sơ">
          <Facts
            items={[
              ["Số điện thoại", customer.phone],
              ["Số tài khoản", customer.accountNo],
              ["Định danh", IDENTITY_STATUS[customer.kycStatus]?.text ?? customer.kycStatus],
              ["Thiết bị", devices.strange ? `${devices.open}, có ${devices.strange} máy lạ` : devices.open],
              ["Mở tài khoản", shortTime(customer.createdAt)],
              ["Mã PIN", customer.pinLockedUntil ? `Bị khoá tới ${shortTime(customer.pinLockedUntil)}` : "Bình thường"],
              ["Tra soát đang mở", customer.openDisputes],
            ]}
          />
        </Panel>
        <Panel title="Thao tác">
          <div className="grid gap-3">
            {may("HANDLE_DISPUTES") && <ButtonLink to="/disputes" variant="outline">Xem yêu cầu tra soát</ButtonLink>}
            {may("ASK_IDENTITY") && <Button variant="outline" disabled={customer.kycStatus !== "VERIFIED"} onClick={() => setAsking(true)}>Yêu cầu định danh lại</Button>}
          </div>
        </Panel>
        {asking && (
          <ReasonDialog
            title="Yêu cầu định danh lại" text={customer.fullName} label="Nói với khách" hint="Khách đọc được nội dung này trong app" action="Gửi yêu cầu" onClose={() => setAsking(false)}
            onSubmit={async (reason) => { await post(`/customers/${customer.id}/identity-request`, { reason }); toast("Đã gửi yêu cầu định danh lại"); await reloadAll(); }}
          />
        )}
        <Panel title="Cửa hàng">
          {shops.length
            ? <ul>{shops.map((shop) => <li key={shop.id} className="flex items-center justify-between gap-3 border-b border-subtle py-3 text-sm last:border-0"><span className="min-w-0"><span className="block font-semibold break-words">{shop.name}</span><span className="text-ink-2">{SHOP_ROLES[shop.role]}</span></span><Badge label={MERCHANT_STATUS[shop.status]} /></li>)}</ul>
            : <Empty>Khách không có cửa hàng.</Empty>}
        </Panel>
      </div>
    </div>
  );
}
