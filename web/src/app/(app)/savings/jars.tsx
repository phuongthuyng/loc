"use client";

import { useState } from "react";
import { AmountField, Button, Checkbox, Dialog, Empty, Facts, Field, linkClass, Loading, Panel, Problem, Progress, useAction } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import { date, dayOf, shortTime } from "@/lib/format";
import { signed, toNumber, vnd } from "@/lib/money";
import type { Jar } from "@/lib/types";
import { useMoneyRequest } from "@/lib/use-money-request";
import { useAccount } from "@/lib/use-statement";

type Move = { id: string; kind: "DEPOSIT" | "MONTHLY" | "ROUND_UP" | "WITHDRAWAL"; money: Jar["balance"]; createdAt: string };

const MOVES: Record<Move["kind"], string> = { DEPOSIT: "Bỏ vào", MONTHLY: "Tự bỏ vào", ROUND_UP: "Gom tiền lẻ", WITHDRAWAL: "Rút về tài khoản" };

export function Jars() {
  const { data, error } = useBank<Jar[]>("/jars");
  const [creating, setCreating] = useState(false);
  const [chosen, setChosen] = useState<string | null>(null);
  const jars = data?.filter((j) => j.status === "OPEN") ?? [];
  const jar = jars.find((j) => j.id === chosen);
  const total = jars.reduce((sum, j) => sum + toNumber(j.balance), 0);
  return (
    <Panel title="Hũ Lộc" action={<button type="button" className={linkClass} onClick={() => setCreating(true)}>Tạo hũ mới</button>}>
      <Problem error={error} />
      {!data && !error && <Loading />}
      {data && !jars.length && <Empty>Để dành cho một chuyến đi, một món đồ, hay quỹ dự phòng. Rút lúc nào cũng được.</Empty>}
      {jars.length > 0 && (
        <>
          <div className="mb-4 rounded-md bg-accent p-4 text-on-accent">
            <p className="text-sm">Đang để dành</p>
            <p className="text-h2 font-bold tabular-nums">{vnd(total)}</p>
          </div>
          <ul className="grid gap-3 sm:grid-cols-2">
            {jars.map((j) => (
              <li key={j.id}>
                <button type="button" onClick={() => setChosen(j.id)} className="w-full space-y-2 rounded-md border border-line p-4 text-left text-sm hover:border-brand">
                  <span className="flex justify-between gap-3 font-semibold"><span className="truncate">{j.name}</span><span>{vnd(toNumber(j.balance))}</span></span>
                  <span className="block"><Progress percent={j.percent} label={j.name} /></span>
                  <span className="block text-caption text-ink-3">{j.percent}% của {vnd(toNumber(j.target))}</span>
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
      {creating && <PlanDialog onClose={() => setCreating(false)} />}
      {jar && <JarDialog key={jar.id} jar={jar} onClose={() => setChosen(null)} />}
    </Panel>
  );
}

function PlanDialog({ onClose }: { onClose: () => void }) {
  const send = useMoneyRequest();
  const { busy, error, run } = useAction();
  const [name, setName] = useState("");
  const [target, setTarget] = useState(0);
  const [targetDate, setTargetDate] = useState("");
  const [monthlyAmount, setMonthlyAmount] = useState(0);
  const [monthlyDay, setMonthlyDay] = useState("25");
  const [roundUp, setRoundUp] = useState(false);
  const tomorrow = dayOf(new Date(Date.now() + 86_400_000));
  return (
    <Dialog title="Tạo hũ mới" onClose={onClose}>
      <form className="space-y-3" onSubmit={(e) => {
        e.preventDefault();
        void run(async () => {
          await send("/jars", {
            name: name.trim(), target, targetDate: targetDate || null, roundUp,
            monthlyAmount: monthlyAmount || null, monthlyDay: monthlyAmount ? Number(monthlyDay) : null,
          });
          onClose();
        });
      }}>
        <Field label="Để dành cho việc gì?" value={name} maxLength={50} onChange={(e) => setName(e.target.value)} placeholder="Mua xe đạp" autoFocus />
        <AmountField label="Số tiền cần có" value={target} onChange={setTarget} />
        <Field label="Muốn có trước ngày (không bắt buộc)" type="date" min={tomorrow} value={targetDate} onChange={(e) => setTargetDate(e.target.value)} />
        <AmountField label="Tự bỏ vào mỗi tháng (không bắt buộc)" value={monthlyAmount} onChange={setMonthlyAmount} />
        {monthlyAmount > 0 && <Field label="Vào ngày" type="number" min={1} max={31} value={monthlyDay} onChange={(e) => setMonthlyDay(e.target.value)} hint="Tháng thiếu ngày này thì lấy ngày cuối tháng." required />}
        <Checkbox label="Gom tiền lẻ: làm tròn mỗi lần chi lên 10.000đ" checked={roundUp} onChange={setRoundUp} />
        <Problem error={error} />
        <Button type="submit" className="w-full" busy={busy} disabled={!name.trim() || target < 10_000}>Tạo hũ</Button>
      </form>
    </Dialog>
  );
}

function JarDialog({ jar, onClose }: { jar: Jar; onClose: () => void }) {
  const send = useMoneyRequest();
  const { data: account } = useAccount();
  const { data: moves } = useBank<Move[]>(`/jars/${jar.id}/moves?limit=5`);
  const [amount, setAmount] = useState(0);
  const { busy, error, run } = useAction();
  const balance = toNumber(jar.balance);
  const move = (kind: "deposits" | "withdrawals") => run(async () => {
    await send(`/jars/${jar.id}/${kind}`, { amount });
    setAmount(0);
  });
  return (
    <Dialog title={jar.name} onClose={onClose}>
      <p className="text-h1 font-bold tabular-nums">{vnd(balance)}</p>
      <p className="mb-3 text-sm text-ink-2">{jar.percent}% của {vnd(toNumber(jar.target))}</p>
      <Progress percent={jar.percent} label={jar.name} />
      <Facts items={[
        !!jar.targetDate && ["Muốn có trước", date(jar.targetDate)],
        !!jar.monthlyAmount && ["Mỗi tháng", `${vnd(toNumber(jar.monthlyAmount))}, ngày ${jar.monthlyDay}`],
        !!jar.nextDepositOn && ["Lần tới", date(jar.nextDepositOn)],
        !!jar.fullOn && ["Dự kiến đủ", date(jar.fullOn)],
        ["Gom tiền lẻ", jar.roundUp ? "Đang bật" : "Đang tắt"],
      ]} />
      <div className="mt-3 space-y-3">
        <AmountField value={amount} onChange={setAmount} hint={`Tài khoản dùng được ${vnd(toNumber(account?.availableBalance))}`} />
        <Problem error={error} />
        <div className="grid grid-cols-2 gap-3">
          <Button variant="outline" disabled={busy || !amount || amount > balance} onClick={() => move("withdrawals")}>Rút ra</Button>
          <Button busy={busy} disabled={!amount || amount > toNumber(account?.availableBalance)} onClick={() => move("deposits")}>Bỏ thêm</Button>
        </div>
      </div>
      {!!moves?.length && (
        <div className="mt-5">
          <h3 className="text-sm font-semibold">Gần đây</h3>
          <Facts items={moves.map((m) => [`${MOVES[m.kind]}, ${shortTime(m.createdAt)}`, signed(m.kind === "WITHDRAWAL" ? -toNumber(m.money) : toNumber(m.money))] as const)} />
        </div>
      )}
      <button type="button" disabled={busy} className="mt-4 min-h-11 w-full text-sm font-semibold text-negative hover:underline" onClick={() => run(async () => {
        await bank(`/jars/${jar.id}`, { method: "DELETE" });
        await reloadAll();
      })}>
        Đóng hũ{balance > 0 && ` và rút ${vnd(balance)} về tài khoản`}
      </button>
    </Dialog>
  );
}
