import type { ReactNode } from "react";
import { Link } from "react-router";
import type { ApiError } from "@/lib/api";
import { LoadFailure } from "./failure";
import { Empty, Loading } from "./ui";

export type Column<T> = { name: string; cell: (row: T) => ReactNode; right?: boolean; hide?: "sm" | "md" | "2xl" };

const HIDE = { sm: "max-sm:hidden", md: "max-md:hidden", "2xl": "max-2xl:hidden" };

/** The first column names the row and opens it. Less important columns leave narrow screens. */
export function Table<T>({ columns, rows, error, id, to, selected, empty }: {
  columns: Column<T>[]; rows: T[] | undefined; error?: ApiError; id: (row: T) => string; to?: (row: T) => string; selected?: string; empty: string;
}) {
  if (!rows) return error ? <LoadFailure error={error} /> : <Loading />;
  if (!rows.length) return <Empty>{empty}</Empty>;
  const look = (column: Column<T>) =>
    `${column.right ? "text-right whitespace-nowrap tabular-nums" : "text-left"} ${column.hide ? HIDE[column.hide] : ""} px-4 max-sm:px-2`;
  return (
    <table className="w-full border-separate border-spacing-0 text-sm">
      <thead>
        <tr>
          {columns.map((column) => (
            <th key={column.name} scope="col" className={`${look(column)} bg-page py-2.5 text-caption font-medium text-ink-2 first:rounded-l-sm last:rounded-r-sm`}>
              {column.name}
            </th>
          ))}
        </tr>
      </thead>
      <tbody>
        {rows.map((row) => {
          const current = selected !== undefined && id(row) === selected;
          return (
            <tr key={id(row)} aria-current={current || undefined} className={`group ${current ? "bg-brand-soft" : ""} ${to ? "hover:bg-brand-soft" : ""}`}>
              {columns.map((column, i) => (
                <td key={column.name} className={`${look(column)} border-b border-subtle py-3 text-ink-2 group-last:border-0 ${i ? "" : "font-semibold !text-ink [overflow-wrap:anywhere]"}`}>
                  {i || !to ? column.cell(row) : <Link to={to(row)} className="block hover:text-brand">{column.cell(row)}</Link>}
                </td>
              ))}
            </tr>
          );
        })}
      </tbody>
    </table>
  );
}
