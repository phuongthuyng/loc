import { expect, test } from "vitest";
import { equally, listNames, netText } from "./groups";

test("splits an amount without losing a đồng", () => {
  expect(equally(880_000, ["a", "b", "c", "d"])).toEqual({ a: 220_000, b: 220_000, c: 220_000, d: 220_000 });
  expect(equally(100_000, ["a", "b", "c"])).toEqual({ a: 33_334, b: 33_333, c: 33_333 });
  expect(equally(100_000, [])).toEqual({});
});

test("names people the short way", () => {
  expect(listNames(["Nguyễn Minh Anh", "Lê Quốc Tuấn"])).toBe("Minh Anh và Quốc Tuấn");
  expect(listNames(["Phương"])).toBe("Phương");
});

test("says who owes whom", () => {
  expect(netText(640_000, null, 4)).toBe("Bạn được nhận, 4 người");
  expect(netText(-145_000, "Lê Quốc Tuấn", 3)).toBe("Bạn nợ Quốc Tuấn, 3 người");
  expect(netText(0, null, 2)).toBe("Không ai nợ ai, 2 người");
});
