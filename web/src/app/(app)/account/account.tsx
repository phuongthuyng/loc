"use client";

import { CircleHelp } from "lucide-react";
import type { ReactNode } from "react";
import { DemoDeposit } from "@/components/demo-deposit";
import { PageTitle, stack } from "@/components/shell";
import { StatementPanel } from "@/components/statement-panel";
import { Loading, Notice, Panel, Problem } from "@/components/ui";
import { useBank } from "@/lib/api";
import { date, phone } from "@/lib/format";
import { isOpen } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Deposit, Jar } from "@/lib/types";
import { useAccount, useTransfers } from "@/lib/use-statement";

type Line = { name: string; detail: string; balance: number; reserved: number; available: ReactNode };

export function AccountPage() {
  const { data: account, error } = useAccount();
  const { data: deposits } = useBank<Deposit[]>("/savings");
  const { data: jars } = useBank<Jar[]>("/jars");
  const { data: transfers } = useTransfers();
  const waiting = transfers?.filter((t) => t.toBank !== "LOC" && isOpen(t)) ?? [];
  const reserved = toNumber(account?.reservedBalance);

  const lines: Line[] = !account ? [] : [
    { name: "Tài khoản Lộc", detail: phone(account.accountNo), balance: toNumber(account.ledgerBalance), reserved, available: vnd(toNumber(account.availableBalance)) },
    ...(deposits ?? []).filter((d) => d.status === "OPEN").map((d) => ({
      name: `Tiết kiệm ${d.termMonths} tháng`, detail: `Đến ${date(d.maturesOn)}`, balance: toNumber(d.principal), reserved: 0, available: "Khi đến hạn",
    })),
    ...(jars ?? []).filter((j) => j.status === "OPEN").map((j) => ({
      name: `Hũ ${j.name}`, detail: "Rút bất cứ lúc nào", balance: toNumber(j.balance), reserved: 0, available: vnd(toNumber(j.balance)),
    })),
  ];
  const head = "bg-page px-4 py-2.5 text-caption font-medium text-ink-2";
  const cell = "border-b border-subtle px-4 py-3 text-ink-2";

  return (
    <>
      <PageTitle>Tài khoản</PageTitle>
      <div className={stack}>
        <Panel title="Tài khoản của tôi">
          <Problem error={error} />
          {!account ? !error && <Loading /> : (
            <table className="w-full border-separate border-spacing-0 text-sm">
              <thead>
                <tr>
                  <th scope="col" className={`${head} text-left`}>Loại</th>
                  <th scope="col" className={`${head} text-left max-md:hidden`}>Số tài khoản</th>
                  <th scope="col" className={`${head} text-right`}>Số dư</th>
                  <th scope="col" className={`${head} text-right max-sm:hidden`}>Đang giữ</th>
                  <th scope="col" className={`${head} text-right max-sm:hidden`}>Dùng được</th>
                </tr>
              </thead>
              <tbody>
                {lines.map((line, i) => (
                  <tr key={i}>
                    <td className={cell}><span className="font-semibold text-ink">{line.name}</span><div className="text-caption text-ink-3 md:hidden">{line.detail}</div></td>
                    <td className={`${cell} max-md:hidden`}>{line.detail}</td>
                    <td className={`${cell} text-right whitespace-nowrap tabular-nums`}>{vnd(line.balance)}</td>
                    <td className={`${cell} text-right whitespace-nowrap tabular-nums max-sm:hidden`}>{vnd(line.reserved)}</td>
                    <td className={`${cell} text-right whitespace-nowrap tabular-nums max-sm:hidden`}>{line.available}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          {reserved > 0 && (
            <div className="mt-4">
              <Notice icon={<CircleHelp size={18} aria-hidden />}>
                {waiting.length === 1 && toNumber(waiting[0]!.money) === reserved
                  ? `${vnd(reserved)} đang giữ cho lệnh chuyển tới ${waiting[0]!.toName}.`
                  : `${vnd(reserved)} đang giữ cho lệnh chuyển tiền hoặc thanh toán thẻ chưa xong.`} Tiền chưa rời tài khoản.
              </Notice>
            </div>
          )}
          <div className="mt-4"><DemoDeposit /></div>
        </Panel>
        <StatementPanel title="Sao kê tài khoản Lộc" last="balance" />
      </div>
    </>
  );
}
