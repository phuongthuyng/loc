"use client";

import { bank, reloadAll } from "@/lib/api";
import { CATEGORIES } from "@/lib/labels";
import type { Category, Entry } from "@/lib/types";
import { Problem, useAction } from "./ui";

/** Remembering the choice sorts later payments to the same name the same way. */
export function CategorySelect({ entry }: { entry: Entry }) {
  const { busy, error, run } = useAction();
  if (!entry.category) return "Thu nhập";
  return (
    <>
      <select
        aria-label={`Danh mục của ${entry.counterparty}`} value={entry.category} disabled={busy}
        className="min-h-9 rounded-sm border border-line bg-white px-2 text-sm font-semibold"
        onChange={(e) => {
          const category = e.target.value as Category;
          void run(async () => {
            await bank(`/finance/entries/${entry.id}/category`, { method: "PUT", body: { category, remember: true } });
            await reloadAll();
          });
        }}
      >
        {Object.entries(CATEGORIES).map(([code, name]) => <option key={code} value={code}>{name}</option>)}
      </select>
      <Problem error={error} />
    </>
  );
}
