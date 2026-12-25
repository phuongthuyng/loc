import { millions, vnd } from "@/lib/money";

/** In millions. The last bar is the one being looked at, so it carries the strong color. */
export function BarChart({ bars }: { bars: { key: string; label: string; name: string; amount: number }[] }) {
  const highest = Math.max(...bars.map((bar) => bar.amount), 1);
  return (
    <ul className="flex h-44 items-stretch gap-3 sm:gap-4">
      {bars.map(({ key, label, name, amount }, i) => {
        const current = i === bars.length - 1;
        return (
          <li key={key} title={`${name}: ${vnd(amount)}`} className="flex min-w-0 flex-1 flex-col text-center text-caption">
            <div className="flex min-h-0 flex-1 flex-col justify-end">
              <span className={current ? "font-semibold text-brand" : "text-ink-2"}>{millions(amount)}</span>
              <div className={`mt-1 min-h-1 rounded-sm ${current ? "bg-brand" : "bg-brand-soft"}`} style={{ height: `${(amount / highest) * 78}%` }} />
            </div>
            <span className={`mt-1.5 ${current ? "font-semibold" : "text-ink-2"}`}>{label}</span>
          </li>
        );
      })}
    </ul>
  );
}
