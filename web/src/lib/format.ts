const ZONE = "Asia/Ho_Chi_Minh";

function parts(at: string | Date) {
  const formatted = new Intl.DateTimeFormat("en-CA", {
    timeZone: ZONE, year: "numeric", month: "2-digit", day: "2-digit", hour: "2-digit", minute: "2-digit", hourCycle: "h23",
  }).formatToParts(new Date(at));
  const get = (type: string) => formatted.find((p) => p.type === type)!.value;
  return { year: get("year"), month: get("month"), day: get("day"), time: `${get("hour")}:${get("minute")}` };
}

/** 2026-12-23, in Vietnam. */
export function dayOf(at: string | Date) {
  const p = parts(at);
  return `${p.year}-${p.month}-${p.day}`;
}

export const monthOf = (at: string | Date) => dayOf(at).slice(0, 7);

export function shiftMonth(month: string, by: number) {
  const [year, index] = month.split("-").map(Number) as [number, number];
  return new Date(Date.UTC(year, index - 1 + by, 1)).toISOString().slice(0, 7);
}

export const monthName = (month: string) => `Tháng ${Number(month.slice(5))}/${month.slice(0, 4)}`;

/** 23/12/2026, from a date without a time. */
export const date = (day: string) => day.split("-").reverse().join("/");

export function dateTime(at: string) {
  const p = parts(at);
  return `${p.day}/${p.month}/${p.year}, ${p.time}`;
}

export function shortTime(at: string, now = new Date()) {
  const day = dayOf(at);
  const p = parts(at);
  if (day === dayOf(now)) return `Hôm nay, ${p.time}`;
  if (day === dayOf(new Date(now.getTime() - 86_400_000))) return `Hôm qua, ${p.time}`;
  return `${p.day}/${p.month}, ${p.time}`;
}

/** The last two words, as a Vietnamese given name comes last: Trần Thu Hà becomes TH. */
export const initials = (name: string) =>
  name.trim().split(/\s+/).slice(-2).map((word) => word[0]?.toUpperCase() ?? "").join("");

export const givenName = (name: string) => name.trim().split(/\s+/).at(-1) ?? "";

export const phone = (number: string) => number.replace(/^(\d{4})(\d{3})(\d{3})$/, "$1 $2 $3");

export const maskAccount = (number: string) => `*** ${number.slice(-3)}`;

export const cardNumber = (number: string) => number.replace(/(\d{4})(?=\d)/g, "$1 ");

/** Lower case without accents, so that a search for "lan phuong" finds Lan Phương. */
export const plain = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").replace(/đ/gi, "d").toLowerCase();
