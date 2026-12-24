import { expect, it } from "vitest";
import { accountQr, crc } from "./vietqr";

it("matches the published check value of the checksum", () => expect(crc("123456789")).toBe("29B1"));

it("names the account and ends with a valid checksum", () => {
  const qr = accountQr("0912345678");
  expect(qr).toContain("0006999999" + "0110" + "0912345678");
  expect(crc(qr.slice(0, -4))).toBe(qr.slice(-4));
});
