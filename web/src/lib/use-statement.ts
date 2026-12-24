import useSWR from "swr";
import { bank, useBank } from "./api";
import { monthOf } from "./format";
import { toNumber } from "./money";
import { toRows } from "./statement";
import type { Account, Entry, StatementLine, Transfer } from "./types";

const PAGE = 100;

export const useAccount = (signedIn = true) => useBank<Account>(signedIn ? "/accounts/me" : null);

export const useTransfers = () => useBank<Transfer[]>("/transfers?limit=100");

/** The newest lines, or every line back to the start of a month, named and with the balance after each. */
export function useStatement({ month, limit = PAGE }: { month?: string; limit?: number }) {
  return useSWR(["statement", month, limit], async () => {
    const [account, transfers] = await Promise.all([bank<Account>("/accounts/me"), bank<Transfer[]>("/transfers?limit=100")]);
    const lines: StatementLine[] = [];
    for (;;) {
      const before = lines.length ? `&before=${lines.at(-1)!.id}` : "";
      const page = await bank<StatementLine[]>(`/accounts/me/statement?limit=${limit}${before}`);
      lines.push(...page);
      const last = page.at(-1);
      if (!month || page.length < limit || !last || monthOf(last.createdAt) < month) break;
    }
    const months = month ? [month] : [...new Set(lines.map((line) => monthOf(line.createdAt)))];
    const entries = await Promise.all(months.map((m) => bank<Entry[]>(`/finance/months/${m}/entries`)));
    const rows = toRows(lines, toNumber(account.ledgerBalance), transfers, entries.flat());
    return month ? rows.filter((row) => monthOf(row.at) === month) : rows;
  });
}
