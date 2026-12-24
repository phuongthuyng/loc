export type Money = { amount: string; currency: string };

const digits = new Intl.NumberFormat("vi-VN");

/** Amounts have at most 13 digits, well inside what a JavaScript number holds exactly. */
export const toNumber = (money: Money | null | undefined) => Number(money?.amount ?? 0);

export const vnd = (amount: number) => `${amount < 0 ? "−" : ""}${digits.format(Math.abs(amount))}đ`;

export const signed = (amount: number) => (amount > 0 ? `+${vnd(amount)}` : vnd(amount));

export const parseAmount = (text: string) => Number(text.replace(/\D/g, "").slice(0, 13));

export const millions = (amount: number) =>
  new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 1 }).format(amount / 1_000_000);

export const percent = (rate: number) =>
  `${new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 2 }).format(rate * 100)}%`;

const DIGITS = ["không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín"];
const GROUPS = ["", " nghìn", " triệu", " tỷ"];

function readGroup(group: number, full: boolean): string {
  const [hundreds, tens, ones] = [Math.floor(group / 100), Math.floor(group / 10) % 10, group % 10];
  const words: string[] = [];
  if (hundreds || full) words.push(`${DIGITS[hundreds]} trăm`);
  if (tens > 1) words.push(`${DIGITS[tens]} mươi`);
  else if (tens === 1) words.push("mười");
  else if (ones && words.length) words.push("lẻ");
  if (ones === 1 && tens > 1) words.push("mốt");
  else if (ones === 5 && tens > 0) words.push("lăm");
  else if (ones) words.push(DIGITS[ones]!);
  return words.join(" ");
}

function read(amount: number): string {
  if (amount >= 1_000_000_000_000) {
    const rest = amount % 1_000_000_000;
    return `${read(Math.floor(amount / 1_000_000_000))} tỷ${rest ? ` ${read(rest)}` : ""}`;
  }
  const parts: string[] = [];
  for (let i = 3; i >= 0; i--) {
    const group = Math.floor(amount / 1000 ** i) % 1000;
    if (group) parts.push(readGroup(group, parts.length > 0) + GROUPS[i]);
  }
  return parts.join(" ");
}

/** The amount in words, which makes a missing or extra zero easy to notice. */
export function inWords(amount: number): string {
  if (!amount) return "";
  const words = read(amount);
  return `${words[0]!.toUpperCase()}${words.slice(1)} đồng`;
}
