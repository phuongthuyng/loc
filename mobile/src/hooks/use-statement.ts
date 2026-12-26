import useSWR from "swr";
import { bank, useBank } from "@/lib/api";
import { monthOf } from "@/lib/format";
import { toNumber } from "@/lib/money";
import { sessionNo } from "@/lib/session";
import { toRows, type Row } from "@/lib/statement";
import type { Account, Entry, StatementLine, Transfer, Wallet } from "@/lib/types";

export const useAccount = () => useBank<Account>("/accounts/me");

export const useTransfers = () => useBank<Transfer[]>("/transfers?limit=100");

/** The newest lines, named and with the balance after each. */
export function useStatement(limit: number, of: "account" | "wallet" = "account") {
  return useSWR<Row[]>([sessionNo, "statement", of, limit], async () => {
    const path = of === "wallet" ? "/wallet" : "/accounts/me";
    const [{ ledgerBalance }, transfers, lines] = await Promise.all([
      bank<Pick<Account, "ledgerBalance">>(path), bank<Transfer[]>("/transfers?limit=100"), bank<StatementLine[]>(`${path}/statement?limit=${limit}`),
    ]);
    const months = [...new Set(lines.map((line) => monthOf(line.createdAt)))];
    const entries = await Promise.all(months.map((month) => bank<Entry[]>(`/finance/months/${month}/entries`)));
    return toRows(lines, toNumber(ledgerBalance), transfers, entries.flat(), of === "wallet");
  }, { keepPreviousData: true });
}

export const useWallet = () => useBank<Wallet>("/wallet");
