import type { ReactNode } from "react";
import { cell, head } from "./rows";

export type Column<T> = { name: string; cell: (row: T) => ReactNode; right?: boolean; hide?: "sm" | "md" };

const HIDE = { sm: "max-sm:hidden", md: "max-md:hidden" };

/** The first column names the row. Less important columns leave narrow screens. */
export function Table<T>({ columns, rows, id }: { columns: Column<T>[]; rows: T[]; id: (row: T) => string }) {
  const look = (column: Column<T>) => `${column.right ? "text-right whitespace-nowrap tabular-nums" : "text-left"} ${column.hide ? HIDE[column.hide] : ""}`;
  return (
    <table className="w-full border-separate border-spacing-0 text-sm">
      <thead>
        <tr>{columns.map((column) => <th key={column.name} scope="col" className={`${head} ${look(column)}`}>{column.name}</th>)}</tr>
      </thead>
      <tbody>
        {rows.map((row) => (
          <tr key={id(row)} className="group">
            {columns.map((column, i) => <td key={column.name} className={`${cell} ${look(column)} ${i ? "" : "font-semibold !text-ink [overflow-wrap:anywhere]"}`}>{i ? column.cell(row) : <div className="min-w-22">{column.cell(row)}</div>}</td>)}
          </tr>
        ))}
      </tbody>
    </table>
  );
}
