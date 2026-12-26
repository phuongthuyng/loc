import { expect, it } from "vitest";
import type { Voucher } from "./types";
import { usable, worth } from "./vouchers";

const voucher = (values: Partial<Voucher>) => ({ scope: "BILL", status: "USABLE", minPayment: { amount: "100000", currency: "VND" }, amount: null, percent: null, maxAmount: null, ...values }) as Voucher;

it("takes a fixed amount or a percentage up to the highest amount", () => {
  expect(worth(voucher({ amount: 10_000 }), 168_000)).toBe(10_000);
  expect(worth(voucher({ percent: 3 }), 100_000)).toBe(3_000);
  expect(worth(voucher({ percent: 10, maxAmount: 20_000 }), 590_000)).toBe(20_000);
  expect(worth(voucher({ percent: 10 }), 59_005)).toBe(5_900);
});

it("offers only vouchers that fit the payment", () => {
  const all = [voucher({ code: "A" }), voucher({ code: "B", status: "USED" }), voucher({ code: "C", scope: "SHOP" })];
  expect(usable(all, "BILL", 100_000).map((v) => v.code)).toEqual(["A"]);
  expect(usable(all, "BILL", 99_999)).toEqual([]);
});
