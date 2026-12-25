import { ArrowLeft } from "lucide-react";
import { useState } from "react";
import { Link, useParams } from "react-router";
import { LoadFailure } from "@/components/failure";
import { ProposeDialog } from "@/components/propose";
import { columns, Page, stack } from "@/components/shell";
import { Table } from "@/components/table";
import { Timeline } from "@/components/timeline";
import { Badge, Button, ButtonLink, Chips, linkClass, Loading, Notice, Panel, Problem, Stat, useAction, useToast } from "@/components/ui";
import { post, reloadAll, useApi } from "@/lib/api";
import { count, shortTime, vnd, waited } from "@/lib/format";
import { ACCOUNTS, bankName, DISPUTE_REASONS, DISPUTE_STATUS, disputeCode, disputeText, TRANSFER_STATUS, type Label } from "@/lib/labels";
import { useMe } from "@/lib/session";
import type { Dispute, DisputeMessage, TransferDetail } from "@/lib/types";

const MONTH = 30 * 86_400_000;
/** Customers are promised an answer within three days. */
const LATE = 3 * 86_400_000;

type Filter = "MINE" | "OPEN" | "LATE" | "ALL" | "ANSWERED";

const isLate = (dispute: Dispute) => ["OPEN", "UNDER_REVIEW"].includes(dispute.status) && Date.now() - Date.parse(dispute.createdAt) > LATE;

export function DisputesPage() {
  const me = useMe();
  const [filter, setFilter] = useState<Filter>("ALL");
  const active = useApi<Dispute[]>("/disputes?limit=200");
  const closed = useApi<Dispute[]>("/disputes?closed=true&limit=200");
  const open = active.data?.filter((dispute) => dispute.status !== "RESOLVED");
  const lists: Record<Filter, Dispute[] | undefined> = {
    ALL: open,
    MINE: open?.filter((dispute) => dispute.assignedTo === me.id),
    OPEN: open?.filter((dispute) => dispute.status === "OPEN"),
    LATE: open?.filter(isLate),
    ANSWERED: active.data && closed.data && [...active.data.filter((dispute) => dispute.status === "RESOLVED"), ...closed.data],
  };
  const number = (list?: Dispute[]) => (list ? count(list.length) : "…");
  return (
    <Page title="Tra soát" needs="HANDLE_DISPUTES">
      <div className={stack}>
        <div className="grid gap-4 sm:grid-cols-3 lg:gap-6">
          <Stat name="Đang mở" value={number(open)} text={`${number(lists.OPEN)} chưa ai nhận`} />
          <Stat name="Chờ quá 3 ngày" value={number(lists.LATE)} text="Trả lời khách trước" />
          <Stat name="Trả lời trong 30 ngày" value={number(lists.ANSWERED?.filter((dispute) => Date.now() - Date.parse(dispute.updatedAt) < MONTH))} />
        </div>
        <Panel>
          <Chips
            label="Lọc tra soát" value={filter} onChange={setFilter}
            options={[["ALL", "Đang mở"], ["MINE", `Của tôi, ${number(lists.MINE)}`], ["OPEN", `Chưa ai nhận, ${number(lists.OPEN)}`], ["LATE", "Chờ quá 3 ngày"], ["ANSWERED", "Đã trả lời"]]}
          />
          <Table
            rows={lists[filter]} error={active.error ?? closed.error} id={(dispute) => dispute.id} to={(dispute) => `/disputes/${dispute.id}`} empty="Không có yêu cầu nào."
            columns={[
              { name: "Mã", cell: (dispute) => disputeCode(dispute) },
              { name: "Khách", hide: "sm", cell: (dispute) => dispute.userName },
              { name: "Lý do", hide: "md", cell: (dispute) => DISPUTE_REASONS[dispute.reason] },
              { name: "Số tiền", right: true, cell: (dispute) => vnd(dispute.amount) },
              { name: "Người xử lý", hide: "md", cell: (dispute) => dispute.assignedToName ?? "Chưa ai nhận" },
              { name: "Chờ", hide: "sm", cell: (dispute) => (["RESOLVED", "CLOSED"].includes(dispute.status) ? "" : waited(dispute.createdAt)) },
              { name: "Trạng thái", cell: (dispute) => <Badge label={DISPUTE_STATUS[dispute.status]} /> },
            ]}
          />
        </Panel>
      </div>
    </Page>
  );
}

type Detail = { dispute: Dispute; messages: DisputeMessage[] };

export function DisputePage() {
  const { id } = useParams();
  const { data, error } = useApi<Detail>(`/disputes/${id}`);
  return (
    <Page
      title={data ? disputeCode(data.dispute) : "Tra soát"} needs="HANDLE_DISPUTES" badge={data && <Badge label={DISPUTE_STATUS[data.dispute.status]} />}
      action={<ButtonLink to="/disputes" variant="outline"><ArrowLeft size={18} aria-hidden /> Về danh sách</ButtonLink>}
    >
      {data ? <Case {...data} /> : error ? <LoadFailure error={error} /> : <Loading />}
    </Page>
  );
}

const AUTHORS = { CUSTOMER: "Khách", STAFF: "Lộc", SYSTEM: "Hệ thống" };

function Case({ dispute, messages }: Detail) {
  const [opening, ...rest] = messages;
  return (
    <div className={columns}>
      <div className={stack}>
        <Panel title={`Khách kể: ${DISPUTE_REASONS[dispute.reason].toLowerCase()}`} action={<Link to={`/customers/${dispute.userId}`} className={`${linkClass} text-sm`}>{dispute.userName}</Link>}>
          <p className="whitespace-pre-line [overflow-wrap:anywhere]">{opening?.text}</p>
        </Panel>
        <Comparison dispute={dispute} />
        <Panel title="Trao đổi">
          <Table
            rows={rest.map((message, i) => ({ ...message, key: String(i) }))} id={(message) => message.key} empty="Chưa có trao đổi nào."
            columns={[
              { name: "Ai", cell: (message) => AUTHORS[message.author] },
              { name: "Nội dung", cell: (message) => <span className="whitespace-pre-line [overflow-wrap:anywhere]">{disputeText(message.text)}</span> },
              { name: "Lúc", hide: "sm", cell: (message) => <span className="whitespace-nowrap">{shortTime(message.createdAt)}</span> },
            ]}
          />
        </Panel>
      </div>
      <div className={stack}>
        <Decision dispute={dispute} />
        <Panel title="Diễn biến">
          <Timeline
            steps={messages.map((message, i) => {
              const last = i === messages.length - 1;
              return {
                title: i ? DISPUTE_STATUS[message.status].text : "Khách gửi yêu cầu",
                text: [shortTime(message.createdAt), last && dispute.dueAt && `hạn ${shortTime(dispute.dueAt)}`].filter(Boolean).join(", "),
                state: last && dispute.status !== "CLOSED" ? "current" : "done",
              };
            })}
          />
        </Panel>
      </div>
    </div>
  );
}

const MATCH: Label = { text: "Khớp", tone: "positive" };
const OFF: Label = { text: "Lệch", tone: "warning" };

/** The same transfer as the order, the journal and the receiver's side see it. */
function Comparison({ dispute }: { dispute: Dispute }) {
  const { data, error } = useApi<TransferDetail>(`/transfers/${dispute.transferReference}`);
  const booked = data?.entries.filter((line) => line.purpose !== "REVERSAL") ?? [];
  const sum = (side: "DEBIT" | "CREDIT") => booked.filter((line) => line.side === side).reduce((total, line) => total + Number(line.money.amount), 0);
  const [debit, credit] = [sum("DEBIT"), sum("CREDIT")];
  const receiver = booked.find((line) => line.side === "CREDIT");
  const rows = data && [
    { name: "Lệnh chuyển", text: `${vnd(data.transfer.money.amount)}, ${shortTime(data.transfer.createdAt)}`, label: TRANSFER_STATUS[data.transfer.status] },
    { name: "Sổ cái Lộc", text: booked.length ? `Nợ ${vnd(debit)}, Có ${vnd(credit)}` : "Chưa ghi bút toán", label: debit === dispute.amount && credit === dispute.amount ? MATCH : OFF },
    {
      name: "Bên nhận", text: `${dispute.toName}, ${bankName(dispute.toBank)} ${dispute.toAccountNo}`,
      label: !receiver ? { text: "Chưa nhận", tone: "warning" as const } : dispute.internal ? { text: "Đã nhận", tone: "positive" as const } : { text: ACCOUNTS[receiver.account] ?? receiver.account, tone: "neutral" as const },
    },
  ];
  return (
    <Panel title="Lộc đối chiếu" action={<Link to={`/transfers/${dispute.transferReference}`} className={`${linkClass} text-sm`}>{dispute.transferReference}</Link>}>
      <Table
        rows={rows} error={error} id={(row) => row.name} empty=""
        columns={[{ name: "Nguồn", cell: (row) => row.name }, { name: "Ghi nhận", cell: (row) => row.text }, { name: "Kết quả", cell: (row) => <Badge label={row.label} /> }]}
      />
      {!dispute.internal && <div className="mt-3"><Notice tone="warning">Tiền đã sang ngân hàng khác thì Lộc không tự lấy lại được. Chỉ sao kê mới cho biết tiền có thật sự đi hay không.</Notice></div>}
    </Panel>
  );
}

const ACTIONS = {
  "evidence-request": { title: "Hỏi thêm khách", text: "Khách có 7 ngày để trả lời.", label: "Câu hỏi cho khách", action: "Gửi câu hỏi", done: "Đã gửi câu hỏi cho khách", danger: false },
  rejection: { title: "Từ chối yêu cầu", text: "Khách có 7 ngày để phản hồi nếu không đồng ý.", label: "Trả lời cho khách", action: "Gửi câu trả lời", done: "Đã trả lời khách", danger: true },
  reversal: { title: "Đề nghị hoàn tác", text: "Quản trị duyệt xong thì Lộc ghi bút toán đảo và trả tiền cho khách.", label: "Lý do", action: "Gửi yêu cầu", done: undefined, danger: false },
};

function Decision({ dispute }: { dispute: Dispute }) {
  const [action, setAction] = useState<keyof typeof ACTIONS>();
  const { busy, error, run } = useAction();
  const toast = useToast();
  if (dispute.status === "OPEN") {
    return (
      <Panel title="Chưa ai nhận">
        <div className="grid gap-3">
          <p className="text-sm text-ink-2">Nhận xử lý thì khách thấy Lộc đang xem yêu cầu này.</p>
          <Problem error={error} />
          <Button
            busy={busy}
            onClick={() => void run(async () => {
              await post(`/disputes/${dispute.id}/assignment`);
              toast("Bạn đã nhận yêu cầu này");
              await reloadAll();
            })}
          >
            Nhận xử lý
          </Button>
        </div>
      </Panel>
    );
  }
  if (dispute.status !== "UNDER_REVIEW") {
    return (
      <Panel title="Kết luận">
        <p className="text-sm text-ink-2">
          {dispute.status === "WAITING_APPROVAL" ? <>Đang chờ người thứ hai duyệt hoàn tác. <Link to="/approvals" className={linkClass}>Xem yêu cầu</Link></>
            : dispute.status === "EVIDENCE_REQUIRED" ? "Đang chờ khách bổ sung. Quá hạn thì yêu cầu tự quay lại bước xem xét."
              : dispute.outcome === "REVERSED" ? "Đã hoàn tác và trả tiền cho khách." : "Lộc đã từ chối yêu cầu và nói rõ lý do cho khách."}
        </p>
      </Panel>
    );
  }
  const reversible = dispute.internal && dispute.transferStatus === "SUCCEEDED";
  return (
    <Panel title="Kết luận">
      <div className="grid gap-3">
        {reversible && <Button onClick={() => setAction("reversal")}>Đề nghị hoàn tác {vnd(dispute.amount)}</Button>}
        <Button variant="outline" onClick={() => setAction("evidence-request")}>Hỏi thêm khách</Button>
        <Button variant="outline" onClick={() => setAction("rejection")}>Từ chối yêu cầu</Button>
        <p className="text-caption text-ink-2">{reversible ? "Hoàn tác tạo bút toán đảo và cần Quản trị duyệt." : "Giao dịch này không hoàn tác được ở đây."}</p>
      </div>
      {action && <ProposeDialog {...ACTIONS[action]} path={`/disputes/${dispute.id}/${action}`} body={(text) => ({ text })} onClose={() => setAction(undefined)} />}
    </Panel>
  );
}
