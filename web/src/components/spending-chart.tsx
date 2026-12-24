import { monthName } from "@/lib/format";
import { millions, toNumber, vnd } from "@/lib/money";
import type { Report } from "@/lib/types";

/** The last month is the one being looked at, so it carries the strong color. */
export function SpendingChart({ history }: { history: Report["history"] }) {
  const highest = Math.max(...history.map((m) => toNumber(m.spent)), 1);
  return (
    <ul className="flex h-44 items-stretch gap-3 sm:gap-4">
      {history.map(({ month, spent }, i) => {
        const current = i === history.length - 1;
        const amount = toNumber(spent);
        return (
          <li key={month} title={`${monthName(month)}: ${vnd(amount)}`} className="flex min-w-0 flex-1 flex-col text-center text-caption">
            <div className="flex min-h-0 flex-1 flex-col justify-end">
              <span className={current ? "font-semibold text-brand" : "text-ink-2"}>{millions(amount)}</span>
              <div className={`mt-1 min-h-1 rounded-sm ${current ? "bg-brand" : "bg-brand-soft"}`} style={{ height: `${(amount / highest) * 78}%` }} />
            </div>
            <span className={`mt-1.5 ${current ? "font-semibold" : "text-ink-2"}`}>T{Number(month.slice(5))}</span>
          </li>
        );
      })}
    </ul>
  );
}
