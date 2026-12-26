import { expect, it } from "vitest";
import { byDay, plain, recentRecipients, toRows } from "./statement";
import type { Entry, StatementLine, Transfer } from "./types";

const vnd = (amount: number) => ({ amount: String(amount), currency: "VND" });
const line = (id: number, side: "DEBIT" | "CREDIT", amount: number, referenceId = `r${id}`): StatementLine => ({
  id, side, money: vnd(amount), referenceId, referenceType: "TRANSACTION", createdAt: "2026-12-23T01:00:00Z",
});
const transfer = (id: string, account: string, status: Transfer["status"] = "SUCCEEDED"): Transfer => ({
  id, status, toBank: "VCB", toAccountNo: account, toName: "LE QUOC TUAN", note: null, money: vnd(1), failureCode: null,
  reference: "LOC1", createdAt: "2026-12-23T01:00:00Z",
});
const income = { sourceId: "r2", direction: "IN", counterparty: "Phạm Thị Hoa", category: null } as Entry;

it("walks the balance back from the newest line", () => {
  const rows = toRows([line(3, "DEBIT", 59), line(2, "CREDIT", 1000), line(1, "DEBIT", 250)], 1500, [], [income]);
  expect(rows.map((r) => [r.amount, r.balanceAfter])).toEqual([[-59, 1500], [1000, 1559], [-250, 559]]);
  expect(rows[1]).toMatchObject({ title: "Phạm Thị Hoa", category: "Thu nhập" });
});

it("tells a sent transfer from the money that came back", () => {
  const rows = toRows([line(2, "CREDIT", 9, "t"), line(1, "DEBIT", 9, "t")], 0, [transfer("t", "1")], []);
  expect(rows.map((r) => r.title)).toEqual(["Hoàn tiền: LE QUOC TUAN", "LE QUOC TUAN"]);
  expect(rows[0]!.href).toBe("/transfer/t");
});

it("names a move from the side it is looked at", () => {
  const move = { ...line(1, "DEBIT", 500, "m"), referenceType: "WALLET_MOVE" as const };
  expect(toRows([move], 0, [], [])[0]).toMatchObject({ title: "Nạp vào Ví Lộc", category: "Ví Lộc", href: "/wallet/moves/m" });
  expect(toRows([move], 0, [], [], true)[0]).toMatchObject({ title: "Rút về Tài khoản Lộc" });
});

it("does not open a wallet transfer for the person who received it", () => {
  const move = { ...line(7, "CREDIT", 500, "m"), referenceType: "WALLET_MOVE" as const };
  const entry = { sourceId: "m", direction: "IN", counterparty: "Phạm Thị Hoa", category: null } as Entry;
  expect(toRows([move], 0, [], [entry], true)[0]).toMatchObject({ title: "Phạm Thị Hoa", href: "/transactions/7?of=wallet" });
});

it("lists each recipient once and leaves out failed transfers", () => {
  const list = [transfer("a", "1"), transfer("b", "1"), transfer("c", "2", "FAILED"), transfer("d", "3")];
  expect(recentRecipients(list, 5).map((t) => t.id)).toEqual(["a", "d"]);
});

it("groups the lines by day in Vietnam", () => {
  const late = { ...line(3, "DEBIT", 59), createdAt: "2026-12-23T17:30:00Z" };
  const rows = toRows([late, line(2, "CREDIT", 1000), line(1, "DEBIT", 250)], 0, [], []);
  expect(byDay(rows).map((d) => [d.day, d.total, d.rows.length])).toEqual([["2026-12-24", -59, 1], ["2026-12-23", 750, 2]]);
});

it("searches without accents", () => expect(plain("Trà sữa Gốc Phố, Đà Lạt")).toBe("tra sua goc pho, da lat"));
