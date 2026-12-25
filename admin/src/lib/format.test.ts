import { describe, expect, it } from "vitest";
import { dayOf, exactTime, initials, vnd, waited } from "./format";

describe("format", () => {
  it("uses the clock in Vietnam", () => {
    expect(dayOf("2026-12-22T17:30:00Z")).toBe("2026-12-23");
    expect(exactTime("2026-12-22T17:30:05Z")).toBe("23/12/2026, 00:30:05");
  });

  it("writes amounts the Vietnamese way", () => {
    expect(vnd("2150000.0000")).toBe("2.150.000đ");
    expect(vnd(-1000)).toBe("−1.000đ");
  });

  it("tells how long something waits", () => {
    const now = Date.parse("2026-12-23T12:00:00Z");
    expect(waited("2026-12-23T11:35:00Z", now)).toBe("25 phút");
    expect(waited("2026-12-23T08:00:00Z", now)).toBe("4 giờ");
    expect(waited("2026-12-18T12:00:00Z", now)).toBe("5 ngày");
  });

  it("takes the given name for the initials", () => expect(initials("Lê Khánh Chi")).toBe("KC"));
});
