import { Clock3, RefreshCw } from "lucide-react";
import { useState } from "react";
import { Link, useNavigate, useParams } from "react-router";
import { LoadFailure } from "@/components/failure";
import { columns, Page } from "@/components/shell";
import { Table } from "@/components/table";
import { Timeline, type Step } from "@/components/timeline";
import { Badge, Button, Chips, Facts, Field, linkClass, Loading, Notice, Panel, Problem, Side, useAction, useToast } from "@/components/ui";
import { post, reloadAll, useApi } from "@/lib/api";
import { exactTime, shortTime, vnd } from "@/lib/format";
import { ACCOUNTS, bankName, TRANSFER_STATUS } from "@/lib/labels";
import { useMay } from "@/lib/session";
import type { TransferDetail, TransferLine, TransferStatus } from "@/lib/types";

const FILTERS = {
  OPEN: { name: "Đang treo", statuses: "PROCESSING,PENDING,UNKNOWN" },
  ALL: { name: "Tất cả", statuses: "" },
  FAILED: { name: "Thất bại", statuses: "FAILED" },
};
type Filter = keyof typeof FILTERS;

export function TransfersPage() {
  const { reference } = useParams();
  const navigate = useNavigate();
  const [filter, setFilter] = useState<Filter>("ALL");
  const [code, setCode] = useState("");
  const { data, error } = useApi<TransferLine[]>(`/transfers?limit=100&status=${FILTERS[filter].statuses}`, { keepPreviousData: true });
  return (
    <Page title="Giao dịch" needs="VIEW_TRANSACTIONS">
      <div className={columns}>
        <Panel>
          <form
            className="mb-4 flex items-end gap-3"
            onSubmit={(e) => {
              e.preventDefault();
              if (code.trim()) void navigate(`/transfers/${encodeURIComponent(code.replace(/\s/g, "").toUpperCase())}`);
            }}
          >
            <Field label="Mở theo mã" placeholder="LOC…" className="max-w-xs flex-1" value={code} onChange={(e) => setCode(e.target.value)} />
            <Button type="submit" variant="outline" className="min-h-12">Mở</Button>
          </form>
          <Chips label="Lọc giao dịch" value={filter} onChange={setFilter} options={(Object.keys(FILTERS) as Filter[]).map((name) => [name, FILTERS[name].name])} />
          <Table
            rows={data} error={error} id={(transfer) => transfer.reference} selected={reference} to={(transfer) => `/transfers/${transfer.reference}`} empty="Không có giao dịch nào."
            columns={[
              { name: "Mã giao dịch", cell: (transfer) => <span className="sm:whitespace-nowrap">{transfer.reference}</span> },
              { name: "Loại", hide: "md", cell: (transfer) => <span className="whitespace-nowrap">{transfer.type === "INTERNAL_TRANSFER" ? "Nội bộ" : "Liên ngân hàng"}</span> },
              { name: "Lúc", hide: "2xl", cell: (transfer) => shortTime(transfer.createdAt) },
              { name: "Số tiền", right: true, cell: (transfer) => vnd(transfer.amount) },
              { name: "Trạng thái", cell: (transfer) => <Badge label={TRANSFER_STATUS[transfer.status]} /> },
            ]}
          />
          {data?.length === 100 && <p className="mt-4 text-caption text-ink-2">Chỉ hiện 100 giao dịch mới nhất. Giao dịch cũ hơn thì mở theo mã.</p>}
        </Panel>
        <Side chosen={reference}>
          {reference ? <Transfer key={reference} reference={reference} /> : <Panel><p className="text-sm text-ink-2">Chọn một giao dịch để xem từng bước.</p></Panel>}
        </Side>
      </div>
    </Page>
  );
}

const SOURCES: Record<string, string> = {
  BANK_REPLY: "Ngân hàng trả lời",
  BANK_CALLBACK: "Ngân hàng báo lại",
  BANK_CHECK: "Lộc hỏi lại ngân hàng",
  BANK_STATEMENT: "Theo sao kê",
  TIMEOUT: "Hết thời gian chờ",
  DISPUTE: "Theo tra soát",
  RECONCILIATION: "Theo đối soát",
};

const REASONS: Record<string, string> = {
  insufficient_funds: "Số dư không đủ",
  ACCOUNT_NOT_FOUND: "Không có số tài khoản này",
  ACCOUNT_CLOSED: "Tài khoản nhận đã đóng",
  NO_ANSWER: "Chưa có câu trả lời",
  BANK_REJECTED: "Ngân hàng từ chối",
  NOT_ON_STATEMENT: "Không có trên sao kê",
};

const OPEN: TransferStatus[] = ["CREATED", "PROCESSING", "PENDING", "UNKNOWN"];

function steps({ transfer, history }: TransferDetail): Step[] {
  const open = OPEN.includes(transfer.status);
  const held = transfer.toBank !== "LOC";
  const taken: Step[] = history.map((change, i) => ({
    title: change.toStatus === "PROCESSING" && held ? "Đã giữ tiền" : TRANSFER_STATUS[change.toStatus].text,
    text: [exactTime(change.createdAt), SOURCES[change.source], change.reason && (REASONS[change.reason] ?? change.reason)].filter(Boolean).join(", "),
    state: open && i === history.length - 1 ? "current" : "done",
  }));
  return open ? [...taken, { title: "Thành công hoặc trả lại tiền giữ", text: "Tự trả lại nếu ngân hàng báo thất bại", state: "next" }] : taken;
}

const ANSWERS: Record<string, string> = {
  SUCCEEDED: "Ngân hàng báo đã chuyển",
  REJECTED: "Ngân hàng báo thất bại, Lộc trả lại tiền giữ",
  ACCEPTED: "Ngân hàng đã nhận lệnh, đang xử lý",
  NOT_FOUND: "Ngân hàng chưa có lệnh này, Lộc sẽ gửi lại cùng mã",
};

function Transfer({ reference }: { reference: string }) {
  const { data, error } = useApi<TransferDetail>(`/transfers/${encodeURIComponent(reference)}`);
  const may = useMay();
  const toast = useToast();
  const [entries, setEntries] = useState(false);
  const ask = useAction();
  if (!data) return <Panel>{error ? error.status === 404 ? <Problem error={error} /> : <LoadFailure error={error} /> : <Loading />}</Panel>;
  const { transfer } = data;
  return (
    <>
      <Panel title={transfer.reference} action={<Badge label={TRANSFER_STATUS[transfer.status]} />}>
        <Timeline steps={steps(data)} />
        <div className="mt-3 space-y-3">
          {transfer.status === "UNKNOWN" && (
            <Notice tone="warning" icon={<Clock3 size={18} aria-hidden />}>Hết thời gian chờ không có nghĩa là thất bại. Phải hỏi lại ngân hàng trước khi hoàn tiền.</Notice>
          )}
          <Problem error={ask.error} />
          {data.entries.length > 0 && <Button variant="outline" className="w-full" aria-expanded={entries} onClick={() => setEntries(!entries)}>{entries ? "Ẩn bút toán" : "Xem bút toán"}</Button>}
          {transfer.status === "UNKNOWN" && may("HANDLE_DISPUTES") && (
            <Button
              className="w-full" busy={ask.busy}
              onClick={() => void ask.run(async () => {
                const { answer } = await post<{ answer: string }>(`/transfers/${transfer.reference}/bank-check`);
                toast(ANSWERS[answer] ?? "Ngân hàng chưa trả lời, tiền vẫn được giữ");
                await reloadAll();
              })}
            >
              <RefreshCw size={18} aria-hidden /> Hỏi lại ngân hàng
            </Button>
          )}
        </div>
      </Panel>
      {entries && (
        <Panel title="Bút toán">
          <Table
            rows={data.entries.map((line, i) => ({ ...line, key: String(i) }))} id={(line) => line.key} empty="Chưa có bút toán."
            columns={[
              { name: "Tài khoản", cell: (line) => ACCOUNTS[line.account] ?? line.account },
              { name: "Nợ", right: true, cell: (line) => line.side === "DEBIT" && vnd(line.money.amount) },
              { name: "Có", right: true, cell: (line) => line.side === "CREDIT" && vnd(line.money.amount) },
            ]}
          />
        </Panel>
      )}
      <Panel title="Lệnh chuyển">
        <Facts
          items={[
            ["Số tiền", vnd(transfer.money.amount)],
            ["Người chuyển", <Link to={`/customers/${data.userId}`} className={linkClass}>{data.userName}</Link>],
            ["Người nhận", transfer.toName],
            ["Tài khoản nhận", `${bankName(transfer.toBank)} ${transfer.toAccountNo}`],
            ["Nội dung", transfer.note ?? "Không có"],
            transfer.failureCode ? ["Lý do thất bại", REASONS[transfer.failureCode] ?? transfer.failureCode] : null,
          ]}
        />
      </Panel>
    </>
  );
}
