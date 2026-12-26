import { expect, test } from "vitest";
import { dueName, planText, planTitle, refusal, remaining } from "./pay-later";
import type { PayLater, PayLaterPlan, PayLaterPurchase } from "./types";

const vnd = (amount: number) => ({ amount: String(amount), currency: "VND" });

const plan = (installments: 1 | 3, each: number, fee: number): PayLaterPlan => ({
  installments, fee: vnd(fee), total: vnd(each * installments),
  parts: Array.from({ length: installments }, (_, i) => ({ number: i + 1, dueOn: `2027-0${i + 1}-23`, money: vnd(each) })),
});

test("describes the ways to pay back", () => {
  expect([planTitle(plan(1, 1_800_000, 0)), planText(plan(1, 1_800_000, 0))]).toEqual(["Trả một lần", "23/01/2027, không mất phí"]);
  expect([planTitle(plan(3, 618_000, 54_000)), planText(plan(3, 618_000, 54_000))]).toEqual(["3 kỳ, mỗi kỳ 618.000đ", "Phí 54.000đ, tổng 1.854.000đ"]);
});

test("names a payment after its installment only when there is one", () => {
  expect(dueName([{ number: 2 }])).toBe("kỳ 2");
  expect(dueName([{ number: 2 }, { number: 1 }])).toBe("2 khoản");
});

test("adds up what is left to pay", () => {
  const installment = (number: number, status: "PAID" | "DUE") => ({ number, status, dueOn: "2027-01-23", money: vnd(618_000), lateFee: vnd(0) });
  const purchase = { installments: [installment(1, "PAID"), installment(2, "DUE"), installment(3, "DUE")] } as PayLaterPurchase;
  expect(remaining([purchase])).toBe("2 kỳ, 1.236.000đ");
  expect(remaining([{ ...purchase, installments: [installment(1, "PAID")] }])).toBe("Đã trả hết");
});

test("explains why an order cannot be paid later", () => {
  const view = { available: vnd(500_000), due: null } as PayLater;
  expect(refusal(view, 500_000)).toBeUndefined();
  expect(refusal(view, 500_001)).toBe("Hạn mức còn 500.000đ, không đủ");
  expect(refusal({ ...view, due: { daysLate: 1 } } as PayLater, 1)).toMatch(/quá hạn/);
});
