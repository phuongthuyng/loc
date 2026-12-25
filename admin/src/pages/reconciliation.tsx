import { RefreshCw } from "lucide-react";
import { useState } from "react";
import { Link, useParams } from "react-router";
import { ProposeDialog } from "@/components/propose";
import { columns, Page, stack } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, Choices, Dialog, Facts, Field, linkClass, Notice, Panel, Problem, ReasonDialog, Side, Stat, useAction, useToast } from "@/components/ui";
import { post, reloadAll, useApi } from "@/lib/api";
import { count, date, dayOf, percent, shortTime, vnd, waited } from "@/lib/format";
import { ITEM_RESULT, REFERENCES, resolutionsFor, RESOLUTIONS, type Label } from "@/lib/labels";
import { useMay } from "@/lib/session";
import type { ReconciliationItem, Resolution, Run } from "@/lib/types";

const RUN_STATUS: Record<Run["status"], Label> = {
  RUNNING: { text: "Đang chạy", tone: "warning" },
  COMPLETED: { text: "Đã xong", tone: "positive" },
  FAILED: { text: "Bị lỗi", tone: "negative" },
};

const off = (item: ReconciliationItem) => Math.abs((item.ledgerAmount ?? 0) - (item.providerAmount ?? 0));

export function ReconciliationPage() {
  const { id } = useParams();
  const may = useMay();
  const [running, setRunning] = useState(false);
  const runs = useApi<Run[]>("/reconciliation-runs?limit=14");
  const items = useApi<ReconciliationItem[]>("/reconciliation-items");
  const last = runs.data?.[0];
  const compared = last ? last.matchedCount + last.mismatchCount : 0;
  const chosen = items.data?.find((item) => item.id === id);
  return (
    <Page
      title="Đối soát" needs="VIEW_RECONCILIATION"
      action={may("RECONCILE") && <Button variant="outline" onClick={() => setRunning(true)}><RefreshCw size={18} aria-hidden /> Chạy đối soát</Button>}
    >
      <div className={stack}>
        <div className="grid gap-4 sm:grid-cols-3 lg:gap-6">
          <Stat name={last ? `Giao dịch ${date(last.runDate)}` : "Giao dịch"} value={count(compared)} text={last?.finishedAt ? `Đã so với sao kê lúc ${shortTime(last.finishedAt)}` : "Chưa đối soát lần nào"} />
          <Stat name="Tự khớp" value={count(last?.matchedCount ?? 0)} text={compared ? percent(last!.matchedCount / compared) : "–"} />
          <Stat name="Cần xử lý" value={items.data ? count(items.data.length) : "…"} text={items.data && `Lệch ${vnd(items.data.reduce((sum, item) => sum + off(item), 0))}`} />
        </div>
        <div className={columns}>
          <div className={stack}>
            <Panel title="Dòng lệch">
              <Table
                rows={items.data} error={items.error} id={(item) => item.id} selected={id} to={(item) => `/reconciliation/${item.id}`} empty="Không còn dòng lệch nào."
                columns={[
                  { name: "Lệnh", cell: (item) => item.reference },
                  { name: "Nguyên nhân", hide: "sm", cell: (item) => ITEM_RESULT[item.result] },
                  { name: "Chờ", hide: "md", cell: (item) => waited(item.createdAt) },
                  { name: "Lệch", right: true, cell: (item) => vnd(off(item)) },
                ]}
              />
            </Panel>
            <Panel title="Các ngày đã đối soát">
              <Table
                rows={runs.data} error={runs.error} id={(run) => run.id} empty="Chưa đối soát ngày nào."
                columns={[
                  { name: "Ngày", cell: (run) => date(run.runDate) },
                  { name: "Tự khớp", right: true, cell: (run) => count(run.matchedCount) },
                  { name: "Lệch", right: true, cell: (run) => count(run.mismatchCount) },
                  { name: "Số dư sai", right: true, hide: "sm", cell: (run) => count(run.accountsOff) },
                  { name: "Trạng thái", hide: "sm", cell: (run) => <Badge label={RUN_STATUS[run.status]} /> },
                ]}
              />
            </Panel>
          </div>
          <Side chosen={chosen?.id}>
            {chosen ? <Item key={chosen.id} item={chosen} /> : <Panel><p className="text-sm text-ink-2">Chọn một dòng lệch để so hai bên và đề nghị cách xử lý.</p></Panel>}
          </Side>
        </div>
      </div>
      {running && <RunDialog onClose={() => setRunning(false)} />}
    </Page>
  );
}

function RunDialog({ onClose }: { onClose: () => void }) {
  const [day, setDay] = useState(dayOf(new Date(Date.now() - 86_400_000)));
  const { busy, error, run } = useAction();
  const toast = useToast();
  return (
    <Dialog title="Chạy đối soát" onClose={onClose}>
      <form
        className="space-y-4"
        onSubmit={(e) => {
          e.preventDefault();
          void run(async () => {
            const result = await post<Run>("/reconciliation-runs", { date: day });
            toast(`Đã đối soát ngày ${date(day)}: ${count(result.matchedCount)} khớp, ${count(result.mismatchCount)} lệch`);
            await reloadAll();
            onClose();
          });
        }}
      >
        <p className="text-sm text-ink-2">Chạy lại một ngày không làm trùng: dòng nào đã so rồi thì bỏ qua.</p>
        <Field label="Ngày" type="date" required max={dayOf(new Date())} value={day} onChange={(e) => setDay(e.target.value)} />
        <Problem error={error} />
        <Button type="submit" className="w-full" busy={busy} disabled={!day}>Chạy</Button>
      </form>
    </Dialog>
  );
}

const ANSWERS: Record<string, string> = {
  SUCCEEDED: "Ngân hàng báo đã chuyển. Dòng này tự đóng ở lần đối soát sau.",
  REJECTED: "Ngân hàng báo thất bại. Dòng này tự đóng ở lần đối soát sau.",
};

function Item({ item }: { item: ReconciliationItem }) {
  const may = useMay();
  const toast = useToast();
  const ask = useAction();
  const [dialog, setDialog] = useState<"resolution" | "note">();
  const options = resolutionsFor(item);
  const [resolution, setResolution] = useState<Resolution>(options[0]!);
  const close = () => setDialog(undefined);
  const amount = (value: number | null) => (value === null ? "Không có" : vnd(value));
  return (
    <Panel title={item.reference}>
      <Facts
        items={[
          ["Loại", REFERENCES[item.referenceType ?? ""] ?? "Lộc không có lệnh này"],
          ["Hướng", item.direction === "IN" ? "Tiền vào" : "Tiền ra"],
          ["Lộc ghi nhận", amount(item.ledgerAmount)],
          ["Sao kê ngân hàng", amount(item.providerAmount)],
          ["Lệch", vnd(off(item))],
          ["Từ", shortTime(item.createdAt)],
          item.note ? ["Ghi chú", item.note] : null,
          item.referenceType === "TRANSACTION" && may("VIEW_TRANSACTIONS") && ["Giao dịch", <Link to={`/transfers/${item.reference}`} className={linkClass}>Xem từng bước</Link>],
        ]}
      />
      <div className="mt-3 grid gap-3">
        <Notice tone="warning">{ITEM_RESULT[item.result]}. {item.result === "LEDGER_ONLY" && "Sao kê có thể về muộn, nên chờ thêm một ngày trước khi xử lý."}</Notice>
        <Problem error={ask.error} />
        {may("RECONCILE") && (
          <>
            {item.result === "NO_ANSWER" && (
              <Button
                variant="outline" busy={ask.busy}
                onClick={() => void ask.run(async () => {
                  const { answer } = await post<{ answer: string }>(`/reconciliation-items/${item.id}/bank-check`);
                  toast(ANSWERS[answer] ?? "Ngân hàng vẫn chưa có kết quả.");
                  await reloadAll();
                })}
              >
                Hỏi lại ngân hàng
              </Button>
            )}
            <Button onClick={() => setDialog("resolution")}>Đề nghị cách xử lý</Button>
            <Button variant="outline" onClick={() => setDialog("note")}>{item.note ? "Sửa ghi chú" : "Ghi chú"}</Button>
          </>
        )}
      </div>
      {dialog === "resolution" && (
        <ProposeDialog
          title="Cách xử lý" text="Người thứ hai duyệt xong thì bút toán mới được ghi." path={`/reconciliation-items/${item.id}/resolution`}
          body={(reason) => ({ resolution, reason })} onClose={close}
        >
          <Choices label="Chọn một cách" value={resolution} onChange={setResolution} options={options.map((value) => ({ value, ...RESOLUTIONS[value] }))} />
        </ProposeDialog>
      )}
      {dialog === "note" && (
        <ReasonDialog
          title="Ghi chú dòng lệch" label="Ghi chú" hint="Đồng nghiệp đọc được ghi chú này" action="Lưu" onClose={close}
          onSubmit={async (note) => {
            await post(`/reconciliation-items/${item.id}/note`, { note });
            toast("Đã lưu ghi chú");
            await reloadAll();
          }}
        />
      )}
    </Panel>
  );
}
