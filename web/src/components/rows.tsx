import Link from "next/link";
import { shortTime } from "@/lib/format";
import { signed, vnd } from "@/lib/money";
import type { Row } from "@/lib/statement";
import { Empty } from "./ui";

export const head = "bg-page px-4 py-2.5 max-sm:px-2 text-caption font-medium text-ink-2 first:rounded-l-sm last:rounded-r-sm";
export const cell = "border-b border-subtle px-4 py-3 text-ink-2 max-sm:px-2 group-last:border-0";

/** Narrow screens show the time under the title and leave the less important columns out. */
export function StatementTable({ rows, last = "category" }: { rows: Row[]; last?: "category" | "balance" }) {
  if (!rows.length) return <Empty>Chưa có giao dịch nào.</Empty>;
  const balance = last === "balance";
  return (
    <table className="w-full border-separate border-spacing-0 text-sm">
      <thead>
        <tr>
          <th scope="col" className={`${head} text-left`}>Nội dung</th>
          <th scope="col" className={`${head} text-left max-sm:hidden`}>Thời gian</th>
          {!balance && <th scope="col" className={`${head} text-left max-md:hidden`}>Danh mục</th>}
          <th scope="col" className={`${head} text-right`}>Số tiền</th>
          {balance && <th scope="col" className={`${head} text-right max-md:hidden`}>Số dư sau đó</th>}
        </tr>
      </thead>
      <tbody>
        {rows.map((row) => (
          <tr key={row.id} className="group">
            <td className={`${cell} break-words`}>
              <Link href={row.href} className="font-semibold text-ink hover:text-brand hover:underline">{row.title}</Link>
              <div className="text-caption text-ink-3 sm:hidden">{shortTime(row.at)}</div>
            </td>
            <td className={`${cell} whitespace-nowrap max-sm:hidden`}>{shortTime(row.at)}</td>
            {!balance && <td className={`${cell} max-md:hidden`}>{row.category}</td>}
            <td className={`${cell} text-right whitespace-nowrap tabular-nums ${row.amount > 0 ? "font-semibold !text-positive" : ""}`}>{signed(row.amount)}</td>
            {balance && <td className={`${cell} text-right whitespace-nowrap tabular-nums max-md:hidden`}>{vnd(row.balanceAfter)}</td>}
          </tr>
        ))}
      </tbody>
    </table>
  );
}
