"use client";

import { ChevronLeft, ChevronRight } from "lucide-react";
import { useState } from "react";
import { CategorySelect } from "@/components/category-select";
import { columns, PageTitle, stack } from "@/components/shell";
import { SpendingChart } from "@/components/spending-chart";
import { AmountField, Badge, Button, Dialog, Empty, Facts, linkClass, Loading, Panel, Problem, Progress, useAction } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import { monthName, monthOf, shiftMonth, shortTime } from "@/lib/format";
import { CATEGORIES, SPENDING } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Category, Entry, Report } from "@/lib/types";

const TONE = { NO_BUDGET: "brand", OK: "brand", NEAR: "warning", OVER: "negative" } as const;

export function Spending() {
  const thisMonth = monthOf(new Date());
  const [month, setMonth] = useState(thisMonth);
  const [editing, setEditing] = useState(false);
  const { data: report, error } = useBank<Report>(`/finance/months/${month}`);
  const { data: entries } = useBank<Entry[]>(`/finance/months/${month}/entries`);
  const spent = entries?.filter((e) => e.direction === "OUT") ?? [];
  const arrow = "grid size-11 place-items-center rounded-md border border-line bg-white hover:bg-page disabled:opacity-40";
  return (
    <>
      <PageTitle action={
        <div className="flex items-center gap-2">
          <button type="button" aria-label="Tháng trước" className={arrow} onClick={() => setMonth(shiftMonth(month, -1))}><ChevronLeft size={20} aria-hidden /></button>
          <span className="min-w-32 text-center text-sm font-semibold" aria-live="polite">{monthName(month)}</span>
          <button type="button" aria-label="Tháng sau" className={arrow} disabled={month >= thisMonth} onClick={() => setMonth(shiftMonth(month, 1))}><ChevronRight size={20} aria-hidden /></button>
        </div>
      }>Chi tiêu</PageTitle>
      <Problem error={error} />
      {!report && !error && <Loading />}
      {report && (
        <div className={columns}>
          <div className={stack}>
            <Panel title="Đã tiêu trong tháng">
              <p className="text-h1 font-bold tracking-tight tabular-nums">{vnd(toNumber(report.spent))}</p>
              <p className="mb-4 text-sm text-ink-2">
                {!report.budget ? "Chưa đặt ngân sách."
                  : toNumber(report.left) >= 0 ? `Còn ${vnd(toNumber(report.left))} trong ngân sách ${vnd(toNumber(report.budget))}`
                  : `Vượt ngân sách ${vnd(-toNumber(report.left))}`}
              </p>
              <SpendingChart history={report.history} />
              <p className="mt-2 text-caption text-ink-3">Đơn vị: triệu đồng</p>
            </Panel>
            <Panel title="Các khoản chi">
              {!entries ? <Loading /> : !spent.length ? <Empty>Tháng này chưa có khoản chi nào.</Empty> : (
                <ul>
                  {spent.map((e) => (
                    <li key={e.id} className="flex flex-wrap items-center gap-x-4 gap-y-2 border-b border-subtle py-3 text-sm last:border-0">
                      <span className="min-w-40 flex-1">
                        <span className="block font-semibold break-words">{e.counterparty}</span>
                        <span className="text-caption text-ink-3">{shortTime(e.happenedAt)}</span>
                      </span>
                      <CategorySelect entry={e} />
                      <span className="ml-auto min-w-28 text-right tabular-nums">{vnd(-toNumber(e.money))}</span>
                    </li>
                  ))}
                </ul>
              )}
            </Panel>
          </div>
          <div className={stack}>
            <Panel title="Theo danh mục" action={month === thisMonth && <button type="button" className={linkClass} onClick={() => setEditing(true)}>Đặt ngân sách</button>}>
              {!report.categories.length ? <Empty>Đặt ngân sách để Lộc nhắc khi sắp tiêu quá tay.</Empty> : (
                <ul className="space-y-5">
                  {report.categories.map((line) => {
                    const used = toNumber(line.spent);
                    const limit = toNumber(line.budget);
                    const share = (used / (limit || toNumber(report.spent) || 1)) * 100;
                    return (
                      <li key={line.category} className="space-y-2 text-sm">
                        <div className="flex justify-between gap-3 font-semibold"><span>{CATEGORIES[line.category]}</span><span className="tabular-nums">{vnd(used)}</span></div>
                        <Progress percent={share} tone={TONE[line.state]} label={CATEGORIES[line.category]} />
                        <div className="flex items-center justify-between gap-3 text-caption text-ink-3">
                          {line.budget ? `Mức ${vnd(limit)}` : `${Math.round(share)}% tổng chi`}
                          {line.state === "NEAR" && <Badge tone="warning">Sắp chạm mức</Badge>}
                          {line.state === "OVER" && <Badge tone="negative">Vượt {vnd(used - limit)}</Badge>}
                        </div>
                      </li>
                    );
                  })}
                </ul>
              )}
            </Panel>
            <Panel title="Vào và ra">
              <Facts items={[["Tiền vào", vnd(toNumber(report.income))], ["Chuyển cho người khác", vnd(toNumber(report.transfers))], ["Rút tiền mặt", vnd(toNumber(report.cash))]]} />
              <p className="mt-2 text-caption text-ink-3">Chuyển tiền và rút tiền mặt không tính vào chi tiêu.</p>
            </Panel>
          </div>
        </div>
      )}
      {editing && report && <BudgetDialog report={report} onClose={() => setEditing(false)} />}
    </>
  );
}

function BudgetDialog({ report, onClose }: { report: Report; onClose: () => void }) {
  const [budget, setBudget] = useState<Partial<Record<Category, number>>>(() =>
    Object.fromEntries(report.categories.map((line) => [line.category, toNumber(line.budget)])));
  const { busy, error, run } = useAction();
  const lines = Object.entries(budget).filter(([, amount]) => amount);
  return (
    <Dialog title={`Ngân sách ${monthName(report.month).toLowerCase()}`} onClose={onClose}>
      <form onSubmit={(e) => {
        e.preventDefault();
        void run(async () => {
          await bank("/finance/budget", { method: "PUT", body: { categories: Object.fromEntries(lines) } });
          await reloadAll();
          onClose();
        });
      }}>
        <p className="mb-4 text-sm text-ink-2">Cả tháng {vnd(lines.reduce((sum, [, amount]) => sum + amount, 0))}. Các tháng sau giữ nguyên tới khi bạn đổi. Để trống nếu không giới hạn.</p>
        <div className="max-h-[50dvh] space-y-2 overflow-y-auto p-1">
          {SPENDING.map((category) => (
            <AmountField key={category} label={CATEGORIES[category]} value={budget[category] ?? 0} onChange={(amount) => setBudget({ ...budget, [category]: amount })} />
          ))}
        </div>
        <Problem error={error} />
        <Button type="submit" className="mt-4 w-full" busy={busy}>Lưu ngân sách</Button>
      </form>
    </Dialog>
  );
}
