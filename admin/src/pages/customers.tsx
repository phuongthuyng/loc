import { ArrowLeft, Search } from "lucide-react";
import { useState } from "react";
import { useParams, useSearchParams } from "react-router";
import { LoadFailure } from "@/components/failure";
import { columns, Page, stack } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, ButtonLink, Empty, Facts, Field, Loading, Panel } from "@/components/ui";
import { useApi } from "@/lib/api";
import { date, dayOf, shortTime, vnd } from "@/lib/format";
import { MERCHANT_STATUS, TRANSFER_STATUS, type Label } from "@/lib/labels";
import type { CustomerDetail, CustomerLine, TransferLine } from "@/lib/types";

const SHOP_ROLES: Record<string, string> = { OWNER: "Chủ cửa hàng", MANAGER: "Quản lý", ACCOUNTANT: "Kế toán", STAFF: "Nhân viên" };

const status = (code: string): Label => (code === "ACTIVE" ? { text: "Đang hoạt động", tone: "positive" } : { text: "Tạm khoá", tone: "negative" });

export function CustomersPage() {
  const [params, setParams] = useSearchParams();
  const query = params.get("q") ?? "";
  const [text, setText] = useState(query);
  const { data, error } = useApi<CustomerLine[]>(`/customers?query=${encodeURIComponent(query)}`);
  return (
    <Page title="Khách hàng" needs="VIEW_TRANSACTIONS">
      <Panel>
        <form
          role="search" className="mb-5 flex items-end gap-3"
          onSubmit={(e) => {
            e.preventDefault();
            setParams(text.trim() ? { q: text.trim() } : {});
          }}
        >
          <Field label="Tìm khách hàng" type="search" placeholder="Số điện thoại đầy đủ hoặc tên" maxLength={100} className="max-w-md flex-1" value={text} onChange={(e) => setText(e.target.value)} />
          <Button type="submit" className="min-h-12"><Search size={18} aria-hidden /> Tìm</Button>
        </form>
        <Table
          rows={data} error={error} id={(customer) => customer.id} to={(customer) => `/customers/${customer.id}`} empty="Không có khách hàng nào khớp."
          columns={[
            { name: "Khách hàng", cell: (customer) => customer.fullName },
            { name: "Số điện thoại", cell: (customer) => customer.maskedPhone },
            { name: "Mở tài khoản", hide: "sm", cell: (customer) => date(dayOf(customer.createdAt)) },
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

function Profile({ customer, shops }: CustomerDetail) {
  const { data, error } = useApi<TransferLine[]>(`/transfers?userId=${customer.id}&limit=20`);
  return (
    <div className={columns}>
      <div className={stack}>
        <Panel title="Số dư">
          <p className="text-h1 font-bold tracking-tight tabular-nums">{vnd(customer.balance - customer.reserved)}</p>
          <p className="text-sm text-ink-2">Dùng được. Đang giữ {vnd(customer.reserved)}, tổng {vnd(customer.balance)}.</p>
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
              ["Định danh", customer.kycStatus === "NONE" ? "Chưa định danh" : customer.kycStatus],
              ["Mở tài khoản", shortTime(customer.createdAt)],
              ["Mã PIN", customer.pinLockedUntil ? `Bị khoá tới ${shortTime(customer.pinLockedUntil)}` : "Bình thường"],
              ["Tra soát đang mở", customer.openDisputes],
            ]}
          />
        </Panel>
        <Panel title="Cửa hàng">
          {shops.length
            ? <ul>{shops.map((shop) => <li key={shop.id} className="flex items-center justify-between gap-3 border-b border-subtle py-3 text-sm last:border-0"><span className="min-w-0"><span className="block font-semibold break-words">{shop.name}</span><span className="text-ink-2">{SHOP_ROLES[shop.role]}</span></span><Badge label={MERCHANT_STATUS[shop.status]} /></li>)}</ul>
            : <Empty>Khách không có cửa hàng.</Empty>}
        </Panel>
      </div>
    </div>
  );
}
