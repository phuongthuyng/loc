import { useRouter, type Href } from "expo-router";
import { shortTime, timeOf } from "@/lib/format";
import { TRANSFER_STATUS } from "@/lib/labels";
import { signed, toNumber, vnd } from "@/lib/money";
import type { Row as Line } from "@/lib/statement";
import type { Category, Transfer } from "@/lib/types";
import { ArrowDownLeft, ArrowUpRight, Banknote, Car, Clock, HeartPulse, Landmark, ReceiptText, Shapes, ShoppingBag, Sprout, Ticket, Utensils, Wallet, type LucideIcon } from "./icons";
import { T } from "./text";
import { Badge, Row, Tile, type TileTone } from "./ui";

export const CATEGORY_ICONS: Record<Category, LucideIcon> = {
  FOOD: Utensils, SHOPPING: ShoppingBag, BILLS: ReceiptText, TRANSPORT: Car, HEALTH: HeartPulse, ENTERTAINMENT: Ticket, OTHER: Shapes, TRANSFER: ArrowUpRight, CASH: Banknote,
};

export function look(line: Line): [LucideIcon, TileTone] {
  if (line.kind === "JAR_MOVE") return [Sprout, "accent"];
  if (line.kind === "SAVINGS_DEPOSIT") return [Landmark, "brand"];
  if (line.kind.startsWith("WALLET_") && !line.entry) return [Wallet, "neutral"];
  if (line.entry?.category) return [CATEGORY_ICONS[line.entry.category], "neutral"];
  return line.amount > 0 ? [ArrowDownLeft, "positive"] : [ArrowUpRight, "neutral"];
}

export function StatementRow({ line, withDay }: { line: Line; withDay?: boolean }) {
  const router = useRouter();
  const [Icon, tone] = look(line);
  return (
    <Row
      left={<Tile Icon={Icon} tone={tone} />} title={line.title} text={`${line.category} · ${withDay ? shortTime(line.at) : timeOf(line.at)}`} chevron={false}
      right={<T weight="semibold" color={line.amount > 0 ? "positive" : "ink"}>{signed(line.amount)}</T>}
      onPress={() => router.push(line.href as Href)}
    />
  );
}

export function TransferRow({ transfer }: { transfer: Transfer }) {
  const router = useRouter();
  const status = TRANSFER_STATUS[transfer.status];
  return (
    <Row
      left={<Tile Icon={Clock} tone={status.tone} />} title={transfer.toName} text={`${vnd(toNumber(transfer.money))} · ${shortTime(transfer.createdAt)}`}
      right={<Badge tone={status.tone}>{status.text}</Badge>} onPress={() => router.push(`/transfer/${transfer.id}`)}
    />
  );
}
