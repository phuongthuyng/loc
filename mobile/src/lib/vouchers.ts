import { toNumber } from "./money";
import type { Voucher } from "./types";

/** What a voucher takes off a payment, or gives back for it. The backend works it out the same way. */
export function worth(voucher: Voucher, payment: number) {
  const value = voucher.amount ?? Math.floor((payment * (voucher.percent ?? 0)) / 100);
  return Math.min(value, voucher.maxAmount ?? value);
}

export const usable = (vouchers: Voucher[], scope: Voucher["scope"], payment: number) =>
  vouchers.filter((v) => v.scope === scope && v.status === "USABLE" && payment >= toNumber(v.minPayment));
