import { CATEGORIES } from "./labels";
import { dayOf } from "./format";
import { toNumber } from "./money";
import type { Entry, ReferenceType, StatementLine, Transfer } from "./types";

export type Row = {
  id: number;
  title: string;
  category: string;
  amount: number;
  balanceAfter: number;
  at: string;
  transferId?: string;
  kind: ReferenceType;
  entry?: Entry;
};

const TITLES: Record<ReferenceType, { in: string; out: string }> = {
  TRANSACTION: { in: "Tiền chuyển đến", out: "Chuyển tiền" },
  DEPOSIT: { in: "Nạp tiền thử", out: "Nạp tiền thử" },
  PAYMENT_ATTEMPT: { in: "Hoàn tiền đơn hàng", out: "Thanh toán đơn hàng" },
  REFUND: { in: "Cửa hàng hoàn tiền", out: "Hoàn tiền" },
  SETTLEMENT: { in: "Tiền bán hàng", out: "Tiền bán hàng" },
  ADJUSTMENT: { in: "Điều chỉnh", out: "Điều chỉnh" },
  RECONCILIATION_ITEM: { in: "Điều chỉnh sau đối soát", out: "Điều chỉnh sau đối soát" },
  CARD_PAYMENT: { in: "Hoàn tiền thẻ", out: "Trả bằng thẻ" },
  CARD_REFUND: { in: "Hoàn tiền thẻ", out: "Hoàn tiền thẻ" },
  SAVINGS_DEPOSIT: { in: "Tất toán sổ tiết kiệm", out: "Gửi tiết kiệm" },
  JAR_MOVE: { in: "Rút từ hũ", out: "Bỏ vào hũ" },
};

const GROUPS: Partial<Record<ReferenceType, string>> = { SAVINGS_DEPOSIT: "Tiết kiệm", JAR_MOVE: "Hũ Lộc", DEPOSIT: "Nạp tiền" };

/**
 * Names the lines of a statement and adds the balance after each of them.
 *
 * @param lines newest first, starting with the very last one
 * @param balance the booked balance after the first line
 */
export function toRows(lines: StatementLine[], balance: number, transfers: Transfer[], entries: Entry[]): Row[] {
  const sent = new Map(transfers.map((t) => [t.id, t]));
  const known = new Map(entries.map((e) => [`${e.sourceId}${e.direction}`, e]));
  let after = balance;
  return lines.map((line) => {
    const amount = line.side === "CREDIT" ? toNumber(line.money) : -toNumber(line.money);
    const titles = TITLES[line.referenceType];
    const transfer = sent.get(line.referenceId);
    const entry = known.get(`${line.referenceId}${amount > 0 ? "IN" : "OUT"}`);
    let title = entry?.counterparty ?? (amount > 0 ? titles.in : titles.out);
    if (transfer) title = amount > 0 ? `Hoàn tiền: ${transfer.toName}` : transfer.toName;
    const row = {
      id: line.id,
      title,
      category: categoryOf(entry) ?? (GROUPS[line.referenceType] ?? (transfer ? "Chuyển tiền" : titles[amount > 0 ? "in" : "out"])),
      amount,
      balanceAfter: after,
      at: line.createdAt,
      transferId: transfer?.id,
      kind: line.referenceType,
      entry,
    };
    after -= amount;
    return row;
  });
}

/** People the customer paid lately, each account once. */
export function recentRecipients(transfers: Transfer[], limit: number): Transfer[] {
  const seen = new Set<string>();
  return transfers.filter((t) => {
    const account = t.toBank + t.toAccountNo;
    if (t.status === "FAILED" || seen.has(account)) return false;
    seen.add(account);
    return true;
  }).slice(0, limit);
}

const categoryOf = (entry?: Entry) => entry && (entry.category ? CATEGORIES[entry.category] : "Thu nhập");

export type Day = { day: string; total: number; rows: Row[] };

export function byDay(rows: Row[]): Day[] {
  const days = new Map<string, Day>();
  for (const row of rows) {
    const day = dayOf(row.at);
    const known = days.get(day) ?? { day, total: 0, rows: [] };
    known.rows.push(row);
    known.total += row.amount;
    days.set(day, known);
  }
  return [...days.values()];
}

/** Finds "tra sua" in "Trà sữa Gốc Phố". */
export const plain = (text: string) =>
  text.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/đ/g, "d").replace(/Đ/g, "D").toLowerCase();
