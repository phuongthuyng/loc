import { TriangleAlert } from "lucide-react";
import { useState } from "react";
import { useNavigate, useParams } from "react-router";
import { IdentityReview } from "@/components/identity-review";
import { columns, Page } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, Chips, Facts, Notice, Panel, Problem, ReasonDialog, Side, useAction, useToast } from "@/components/ui";
import { post, reloadAll, useApi } from "@/lib/api";
import { shortTime, waited } from "@/lib/format";
import { bankName, IDENTITY_REASON, MERCHANT_STATUS, MISSING } from "@/lib/labels";
import { useMay } from "@/lib/session";
import type { IdentityLine, Merchant } from "@/lib/types";

type Kind = "customers" | "shops";

export function ReviewsPage() {
  const { kind, id } = useParams();
  const may = useMay();
  const navigate = useNavigate();
  const customers = useApi<IdentityLine[]>(may("REVIEW_CUSTOMERS") ? "/identity-checks?limit=200" : null);
  const shops = useApi<Merchant[]>(may("REVIEW_MERCHANTS") ? "/merchants?status=PENDING_REVIEW&limit=200" : null);
  const shown: Kind = kind === "shops" ? "shops" : "customers";
  const name = (text: string, list?: unknown[]) => (list ? `${text}, ${list.length}` : text);
  const show = (to: Kind) => {
    void navigate(`/reviews/${to}`);
    void reloadAll();
  };
  const customer = customers.data?.find((check) => check.id === id) ?? customers.data?.[0];
  const shop = shops.data?.find((one) => one.id === id) ?? shops.data?.[0];
  return (
    <Page title="Duyệt hồ sơ" needs="REVIEW_MERCHANTS">
      <Chips label="Loại hồ sơ" value={shown} onChange={show} options={[["customers", name("Khách hàng", customers.data)], ["shops", name("Cửa hàng", shops.data)]]} />
      {shown === "customers" ? (
        <div className={columns}>
          <Panel>
            <Table
              rows={customers.data} error={customers.error} id={(check) => check.id} selected={customer?.id} to={(check) => `/reviews/customers/${check.id}`} empty="Không còn hồ sơ nào chờ duyệt."
              columns={[
                { name: "Người nộp", cell: (check) => check.fullName },
                { name: "Lý do cần xem", hide: "sm", cell: (check) => (check.reason ? IDENTITY_REASON[check.reason] : "Hồ sơ mới") },
                { name: "Chờ", right: true, cell: (check) => waited(check.createdAt) },
              ]}
            />
          </Panel>
          <Side chosen={customer?.id}>{customer && <IdentityReview key={customer.id} id={customer.id} />}</Side>
        </div>
      ) : (
        <div className={columns}>
          <Panel>
            <Table
              rows={shops.data} error={shops.error} id={(one) => one.id} selected={shop?.id} to={(one) => `/reviews/shops/${one.id}`} empty="Không còn hồ sơ nào chờ duyệt."
              columns={[
                { name: "Cửa hàng", cell: (one) => one.name },
                { name: "Lý do cần xem", hide: "sm", cell: (one) => MISSING[one.missing[0] ?? ""] ?? (one.reviewNote ? "Đã bổ sung hồ sơ" : "Hồ sơ mới") },
                { name: "Chờ", right: true, cell: (one) => waited(one.createdAt) },
              ]}
            />
          </Panel>
          <Side chosen={shop?.id}>{shop && <Review key={shop.id} shop={shop} />}</Side>
        </div>
      )}
    </Page>
  );
}

const DECISIONS = {
  "change-request": { title: "Yêu cầu bổ sung", action: "Gửi cho cửa hàng", done: "Đã gửi yêu cầu bổ sung", danger: false },
  rejection: { title: "Từ chối cửa hàng", action: "Từ chối", done: "Đã từ chối hồ sơ", danger: true },
};

function Review({ shop }: { shop: Merchant }) {
  const [decision, setDecision] = useState<keyof typeof DECISIONS>();
  const { busy, error, run } = useAction();
  const toast = useToast();
  const ready = !shop.missing.length;
  const decide = async (path: string, body: object, done: string) => {
    await post(`/merchants/${shop.id}/${path}`, body);
    toast(done);
    await reloadAll();
  };
  return (
    <Panel title={shop.name} action={<Badge label={MERCHANT_STATUS[shop.status]} />}>
      <Facts
        items={[
          ["Mã số thuế", shop.taxCode ?? "Chưa có"],
          ["Người đại diện", shop.representative ?? "Chưa có"],
          ["Ngân hàng nhận", shop.payoutAccount ? `${bankName(shop.payoutAccount.bank)} ${shop.payoutAccount.accountNo}` : "Chưa có"],
          ["Tên tài khoản nhận", shop.payoutAccount?.name ?? "Chưa có"],
          ["Trang web", shop.website ?? "Không có"],
          ["Gửi lúc", shortTime(shop.createdAt)],
          shop.reviewNote ? ["Lần trước yêu cầu", shop.reviewNote] : null,
        ]}
      />
      <div className="mt-3 space-y-3">
        {!ready && (
          <Notice tone="warning" icon={<TriangleAlert size={18} aria-hidden />}>
            {shop.missing.map((what) => MISSING[what] ?? what).join(". ")}. Yêu cầu cửa hàng bổ sung trước khi duyệt.
          </Notice>
        )}
        <Problem error={error} />
        <Button className="w-full" variant={ready ? "primary" : "outline"} busy={busy} disabled={!ready} onClick={() => void run(() => decide("approval", {}, `Đã duyệt ${shop.name}`))}>Duyệt cửa hàng</Button>
        <div className="grid grid-cols-2 gap-3">
          <Button variant="outline" onClick={() => setDecision("rejection")}>Từ chối</Button>
          <Button variant={ready ? "outline" : "primary"} onClick={() => setDecision("change-request")}>Yêu cầu bổ sung</Button>
        </div>
      </div>
      {decision && (
        <ReasonDialog
          {...DECISIONS[decision]} text={shop.name} label="Nói với cửa hàng" hint="Chủ cửa hàng đọc được nội dung này" onClose={() => setDecision(undefined)}
          onSubmit={(reason) => decide(decision, { reason }, DECISIONS[decision].done)}
        />
      )}
    </Panel>
  );
}
