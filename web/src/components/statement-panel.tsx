"use client";

import { useState } from "react";
import { dateTime, monthName, monthOf, shiftMonth } from "@/lib/format";
import { toCsv, type Row } from "@/lib/statement";
import { useStatement } from "@/lib/use-statement";
import { StatementTable } from "./rows";
import { Chips, linkClass, Loading, Panel, Problem } from "./ui";

type Side = "ALL" | "IN" | "OUT";

function download(rows: Row[], month: string) {
  const link = document.createElement("a");
  link.href = URL.createObjectURL(new Blob([toCsv(rows, dateTime)], { type: "text/csv;charset=utf-8" }));
  link.download = `sao-ke-loc-${month}.csv`;
  link.click();
  URL.revokeObjectURL(link.href);
}

export function StatementPanel({ title, last, sides }: { title: string; last: "category" | "balance"; sides?: boolean }) {
  const [months] = useState(() => [0, -1, -2].map((by) => shiftMonth(monthOf(new Date()), by)));
  const [month, setMonth] = useState(months[0]!);
  const [side, setSide] = useState<Side>("ALL");
  const { data, error } = useStatement({ month });
  const rows = data?.filter((row) => side === "ALL" || (side === "IN") === row.amount > 0);
  return (
    <Panel
      title={title}
      action={!!rows?.length && <button type="button" className={linkClass} onClick={() => download(rows, month)}>Tải sao kê</button>}
    >
      <div className="mb-4 flex flex-wrap gap-x-6 gap-y-3">
        <Chips label="Tháng" value={month} onChange={setMonth} options={months.map((m) => [m, monthName(m)] as const)} />
        {sides && <Chips label="Chiều tiền" value={side} onChange={setSide} options={[["ALL", "Tất cả"], ["IN", "Tiền vào"], ["OUT", "Tiền ra"]]} />}
      </div>
      <Problem error={error} />
      {rows ? <StatementTable rows={rows} last={last} /> : !error && <Loading rows={6} />}
    </Panel>
  );
}
