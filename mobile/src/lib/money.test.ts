import { describe, expect, it } from "vitest";
import { amountIdeas, inWords, parseAmount, percent, short, signed, vnd } from "./money";

describe("amounts", () => {
  it("writes them the Vietnamese way", () => {
    expect(vnd(24680000)).toBe("24.680.000đ");
    expect(signed(18500000)).toBe("+18.500.000đ");
    expect(signed(-59000)).toBe("−59.000đ");
    expect(percent(0.056)).toBe("5,6%");
  });

  it("reads only the digits a customer typed", () => {
    expect(parseAmount("1.500.000đ")).toBe(1500000);
    expect(parseAmount("abc")).toBe(0);
    expect(parseAmount("-500")).toBe(500);
  });

  it.each([
    [1500000, "Một triệu năm trăm nghìn đồng"],
    [15000, "Mười lăm nghìn đồng"],
    [21000, "Hai mươi mốt nghìn đồng"],
    [105000, "Một trăm lẻ năm nghìn đồng"],
    [1005000, "Một triệu không trăm lẻ năm nghìn đồng"],
    [2000000050, "Hai tỷ không trăm năm mươi đồng"],
    [1000000000000, "Một nghìn tỷ đồng"],
    [1234000000000, "Một nghìn hai trăm ba mươi bốn tỷ đồng"],
  ])("says %d in words", (amount, words) => expect(inWords(amount)).toBe(words));

  it("says nothing for zero", () => expect(inWords(0)).toBe(""));
});

it("offers amounts with one zero less or more", () => {
  expect(amountIdeas(12_000_000)).toEqual([1_200_000, 12_000_000, 120_000_000]);
  expect(amountIdeas(50)).toEqual([50_000, 500_000, 5_000_000]);
  expect(amountIdeas(1_234)).toEqual([1_234, 12_340]);
  expect(amountIdeas(0)).toEqual([]);
});

it("shortens large amounts", () => expect([1_200_000, 12_000_000, 1_500_000_000, 59_000].map(short)).toEqual(["1,2 triệu", "12 triệu", "1,5 tỷ", "59.000đ"]));
