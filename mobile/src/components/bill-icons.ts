import type { BillCategory } from "@/lib/types";
import { Droplets, FileText, Landmark, LayoutGrid, Smartphone, Ticket, Wifi, Zap, type LucideIcon } from "./icons";

export const BILL_ICONS: Record<BillCategory | "PREPAID", LucideIcon> = {
  ELECTRICITY: Zap, WATER: Droplets, INTERNET: Wifi, MOBILE: Smartphone, TUITION: FileText, APARTMENT: Landmark, TICKET: Ticket, OTHER: LayoutGrid, PREPAID: Smartphone,
};
