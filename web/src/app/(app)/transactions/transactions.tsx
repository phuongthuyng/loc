"use client";

import Link from "next/link";
import { PageTitle, stack } from "@/components/shell";
import { StatementPanel } from "@/components/statement-panel";
import { Badge, Panel } from "@/components/ui";
import { shortTime } from "@/lib/format";
import { isOpen, TRANSFER_STATUS } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import { useTransfers } from "@/lib/use-statement";

export function Transactions() {
  const { data } = useTransfers();
  // These are not on the statement: open ones only hold money, and failed ones moved none.
  const unbooked = data?.filter((t) => isOpen(t) || t.status === "FAILED").slice(0, 5) ?? [];
  return (
    <>
      <PageTitle>Giao dịch</PageTitle>
      <div className={stack}>
        {unbooked.length > 0 && (
          <Panel title="Lệnh chưa xong hoặc không thành công">
            <ul>
              {unbooked.map((t) => (
                <li key={t.id} className="flex flex-wrap items-center gap-x-4 gap-y-1 border-b border-subtle py-3 text-sm last:border-0">
                  <Link href={`/transfer/${t.id}`} className="font-semibold hover:text-brand hover:underline">{t.toName}</Link>
                  <Badge tone={TRANSFER_STATUS[t.status].tone}>{TRANSFER_STATUS[t.status].text}</Badge>
                  <span className="text-ink-2">{shortTime(t.createdAt)}</span>
                  <span className="ml-auto text-ink-2 tabular-nums">{vnd(toNumber(t.money))}</span>
                </li>
              ))}
            </ul>
          </Panel>
        )}
        <StatementPanel title="Sao kê" last="category" sides />
      </div>
    </>
  );
}
