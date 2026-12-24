import { expect, it } from "vitest";
import { date, dateTime, dayOf, initials, monthName, phone, shiftMonth, shortTime } from "./format";

it("shows times in Vietnam, wherever the browser is", () => {
  expect(dateTime("2026-12-31T17:05:00Z")).toBe("01/01/2027, 00:05");
  expect(dayOf("2026-12-31T17:05:00Z")).toBe("2027-01-01");
});

it("names today and yesterday", () => {
  const now = new Date("2026-12-23T03:00:00Z");
  expect(shortTime("2026-12-23T01:42:00Z", now)).toBe("Hôm nay, 08:42");
  expect(shortTime("2026-12-22T10:05:00Z", now)).toBe("Hôm qua, 17:05");
  expect(shortTime("2026-12-21T13:11:00Z", now)).toBe("21/12, 20:11");
});

it("moves between months over the new year", () => {
  expect(shiftMonth("2026-12", 1)).toBe("2027-01");
  expect(shiftMonth("2026-01", -2)).toBe("2025-11");
  expect(monthName("2026-09")).toBe("Tháng 9/2026");
  expect(date("2027-08-15")).toBe("15/08/2027");
});

it("shortens names and numbers", () => {
  expect(initials("Trần Thu Hà")).toBe("TH");
  expect(initials("Hà")).toBe("H");
  expect(phone("0912345678")).toBe("0912 345 678");
});
