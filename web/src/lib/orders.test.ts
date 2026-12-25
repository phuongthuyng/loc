import { describe, expect, it } from "vitest";
import { may, orderState } from "./orders";
import type { Order, PaymentAttempt, Refund } from "./types";

const NOW = Date.parse("2026-12-23T03:00:00Z");
const attempt = (status: PaymentAttempt["status"]) => ({ status }) as PaymentAttempt;
const refund = (status: Refund["status"]) => ({ status }) as Refund;
const order = (changes: Partial<Order>) => ({
  status: "PENDING", expiresAt: "2026-12-23T04:00:00Z", refundableAmount: 0, lastAttempt: null, refunds: [], ...changes,
}) as Order;

describe("orderState", () => {
  it.each([
    ["OPEN", order({})],
    ["OPEN", order({ lastAttempt: attempt("FAILED") })],
    ["WAITING", order({ lastAttempt: attempt("UNKNOWN"), expiresAt: "2026-12-23T02:00:00Z" })],
    ["EXPIRED", order({ expiresAt: "2026-12-23T02:59:59Z" })],
    ["EXPIRED", order({ status: "EXPIRED" })],
    ["PAID", order({ status: "SUCCEEDED", refundableAmount: 100 })],
    ["PAID", order({ status: "SUCCEEDED", refundableAmount: 100, refunds: [refund("FAILED")] })],
    ["REFUNDING", order({ status: "SUCCEEDED", refunds: [refund("SUCCEEDED"), refund("PROCESSING")] })],
    ["PARTLY_REFUNDED", order({ status: "SUCCEEDED", refundableAmount: 40, refunds: [refund("SUCCEEDED")] })],
    ["REFUNDED", order({ status: "SUCCEEDED", refunds: [refund("SUCCEEDED")] })],
  ])("is %s", (state, value) => expect(orderState(value, NOW)).toBe(state));
});

it("shows each role only its own work", () => {
  expect(may("STAFF", "REFUND")).toBe(false);
  expect(may("ACCOUNTANT", "CREATE_PAYMENT")).toBe(false);
  expect(may("MANAGER", "MANAGE")).toBe(false);
  expect(may("OWNER", "MANAGE")).toBe(true);
});
