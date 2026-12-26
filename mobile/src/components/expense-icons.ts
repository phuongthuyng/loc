import { plain } from "@/lib/statement";
import { Car, Coffee, House, Plane, ReceiptText, ShoppingBag, Ticket, Utensils, type LucideIcon } from "./icons";

const ICONS: [RegExp, LucideIcon][] = [
  [/\b(khach san|homestay|villa|phong|tien nha)\b/, House],
  [/\b(may bay|ve bay)\b/, Plane],
  [/\b(xe|xang|taxi|grab)\b/, Car],
  [/\b(ca phe|cafe|tra sua)\b/, Coffee],
  [/\b(an|lau|bun|pho|com|banh|nuong|bia|quan)\b/, Utensils],
  [/\b(ve|tham quan|phim|karaoke)\b/, Ticket],
  [/\b(qua|mua|sieu thi)\b/, ShoppingBag],
];

/** A guess from the name, so that a list of expenses is easier to scan. */
export const iconFor = (title: string) => ICONS.find(([words]) => words.test(plain(title)))?.[1] ?? ReceiptText;
