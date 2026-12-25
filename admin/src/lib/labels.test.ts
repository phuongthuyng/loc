import { describe, expect, it } from "vitest";
import { approvalAmount, approvalFacts, approvalTitle, AUDIT_GROUPS, auditAction, entryTitle, resolutionsFor } from "./labels";
import type { Approval, ReconciliationItem } from "./types";

const request = (action: string, details: Record<string, string>) => ({ action, details }) as Approval;
const item = (result: ReconciliationItem["result"], referenceType: string | null) => ({ result, referenceType }) as ReconciliationItem;

describe("requests for a second person", () => {
  it("show the money that would move", () => {
    const payout = request("SETTLEMENT_PAYOUT", { name: "Gốm Bát", amount: "127372800", bank: "VCB", accountNo: "00123477", accountName: "NGUYEN MINH ANH" });
    expect(approvalTitle(payout)).toBe("Trả tiền Gốm Bát");
    expect(approvalAmount(payout)).toBe("127.372.800đ");
    expect(approvalFacts(payout)).toContainEqual(["Tài khoản nhận", "Vietcombank 00123477"]);
  });

  it("take the amount of whichever side has one", () => {
    const details = { reference: "LOC1", result: "BANK_ONLY", resolution: "BOOK_DIFFERENCE", ledgerAmount: "null", providerAmount: "580000.0000" };
    expect(approvalAmount(request("RECONCILIATION_FIX", details))).toBe("580.000đ");
    expect(approvalFacts(request("RECONCILIATION_FIX", details))).toContainEqual(["Lộc ghi nhận", "Không có"]);
  });

  it("have no amount when they are not about money", () => {
    expect(approvalAmount(request("STAFF_ROLE_CHANGE", { from: "SUPPORT", to: "ADMIN" }))).toBeNull();
  });
});

describe("resolutions", () => {
  it("reverse only a transfer that is missing from the statement", () => {
    expect(resolutionsFor(item("LEDGER_ONLY", "TRANSACTION"))).toContain("REVERSE");
    expect(resolutionsFor(item("LEDGER_ONLY", "SETTLEMENT"))).toEqual(["BOOK_DIFFERENCE"]);
    expect(resolutionsFor(item("BANK_ONLY", null))).toEqual(["BOOK_DIFFERENCE"]);
    expect(resolutionsFor(item("NO_ANSWER", "TRANSACTION"))).toEqual(["MARK_FAILED"]);
  });
});

it("tells a transfer from what was booked for it later", () => {
  expect(entryTitle({ referenceType: "TRANSACTION", purpose: "TRANSFER" })).toBe("Chuyển tiền");
  expect(entryTitle({ referenceType: "TRANSACTION", purpose: "REVERSAL" })).toBe("Hoàn tác: Chuyển tiền");
});

describe("audit actions", () => {
  it("name the decision and its subject", () => {
    expect(auditAction("APPROVED_STAFF_ROLE_CHANGE")).toBe("Duyệt đổi vai trò");
    expect(auditAction("CUSTOMER_VIEWED")).toBe("Xem hồ sơ khách");
    expect(auditAction("SOMETHING_NEW")).toBe("SOMETHING_NEW");
  });

  it("have a name in every group", () => {
    for (const action of Object.values(AUDIT_GROUPS).flat()) expect(auditAction(action)).not.toBe(action);
  });
});
