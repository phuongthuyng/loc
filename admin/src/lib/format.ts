const ZONE = "Asia/Ho_Chi_Minh";
const digits = new Intl.NumberFormat("vi-VN");

export const count = (value: number) => digits.format(value);

export const vnd = (amount: number | string) => {
  const value = Number(amount);
  return `${value < 0 ? "−" : ""}${digits.format(Math.abs(value))}đ`;
};

export const percent = (share: number) => `${new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 1 }).format(share * 100)}%`;

function parts(at: string | Date) {
  const formatted = new Intl.DateTimeFormat("en-CA", {
    timeZone: ZONE, year: "numeric", month: "2-digit", day: "2-digit", hour: "2-digit", minute: "2-digit", second: "2-digit", hourCycle: "h23",
  }).formatToParts(new Date(at));
  const get = (type: string) => formatted.find((p) => p.type === type)!.value;
  return { year: get("year"), month: get("month"), day: get("day"), time: `${get("hour")}:${get("minute")}`, second: get("second") };
}

/** 2026-12-23, in Vietnam. */
export function dayOf(at: string | Date) {
  const p = parts(at);
  return `${p.year}-${p.month}-${p.day}`;
}

/** 23/12/2026, from a date without a time. */
export const date = (day: string) => day.split("-").reverse().join("/");

export function shortTime(at: string) {
  const p = parts(at);
  return `${p.day}/${p.month}, ${p.time}`;
}

export function exactTime(at: string) {
  const p = parts(at);
  return `${p.day}/${p.month}/${p.year}, ${p.time}:${p.second}`;
}

/** How long something has been waiting, in its largest unit. */
export function waited(since: string, now = Date.now()) {
  const minutes = Math.max(0, Math.floor((now - Date.parse(since)) / 60_000));
  if (minutes < 60) return `${minutes} phút`;
  if (minutes < 48 * 60) return `${Math.floor(minutes / 60)} giờ`;
  return `${Math.floor(minutes / 1440)} ngày`;
}

/** The last two words, as a Vietnamese given name comes last: Lê Khánh Chi becomes KC. */
export const initials = (name: string) =>
  name.trim().split(/\s+/).slice(-2).map((word) => word[0]?.toUpperCase() ?? "").join("");
