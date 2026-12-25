/** Spreadsheets run a cell that starts with one of these signs as a formula, and names come from other people. */
function cell(value: string | number) {
  const text = typeof value === "string" && /^[=+\-@\t\r]/.test(value) ? `'${value}` : String(value);
  return `"${text.replaceAll('"', '""')}"`;
}

export function csv(head: string[], rows: (string | number)[][]): string {
  // The mark at the start makes Excel read the Vietnamese letters correctly.
  return `\uFEFF${[head, ...rows].map((line) => line.map(cell).join(",")).join("\r\n")}`;
}

export function downloadCsv(content: string, name: string) {
  const link = document.createElement("a");
  link.href = URL.createObjectURL(new Blob([content], { type: "text/csv;charset=utf-8" }));
  link.download = name;
  link.click();
  URL.revokeObjectURL(link.href);
}
