import { monthName } from "@/lib/format";
import { toNumber } from "@/lib/money";
import type { Report } from "@/lib/types";
import { BarChart } from "./bar-chart";

export const SpendingChart = ({ history }: { history: Report["history"] }) => (
  <BarChart bars={history.map(({ month, spent }) => ({ key: month, label: `T${Number(month.slice(5))}`, name: monthName(month), amount: toNumber(spent) }))} />
);
