import { date } from "./format";
import { toNumber, vnd } from "./money";
import type { PayLater, PayLaterDue, PayLaterLine, PayLaterPlan, PayLaterPurchase } from "./types";

type Lines = readonly Pick<PayLaterLine, "number">[];

/** Kỳ 1 for one purchase. Several purchases on the same day have no common number. */
export const dueName = (lines: Lines) => (lines.length === 1 ? `kỳ ${lines[0]!.number}` : `${lines.length} khoản`);

export const planTitle = (plan: PayLaterPlan) =>
  plan.installments === 1 ? "Trả một lần" : `${plan.installments} kỳ, mỗi kỳ ${vnd(toNumber(plan.parts[0]!.money))}`;

export const planText = (plan: PayLaterPlan) =>
  plan.installments === 1 ? `${date(plan.parts[0]!.dueOn)}, không mất phí` : `Phí ${vnd(toNumber(plan.fee))}, tổng ${vnd(toNumber(plan.total))}`;

const isOpen = ({ status }: { status: string }) => status === "DUE" || status === "LATE";

export const openPart = (purchase: PayLaterPurchase) => purchase.installments.filter(isOpen);

/** What remains after the next payment or in total: how many installments and how much. */
export function remaining(purchases: PayLaterPurchase[]) {
  const open = purchases.flatMap(openPart);
  const money = open.reduce((sum, i) => sum + toNumber(i.money) + toNumber(i.lateFee), 0);
  return open.length ? `${open.length} kỳ, ${vnd(money)}` : "Đã trả hết";
}

/** Why an order cannot be paid later now, or undefined when it can. */
export function refusal(view: PayLater, amount: number) {
  if (view.due && view.due.daysLate > 0) return "Tạm khoá đến khi trả khoản quá hạn";
  if (amount > toNumber(view.available)) return `Hạn mức còn ${vnd(toNumber(view.available))}, không đủ`;
  return undefined;
}

export const isLate = (due: PayLaterDue | null): due is PayLaterDue => !!due && due.daysLate > 0;
