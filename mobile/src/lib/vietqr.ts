import { plain } from "./statement";

const NAPAS = "A000000727";
/** Not a real bank, so a real banking app cannot send money to this code. */
const SIMULATED_BANK = "999999";

/** The numbers that VietQR uses for the banks of the transfer form. */
const BINS: Record<string, string> = {
  [SIMULATED_BANK]: "LOC", "970436": "VCB", "970407": "TCB", "970422": "MB", "970418": "BIDV", "970415": "CTG", "970405": "VBA",
  "970416": "ACB", "970432": "VPB", "970423": "TPB", "970403": "STB", "970441": "VIB",
};

const field = (id: string, value: string) => id + String(value.length).padStart(2, "0") + value;

/** CRC-16/CCITT-FALSE, as the format requires. */
export function crc(text: string): string {
  let value = 0xffff;
  for (const char of text) {
    value ^= char.charCodeAt(0) << 8;
    for (let i = 0; i < 8; i++) value = value & 0x8000 ? ((value << 1) ^ 0x1021) & 0xffff : (value << 1) & 0xffff;
  }
  return value.toString(16).toUpperCase().padStart(4, "0");
}

/** The format only allows plain letters, and a note of at most 25 characters. */
const plainNote = (note: string) => plain(note).toUpperCase().replace(/[^A-Z0-9 .-]/g, "").slice(0, 25).trim();

export function accountQr(accountNo: string, amount = 0, note = ""): string {
  const receiver = field("00", SIMULATED_BANK) + field("01", accountNo);
  const purpose = plainNote(note);
  const text = field("00", "01") + field("01", amount ? "12" : "11")
    + field("38", field("00", NAPAS) + field("01", receiver) + field("02", "QRIBFTTA"))
    + field("53", "704") + (amount ? field("54", String(amount)) : "") + field("58", "VN")
    + (purpose ? field("62", field("08", purpose)) : "") + "6304";
  return text + crc(text);
}

/** Null when the text is not a list of fields with an id, a length and a value. */
function read(text: string): Map<string, string> | null {
  const fields = new Map<string, string>();
  for (let at = 0; at < text.length;) {
    const head = /^(\d\d)(\d\d)$/.exec(text.slice(at, at + 4));
    const length = Number(head?.[2]);
    if (!head || at + 4 + length > text.length) return null;
    fields.set(head[1]!, text.slice(at + 4, at + 4 + length));
    at += 4 + length;
  }
  return fields;
}

export type ScannedCode =
  | { kind: "transfer"; bank: string; accountNo: string; amount: number; note: string }
  | { kind: "payment"; id: string }
  | { kind: "sign-in"; id: string }
  | { kind: "group"; code: string }
  | { kind: "unknown-bank" }
  | { kind: "unreadable" };

/** What a customer pointed the camera at: a VietQR code, the link of an order at a shop that uses Lộc, the link of a group, or a browser that asks to sign in. */
export function readCode(text: string): ScannedCode {
  const order = /^(?:https?:\/\/[^/]+|loc:\/)\/pay\/(pay_[0-9a-f]{32})$/.exec(text.trim());
  if (order) return { kind: "payment", id: order[1]! };

  const browser = /^(?:https?:\/\/[^/]+|loc:\/)\/sign-in\/([0-9a-f-]{36})$/.exec(text.trim());
  if (browser) return { kind: "sign-in", id: browser[1]! };

  const group = /^(?:https?:\/\/[^/]+|loc:\/)\/groups\/join\/([0-9a-f]{32})$/.exec(text.trim());
  if (group) return { kind: "group", code: group[1]! };

  const code = text.trim();
  if (crc(code.slice(0, -4)) !== code.slice(-4).toUpperCase()) return { kind: "unreadable" };
  const fields = read(code);
  const service = read(fields?.get("38") ?? "");
  const receiver = read(service?.get("01") ?? "");
  const accountNo = receiver?.get("01") ?? "";
  if (service?.get("00") !== NAPAS || !/^\d{6,19}$/.test(accountNo)) return { kind: "unreadable" };
  const bank = BINS[receiver?.get("00") ?? ""];
  if (!bank) return { kind: "unknown-bank" };
  const amount = Number(fields?.get("54") ?? 0);
  return {
    kind: "transfer", bank, accountNo, amount: Number.isInteger(amount) && amount > 0 ? amount : 0,
    note: read(fields?.get("62") ?? "")?.get("08") ?? "",
  };
}
