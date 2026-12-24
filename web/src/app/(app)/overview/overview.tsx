"use client";

import { ArrowUpRight, ChevronRight, QrCode } from "lucide-react";
import Link from "next/link";
import { Leaves } from "@/components/brand";
import { DemoDeposit } from "@/components/demo-deposit";
import { StatementTable } from "@/components/rows";
import { columns, PageTitle, stack } from "@/components/shell";
import { SpendingChart } from "@/components/spending-chart";
import { Avatar, ButtonLink, Empty, linkClass, Loading, Panel, Problem, Progress } from "@/components/ui";
import { useBank } from "@/lib/api";
import { givenName, initials, maskAccount, monthOf, phone } from "@/lib/format";
import { bankName } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import { recentRecipients } from "@/lib/statement";
import type { Jar, Report } from "@/lib/types";
import { useAccount, useStatement, useTransfers } from "@/lib/use-statement";

export function Overview() {
  const { data: account, error } = useAccount();
  const { data: rows, error: rowsError } = useStatement({ limit: 6 });
  const { data: report } = useBank<Report>(`/finance/months/${monthOf(new Date())}`);
  const { data: transfers } = useTransfers();
  const { data: jars } = useBank<Jar[]>("/jars");
  const people = recentRecipients(transfers ?? [], 3);
  const openJars = jars?.filter((jar) => jar.status === "OPEN").slice(0, 3) ?? [];
  const reserved = toNumber(account?.reservedBalance);

  return (
    <>
      <PageTitle>Chào {account ? givenName(account.ownerName) : "bạn"}</PageTitle>
      <div className={columns}>
        <div className={stack}>
          <section className="relative min-h-62 overflow-hidden rounded-xl bg-brand p-6 text-white sm:p-8">
            <Leaves className="-top-10 right-[-30px] h-[360px] max-sm:hidden" />
            <div className="relative">
              <h2 className="text-sm text-on-brand-muted">Số dư khả dụng</h2>
              <p className="text-h1 font-bold tracking-tight tabular-nums sm:text-amount">{account ? vnd(toNumber(account.availableBalance)) : "…"}</p>
              <p className="text-sm text-on-brand-muted">
                {account && phone(account.accountNo)}
                {reserved > 0 && ` · Đang giữ ${vnd(reserved)}`}
              </p>
              <Problem error={error} />
              <div className="mt-8 flex flex-wrap gap-3">
                <ButtonLink href="/transfer" variant="accent"><ArrowUpRight size={18} aria-hidden /> Chuyển tiền</ButtonLink>
                <ButtonLink href="/receive" variant="soft"><QrCode size={18} aria-hidden /> Nhận tiền</ButtonLink>
              </div>
            </div>
          </section>
          <Panel title="Giao dịch gần đây" action={<Link href="/transactions" className={linkClass}>Xem tất cả</Link>}>
            <Problem error={rowsError} />
            {rows ? <StatementTable rows={rows} /> : !rowsError && <Loading rows={6} />}
            {rows?.length === 0 && (
              <div className="flex flex-col items-center gap-3 pb-2 text-center text-sm text-ink-2">
                Lộc không dùng tiền thật. Nạp tiền thử để chuyển khoản, mở thẻ và gửi tiết kiệm.
                <DemoDeposit />
              </div>
            )}
          </Panel>
        </div>
        <div className={stack}>
          <Panel title="Chi tiêu (triệu đồng)" action={report && <Link href="/spending" className="font-semibold text-brand hover:underline">{vnd(toNumber(report.spent))}</Link>}>
            {report ? <SpendingChart history={report.history} /> : <Loading />}
          </Panel>
          <Panel title="Chuyển nhanh">
            {!transfers ? <Loading rows={2} /> : !people.length ? <Empty>Người bạn vừa chuyển tiền sẽ hiện ở đây.</Empty> : (
              <ul className="space-y-1">
                {people.map((t, i) => (
                  <li key={t.id}>
                    <Link href={`/transfer?to=${t.id}`} className="-mx-2 flex items-center gap-3 rounded-md px-2 py-2.5 hover:bg-page">
                      <Avatar text={initials(t.toName)} tone={(["brand", "accent", "neutral"] as const)[i]} />
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-sm font-semibold">{t.toName}</span>
                        <span className="block text-caption text-ink-3">{bankName(t.toBank)} · {maskAccount(t.toAccountNo)}</span>
                      </span>
                      <ChevronRight size={20} aria-hidden className="text-ink-3" />
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </Panel>
          <Panel title="Hũ Lộc" action={<Link href="/savings" className={linkClass}>Xem các hũ</Link>}>
            {!jars ? <Loading rows={2} /> : !openJars.length ? <Empty>Tạo một hũ để dành cho việc sắp tới.</Empty> : (
              <ul className="space-y-4">
                {openJars.map((jar) => (
                  <li key={jar.id} className="space-y-2 text-sm">
                    <div className="flex justify-between gap-3 font-semibold"><span className="truncate">{jar.name}</span><span>{vnd(toNumber(jar.balance))}</span></div>
                    <Progress percent={jar.percent} label={jar.name} />
                    <p className="text-caption text-ink-3">{jar.percent}% của {vnd(toNumber(jar.target))}</p>
                  </li>
                ))}
              </ul>
            )}
          </Panel>
        </div>
      </div>
    </>
  );
}
