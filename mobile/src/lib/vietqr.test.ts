import { describe, expect, it } from "vitest";
import { accountQr, crc, readCode } from "./vietqr";

it("matches the published check value of the checksum", () => expect(crc("123456789")).toBe("29B1"));

describe("a scanned code", () => {
  it("gives back what the receiver asked for", () => {
    expect(readCode(accountQr("0912345678"))).toEqual({ kind: "transfer", bank: "LOC", accountNo: "0912345678", amount: 0, note: "" });
    expect(readCode(accountQr("0912345678", 500_000, "Tiền ăn nhóm Đà Lạt")))
      .toEqual({ kind: "transfer", bank: "LOC", accountNo: "0912345678", amount: 500_000, note: "TIEN AN NHOM DA LAT" });
  });

  it("names the bank it belongs to", () => {
    const body = "00020101021138540010A00000072701240006970436011000710009440208QRIBFTTA53037045802VN6304";
    expect(readCode(body + crc(body))).toMatchObject({ kind: "transfer", bank: "VCB", accountNo: "0071000944" });
    const other = body.replace("970436", "970499");
    expect(readCode(other + crc(other))).toEqual({ kind: "unknown-bank" });
  });

  it("is refused when a digit was read wrongly", () => {
    const code = accountQr("0912345678", 500_000);
    expect(readCode(code.replace("0912345678", "0912345679"))).toEqual({ kind: "unreadable" });
  });

  it("can be the link of an order", () => {
    const id = "pay_1341d4e1e6e54df1b4ef2c6991afd022";
    expect(readCode(`https://loc.example/pay/${id}`)).toEqual({ kind: "payment", id });
    expect(readCode(`https://loc.example/pay/${id}/../../login`)).toEqual({ kind: "unreadable" });
  });

  it("can be the link of a group", () => {
    const code = "1341d4e1e6e54df1b4ef2c6991afd022";
    expect(readCode(`https://loc.example/groups/join/${code}`)).toEqual({ kind: "group", code });
    expect(readCode(`https://loc.example/groups/join/${code}/pay`)).toEqual({ kind: "unreadable" });
  });

  it("can be anything else", () => {
    for (const text of ["", "hello", "https://example.com", "00", "0002016304ABCD"]) expect(readCode(text)).toEqual({ kind: "unreadable" });
  });
});
