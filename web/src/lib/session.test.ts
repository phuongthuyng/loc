import { describe, expect, it, vi } from "vitest";
import { once } from "./once";
import { backendPath, safeNext } from "./routes";

describe("once", () => {
  it("gives every caller at the same moment the same answer", async () => {
    const work = vi.fn(async (key: string) => `new-${key}`);
    const refresh = once(work, 1000);
    expect(await Promise.all([refresh("a"), refresh("a"), refresh("b")])).toEqual(["new-a", "new-a", "new-b"]);
    expect(await refresh("a")).toBe("new-a");
    expect(work).toHaveBeenCalledTimes(2);
  });

  it("tries again after a failure", async () => {
    const work = vi.fn().mockRejectedValueOnce(new Error("down")).mockResolvedValue("ok");
    const refresh = once(work, 1000);
    await expect(refresh("a")).rejects.toThrow("down");
    expect(await refresh("a")).toBe("ok");
  });
});

describe("backendPath", () => {
  it("passes on what customers use", () => expect(backendPath(["accounts", "me", "statement"])).toBe("/accounts/me/statement"));

  it("passes on what shops use", () => expect(backendPath(["payment-requests", "pay_1", "expiry"])).toBe("/payment-requests/pay_1/expiry"));

  it("leaves approvals to the app", () => {
    expect(backendPath(["web-orders", "1", "approval"])).toBeNull();
    expect(backendPath(["security", "web-sign-ins", "1", "approval"])).toBeNull();
    expect(backendPath(["demo", "merchants", "1", "approval"])).toBe("/demo/merchants/1/approval");
  });

  it.each([[["staff", "users"]], [["auth", "refresh"]], [["accounts", "..", "staff"]], [["accounts", "a/b"]], [[]]])(
    "refuses %j", (segments) => expect(backendPath(segments)).toBeNull());
});

describe("safeNext", () => {
  it("keeps pages of this site", () => expect(safeNext("/pay/pay_1?a=b")).toBe("/pay/pay_1?a=b"));

  it.each(["//evil.example", "/\\evil.example", "https://evil.example", "javascript:alert(1)", "", null])(
    "ignores %j", (next) => expect(safeNext(next)).toBe("/overview"));
});
