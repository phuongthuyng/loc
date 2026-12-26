import { csv } from "./csv";
import { bankName, CATEGORIES } from "./labels";
import { toNumber } from "./money";
import type { Entry, ReferenceType, StatementLine, Transfer } from "./types";

export type Row = {
  id: number;
  title: string;
  category: string;
  amount: number;
  balanceAfter: number;
  at: string;
  href: string;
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
  WALLET_MOVE: { in: "Rút từ Ví Lộc", out: "Nạp vào Ví Lộc" },
  WALLET_TOP_UP: { in: "Nạp từ ngân hàng", out: "Nạp từ ngân hàng" },
  WALLET_WITHDRAWAL: { in: "Rút về ngân hàng", out: "Rút về ngân hàng" },
  SERVICE_PAYMENT: { in: "Hoàn tiền hoá đơn", out: "Trả hoá đơn" },
  GROUP_PAYMENT: { in: "Tiền nhóm trả bạn", out: "Trả tiền nhóm" },
  PAY_LATER_PAYMENT: { in: "Hoàn tiền trả sau", out: "Trả kỳ trả sau" },
  CASHBACK: { in: "Tiền hoàn tháng trước", out: "Tiền hoàn" },
};

const GROUPS: Partial<Record<ReferenceType, string>> = { SAVINGS_DEPOSIT: "Tiết kiệm", JAR_MOVE: "Hũ Lộc", WALLET_MOVE: "Ví Lộc", GROUP_PAYMENT: "Chia tiền nhóm", PAY_LATER_PAYMENT: "Trả sau", DEPOSIT: "Nạp tiền" };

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
      href: transfer ? `/transfer/${transfer.id}` : `/transactions/${line.id}`,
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

export const toCsv = (rows: Row[], time: (at: string) => string) => csv(
  ["Thời gian", "Nội dung", "Danh mục", "Số tiền", "Số dư sau đó"],
  rows.map((r) => [time(r.at), r.title, r.category, r.amount, r.balanceAfter]),
);

const categoryOf = (entry?: Entry) => entry && (entry.category ? CATEGORIES[entry.category] : "Thu nhập");

export const receiver = (t: Transfer) => `${bankName(t.toBank)} · ${t.toAccountNo}`;
