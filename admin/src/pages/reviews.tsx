import { TriangleAlert } from "lucide-react";
import { useState } from "react";
import { useParams } from "react-router";
import { columns, Page } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, Facts, Notice, Panel, Problem, ReasonDialog, Side, useAction, useToast } from "@/components/ui";
import { post, reloadAll, useApi } from "@/lib/api";
import { shortTime, waited } from "@/lib/format";
import { bankName, MERCHANT_STATUS, MISSING } from "@/lib/labels";
import type { Merchant } from "@/lib/types";

export function ReviewsPage() {
  const { id } = useParams();
  const { data, error } = useApi<Merchant[]>("/merchants?status=PENDING_REVIEW&limit=200");
  const chosen = data?.find((shop) => shop.id === id) ?? data?.[0];
  return (
    <Page title="Duyệt hồ sơ" needs="REVIEW_MERCHANTS">
      <div className={columns}>
        <Panel title={data ? `Cửa hàng chờ duyệt, ${data.length}` : "Cửa hàng chờ duyệt"}>
          <Table
            rows={data} error={error} id={(shop) => shop.id} selected={chosen?.id} to={(shop) => `/reviews/${shop.id}`} empty="Không còn hồ sơ nào chờ duyệt."
            columns={[
              { name: "Cửa hàng", cell: (shop) => shop.name },
              { name: "Lý do cần xem", hide: "sm", cell: (shop) => MISSING[shop.missing[0] ?? ""] ?? (shop.reviewNote ? "Đã bổ sung hồ sơ" : "Hồ sơ mới") },
              { name: "Chờ", right: true, cell: (shop) => waited(shop.createdAt) },
            ]}
          />
        </Panel>
        <Side chosen={chosen?.id}>{chosen && <Review key={chosen.id} shop={chosen} />}</Side>
      </div>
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
