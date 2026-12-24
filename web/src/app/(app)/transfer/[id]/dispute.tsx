"use client";

import { useState } from "react";
import { Badge, Button, Facts, Notice, Panel, Problem, Select, useAction } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { DISPUTE_REASONS, DISPUTE_STATUS } from "@/lib/labels";
import type { Dispute, Transfer } from "@/lib/types";

export function DisputePanel({ transfer }: { transfer: Transfer }) {
  const { data: disputes } = useBank<Dispute[]>("/disputes");
  const [asking, setAsking] = useState(false);
  if (!disputes) return null;
  const existing = disputes.find((d) => d.transferId === transfer.id);
  if (existing) return <Thread id={existing.id} />;
  if (transfer.status === "REVERSED") return null;
  return (
    <Panel title="Giao dịch này có vấn đề?" className="no-print">
      {asking ? <OpenForm transferId={transfer.id} /> : (
        <>
          <p className="text-sm text-ink-2">Nhân viên Lộc xem lại giao dịch và trả lời ngay tại đây. Không mất phí.</p>
          <Button variant="outline" className="mt-4 w-full" onClick={() => setAsking(true)}>Gửi tra soát</Button>
        </>
      )}
    </Panel>
  );
}

const areaClass = "min-h-28 w-full rounded-md border border-line-strong p-4 text-base outline-none focus:border-brand focus:ring-1 focus:ring-brand";

function MessageForm({ label, action, onSend }: { label: string; action: string; onSend: (text: string) => Promise<unknown> }) {
  const [text, setText] = useState("");
  const { busy, error, run } = useAction();
  return (
    <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); void run(async () => { await onSend(text.trim()); setText(""); await reloadAll(); }); }}>
      <label className="block text-sm font-semibold">
        <span className="mb-1.5 block">{label}</span>
        <textarea className={`${areaClass} font-normal`} maxLength={1000} value={text} onChange={(e) => setText(e.target.value)} />
      </label>
      <Problem error={error} />
      <Button type="submit" className="w-full" busy={busy} disabled={!text.trim()}>{action}</Button>
    </form>
  );
}

function OpenForm({ transferId }: { transferId: string }) {
  const [reason, setReason] = useState<string>("WRONG_RECEIVER");
  return (
    <div className="space-y-4">
      <Select label="Lý do" value={reason} onChange={setReason} options={Object.entries(DISPUTE_REASONS)} />
      <MessageForm label="Kể lại chuyện đã xảy ra" action="Gửi tra soát" onSend={(text) => bank("/disputes", { method: "POST", body: { transferId, reason, text } })} />
    </div>
  );
}

const AUTHORS = { CUSTOMER: "Bạn", STAFF: "Nhân viên Lộc", SYSTEM: "Lộc" };

function Thread({ id }: { id: string }) {
  const { data: dispute } = useBank<Dispute>(`/disputes/${id}`);
  const { busy, error, run } = useAction();
  if (!dispute) return null;
  return (
    <Panel title="Tra soát" action={<Badge tone={dispute.status === "CLOSED" ? "neutral" : "warning"}>{DISPUTE_STATUS[dispute.status]}</Badge>} className="no-print">
      <Facts items={[
        ["Lý do", DISPUTE_REASONS[dispute.reason]],
        !!dispute.outcome && ["Kết quả", dispute.outcome === "REVERSED" ? "Đã hoàn tiền" : "Không hoàn tiền"],
        !!dispute.dueAt && ["Bạn trả lời trước", dateTime(dispute.dueAt)],
      ]} />
      <ul className="my-4 space-y-3">
        {dispute.messages?.filter((m) => m.text && m.author !== "SYSTEM").map((m, i) => (
          <li key={i} className={`rounded-md p-3 text-sm ${m.author === "CUSTOMER" ? "ml-8 bg-brand-soft" : "mr-8 bg-page"}`}>
            <p className="mb-1 text-caption text-ink-3">{AUTHORS[m.author]} · {dateTime(m.createdAt)}</p>
            <p className="break-words whitespace-pre-wrap">{m.text}</p>
          </li>
        ))}
      </ul>
      {(dispute.status === "EVIDENCE_REQUIRED" || dispute.status === "RESOLVED") && (
        <MessageForm
          label={dispute.status === "RESOLVED" ? "Chưa đồng ý? Nói thêm để Lộc xem lại" : "Bổ sung thông tin"} action="Gửi"
          onSend={(text) => bank(`/disputes/${id}/messages`, { method: "POST", body: { text } })}
        />
      )}
      {dispute.status === "RESOLVED" && (
        <Button variant="outline" className="mt-3 w-full" busy={busy} onClick={() => run(async () => { await bank(`/disputes/${id}/acceptance`, { method: "POST" }); await reloadAll(); })}>
          Đồng ý với kết quả
        </Button>
      )}
      <Problem error={error} />
      {dispute.status === "OPEN" && <Notice>Lộc đã nhận yêu cầu và sẽ trả lời tại đây.</Notice>}
    </Panel>
  );
}
