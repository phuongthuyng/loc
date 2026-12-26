"use client";

import { Logo } from "@/components/brand";
import { Avatar, Loading, Notice, Panel, Problem } from "@/components/ui";
import { useBank } from "@/lib/api";
import { initials, shortTime } from "@/lib/format";
import { toNumber, vnd } from "@/lib/money";
import type { GroupInvite } from "@/lib/types";

/** For friends without Lộc: they see the expenses here, and only change them in the app. */
export function GroupView({ code }: { code: string }) {
  const { data: group, error } = useBank<GroupInvite>(`/group-invites/${encodeURIComponent(code)}`);
  const name = (id: string) => group?.members.find((m) => m.id === id)?.name ?? "";
  return (
    <main className="mx-auto flex min-h-dvh max-w-xl flex-col gap-5 px-5 py-10">
      <div className="text-center"><Logo /></div>
      {!group ? (error ? <Problem error={error} /> : <Loading />) : (
        <>
          <div className="text-center">
            <h1 className="text-h2 font-bold break-words">Nhóm {group.name}</h1>
            <p className="mt-1 text-sm text-ink-2">{group.members.length} người, cả nhóm chi {vnd(toNumber(group.total))}</p>
          </div>
          <Panel title="Ai trả ai">
            {group.debts.length ? group.debts.map((d) => <Line key={d.from + d.to} name={name(d.from)} title={`${name(d.from)} trả ${name(d.to)}`} text={d.waitingPaymentId ? "Chờ xác nhận tiền mặt" : undefined} amount={toNumber(d.money)} />)
              : <p className="py-3 text-sm text-ink-2">Không ai nợ ai.</p>}
          </Panel>
          <Panel title="Khoản chi">
            {group.expenses.length ? group.expenses.map((e) => <Line key={e.id} name={name(e.paidBy)} title={e.title} text={`${name(e.paidBy)} trả, chia ${e.shares.length} người, ${shortTime(e.createdAt).toLowerCase()}`} amount={toNumber(e.money)} />)
              : <p className="py-3 text-sm text-ink-2">Chưa có khoản chi nào.</p>}
          </Panel>
          <Notice>Có ứng dụng Lộc trên điện thoại thì mở link này trong mục Quét QR để vào nhóm, thêm khoản chi và trả nợ.</Notice>
        </>
      )}
    </main>
  );
}

const Line = ({ name, title, text, amount }: { name: string; title: string; text?: string; amount: number }) => (
  <div className="flex items-center gap-3 border-b border-line py-3 last:border-0">
    <Avatar text={initials(name)} />
    <div className="min-w-0 flex-1"><p className="font-semibold break-words">{title}</p>{text && <p className="text-sm text-ink-2">{text}</p>}</div>
    <p className="font-semibold tabular-nums">{vnd(amount)}</p>
  </div>
);
