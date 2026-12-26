/** Vietnam has no daylight saving time, so a fixed shift is exact and works without Intl. */
const SHIFT_MS = 7 * 3_600_000;

const two = (value: number) => String(value).padStart(2, "0");

function parts(at: string | Date) {
  const local = new Date(new Date(at).getTime() + SHIFT_MS);
  return {
    year: String(local.getUTCFullYear()), month: two(local.getUTCMonth() + 1), day: two(local.getUTCDate()),
    time: `${two(local.getUTCHours())}:${two(local.getUTCMinutes())}`,
  };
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

/** 23/12, from a date without a time. */
export const shortDate = (day: string) => day.slice(5, 10).split("-").reverse().join("/");

/** How many days are left until a day, 0 for today. */
export const daysUntil = (day: string, now = new Date()) => Math.round((Date.parse(day) - Date.parse(dayOf(now))) / 86_400_000);

/** Tháng 12/2026, from 2026-12 or any day in it. */
export const monthName = (month: string) => `Tháng ${Number(month.slice(5, 7))}/${month.slice(0, 4)}`;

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

/** Shown where somebody else may be looking. */
export const hiddenPhone = (number: string) => `${number.slice(0, 4)} *** ${number.slice(-3)}`;

/** Enough of a number to tell two accounts apart. */
export const hiddenAccount = (number: string) => `${number.slice(0, 4)} *** ${number.slice(-3)}`;

export const maskAccount = (number: string) => `*** ${number.slice(-3)}`;

export const cardNumber = (number: string) => number.replace(/(\d{4})(?=\d)/g, "$1 ");

/** The heading of a day in the list of transactions. */
export function dayTitle(day: string, now = new Date()) {
  if (day === dayOf(now)) return "Hôm nay";
  if (day === dayOf(new Date(now.getTime() - 86_400_000))) return "Hôm qua";
  return day.slice(0, 4) === dayOf(now).slice(0, 4) ? day.slice(5).split("-").reverse().join("/") : date(day);
}

export const timeOf = (at: string) => parts(at).time;

export const sameDay = (at: string, now = new Date()) => dayOf(at) === dayOf(now);

/** 2027-06-30 from 30/06/2027, or null when there is no such day. */
export function parseDate(text: string): string | null {
  const [, day, month, year] = /^(\d{1,2})[/.-](\d{1,2})[/.-](\d{4})$/.exec(text.trim()) ?? [];
  if (!day || !month || !year) return null;
  const iso = `${year}-${month.padStart(2, "0")}-${day.padStart(2, "0")}`;
  const parsed = new Date(`${iso}T00:00:00Z`);
  return !Number.isNaN(parsed.getTime()) && parsed.toISOString().startsWith(iso) ? iso : null;
}

export const isPhone = (number: string) => /^0[35789]\d{8}$/.test(number);
