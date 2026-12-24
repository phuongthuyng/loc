"use client";

import { CategorySelect } from "@/components/category-select";
import { PageTitle } from "@/components/shell";
import { Badge, Button, ButtonLink, Empty, Facts, Loading, Panel, Problem } from "@/components/ui";
import { useBank } from "@/lib/api";
import { dateTime, monthOf } from "@/lib/format";
import { signed } from "@/lib/money";
import { toRows } from "@/lib/statement";
import type { Entry, StatementLine } from "@/lib/types";

export function TransactionDetail({ id }: { id: number }) {
  const { data: lines, error } = useBank<StatementLine[]>(`/accounts/me/statement?before=${id + 1}&limit=1`);
  const line = lines?.[0]?.id === id ? lines[0] : undefined;
  const { data: entries } = useBank<Entry[]>(line ? `/finance/months/${monthOf(line.createdAt)}/entries` : null);
  const row = line && toRows([line], 0, [], entries ?? [])[0];
  return (
    <>
      <PageTitle badge={row && <Badge tone="positive">Thành công</Badge>} action={<ButtonLink href="/transactions" variant="outline" className="no-print">Về Giao dịch</ButtonLink>}>
        {row?.title ?? "Giao dịch"}
      </PageTitle>
      <div className="max-w-[720px]">
        <Panel title="Chi tiết giao dịch">
          <Problem error={error} />
          {!lines && !error && <Loading />}
          {lines && !row && <Empty>Không tìm thấy giao dịch này.</Empty>}
          {row && (
            <>
              <Facts items={[
                ["Số tiền", signed(row.amount)],
                ["Thời gian", dateTime(row.at)],
                [row.amount > 0 ? "Vào" : "Nguồn tiền", "Tài khoản Lộc"],
                ["Danh mục", row.entry ? <CategorySelect key="c" entry={row.entry} /> : row.category],
                ["Số bút toán", String(row.id)],
              ]} />
              <Button variant="outline" className="no-print mt-4 w-full" onClick={() => window.print()}>In hoặc lưu biên lai</Button>
            </>
          )}
        </Panel>
      </div>
    </>
  );
}
