import { UsersRound } from "lucide-react";
import { useState } from "react";
import { useParams } from "react-router";
import { columns, Page } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, Chips, Dialog, Facts, Notice, Panel, Problem, Side, TextArea, useAction, useToast } from "@/components/ui";
import { ApiError, post, reloadAll, useApi } from "@/lib/api";
import { shortTime } from "@/lib/format";
import { approvalAmount, approvalFacts, APPROVAL_STATUS, approvalTitle } from "@/lib/labels";
import { useMay, useMe } from "@/lib/session";
import type { Approval, ApprovalStatus } from "@/lib/types";

type Filter = "OTHERS" | "MINE" | "DECIDED";

const useApprovals = (status: ApprovalStatus) => useApi<Approval[]>(`/approvals?status=${status}&limit=100`);

export function ApprovalsPage() {
  const { id } = useParams();
  const me = useMe();
  const approver = useMay()("APPROVE");
  const [filter, setFilter] = useState<Filter>(approver ? "OTHERS" : "MINE");
  const [invited, setInvited] = useState<{ email: string; code: string }>();
  const pending = useApprovals("PENDING");
  const decided = [useApprovals("APPROVED"), useApprovals("REJECTED"), useApprovals("WITHDRAWN")];
  const lists: Record<Filter, Approval[] | undefined> = {
    OTHERS: pending.data?.filter((approval) => approval.requestedBy !== me.id),
    MINE: pending.data?.filter((approval) => approval.requestedBy === me.id),
    DECIDED: decided.every((list) => list.data) ? decided.flatMap((list) => list.data!).sort((a, b) => b.decidedAt!.localeCompare(a.decidedAt!)) : undefined,
  };
  const rows = lists[filter];
  const chosen = rows?.find((approval) => approval.id === id) ?? rows?.[0];
  const name = (text: string, list?: Approval[]) => (list ? `${text}, ${list.length}` : text);
  const options: (readonly [Filter, string])[] = [["MINE", name("Tôi tạo", lists.MINE)], ["DECIDED", "Đã xử lý"]];
  return (
    <Page title="Chờ duyệt" needs="PROPOSER">
      <div className={columns}>
        <Panel>
          <Chips label="Lọc yêu cầu" value={filter} onChange={setFilter} options={approver ? [["OTHERS", name("Chờ tôi duyệt", lists.OTHERS)], ...options] : options} />
          <Table
            rows={rows} error={filter === "DECIDED" ? decided.find((list) => list.error)?.error : pending.error} id={(approval) => approval.id} selected={chosen?.id}
            to={(approval) => `/approvals/${approval.id}`} empty="Không có yêu cầu nào."
            columns={[
              { name: "Việc", cell: approvalTitle },
              { name: "Người tạo", hide: "sm", cell: (approval) => approval.requestedByName },
              { name: "Lúc", hide: "md", cell: (approval) => shortTime(approval.createdAt) },
              filter === "DECIDED"
                ? { name: "Kết quả", cell: (approval) => <Badge label={APPROVAL_STATUS[approval.status]} /> }
                : { name: "Số tiền", right: true, cell: (approval) => approvalAmount(approval) ?? "Không có" },
            ]}
          />
          <div className="mt-4"><Notice icon={<UsersRound size={18} aria-hidden />}>Người tạo không tự duyệt việc của mình.</Notice></div>
        </Panel>
        <Side chosen={chosen?.id}>{chosen && <Request key={chosen.id} approval={chosen} onInvited={setInvited} />}</Side>
      </div>
      {invited && <Invitation {...invited} onClose={() => setInvited(undefined)} />}
    </Page>
  );
}

const CONSEQUENCES: Record<string, string> = {
  TRANSFER_REVERSAL: "Duyệt và ghi bút toán đảo",
  RECONCILIATION_FIX: "Duyệt và ghi bút toán",
  SETTLEMENT_ADJUSTMENT: "Duyệt và ghi bút toán",
  SETTLEMENT_PAYOUT: "Duyệt và trả tiền",
};

type Decision = { approval: Approval; result: { setupCode?: string } };

function Request({ approval, onInvited }: { approval: Approval; onInvited: (invitation: { email: string; code: string }) => void }) {
  const me = useMe();
  const approver = useMay()("APPROVE");
  const toast = useToast();
  const [note, setNote] = useState("");
  const { busy, error, run } = useAction();
  const pending = approval.status === "PENDING";
  const mine = approval.requestedBy === me.id;

  const decide = (path: "approval" | "rejection" | "withdrawal", done: string) => void run(async () => {
    const { result } = await post<Decision>(`/approvals/${approval.id}/${path}`, note.trim() ? { note: note.trim() } : {}).catch((reason) => {
      if (reason instanceof ApiError && reason.code === "already_decided") void reloadAll();
      throw reason;
    });
    toast(done);
    if (result.setupCode) onInvited({ email: approval.details.email!, code: result.setupCode });
    await reloadAll();
  });

  return (
    <Panel title={approvalTitle(approval)} action={!pending && <Badge label={APPROVAL_STATUS[approval.status]} />}>
      <Facts
        items={[
          ...approvalFacts(approval), ["Người tạo", approval.requestedByName], ["Lý do", approval.reason], ["Gửi lúc", shortTime(approval.createdAt)],
          approval.decidedAt ? ["Xử lý lúc", shortTime(approval.decidedAt)] : null,
          approval.decidedByName && approval.status !== "WITHDRAWN" ? ["Người xử lý", approval.decidedByName] : null,
          approval.decisionNote ? ["Ghi chú", approval.decisionNote] : null,
        ]}
      />
      {pending && (
        <div className="mt-3 grid gap-3">
          {mine ? (
            <>
              <Notice>Bạn tạo yêu cầu này nên không tự duyệt được. Một Quản trị khác sẽ xem.</Notice>
              <Problem error={error} />
              <Button variant="outline" busy={busy} onClick={() => decide("withdrawal", "Đã rút yêu cầu")}>Rút yêu cầu</Button>
            </>
          ) : approver && (
            <>
              <TextArea label="Ghi chú khi duyệt" hint="Bắt buộc nhập nếu từ chối" value={note} onChange={(e) => setNote(e.target.value)} />
              <Problem error={error} />
              <Button busy={busy} onClick={() => decide("approval", "Đã duyệt")}>{CONSEQUENCES[approval.action] ?? "Duyệt"}</Button>
              <Button variant="outline" disabled={busy || !note.trim()} onClick={() => decide("rejection", "Đã từ chối")}>Từ chối</Button>
            </>
          )}
        </div>
      )}
    </Panel>
  );
}

function Invitation({ email, code, onClose }: { email: string; code: string; onClose: () => void }) {
  return (
    <Dialog title="Gửi mã mời cho nhân viên" onClose={onClose}>
      <div className="space-y-3 text-sm">
        <p className="text-ink-2">Mã dùng một lần trong 24 giờ và chỉ hiện ở đây. Gửi riêng cho {email}, cùng địa chỉ này:</p>
        <p className="rounded-md bg-page px-4 py-3 font-semibold break-all">{`${window.location.origin}/setup?email=${encodeURIComponent(email)}`}</p>
        <p className="rounded-md bg-page px-4 py-3 font-semibold break-all">{code}</p>
      </div>
    </Dialog>
  );
}
