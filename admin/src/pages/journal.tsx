import { Download } from "lucide-react";
import { useSearchParams } from "react-router";
import { LoadFailure } from "@/components/failure";
import { Page, stack } from "@/components/shell";
import { Button, Empty, Field, Loading, Notice, Panel, Stat } from "@/components/ui";
import { useApi } from "@/lib/api";
import { csv, downloadCsv } from "@/lib/csv";
import { count, date, dayOf, exactTime, vnd } from "@/lib/format";
import { ACCOUNTS, entryTitle } from "@/lib/labels";
import type { JournalDay } from "@/lib/types";

const LIMIT = 500;

function download({ date: day, entries }: JournalDay) {
  downloadCsv(csv(
    ["Lúc", "Bút toán", "Loại", "Mã", "Tài khoản kế toán", "Nợ", "Có"],
    entries.flatMap((entry) => entry.lines.map((line) => [
      exactTime(entry.createdAt), entry.id, entryTitle(entry), entry.reference ?? "", ACCOUNTS[line.account] ?? line.account,
      line.side === "DEBIT" ? line.amount : "", line.side === "CREDIT" ? line.amount : "",
    ])),
  ), `so-cai-${day}.csv`);
}

export function JournalPage() {
  const [params, setParams] = useSearchParams();
  const today = dayOf(new Date());
  const day = params.get("date") ?? today;
  const { data, error } = useApi<JournalDay>(`/journal?date=${encodeURIComponent(day)}&limit=${LIMIT}`, { keepPreviousData: true });
  return (
    <Page
      title="Sổ cái" needs="VIEW_LEDGER"
      action={<Button variant="outline" disabled={!data?.entries.length} onClick={() => download(data!)}><Download size={18} aria-hidden /> Tải Excel</Button>}
    >
      <div className={stack}>
        <Field label="Ngày" type="date" max={today} className="max-w-55" value={day} onChange={(e) => e.target.value && setParams({ date: e.target.value })} />
        {data ? <Entries day={data} /> : error ? <LoadFailure error={error} /> : <Loading />}
      </div>
    </Page>
  );
}

function Entries({ day }: { day: JournalDay }) {
  const off = day.debit - day.credit;
  return (
    <>
      <div className="grid gap-4 sm:grid-cols-3 lg:gap-6">
        <Stat name="Tổng Nợ" value={vnd(day.debit)} text={`${count(day.entryCount)} bút toán ngày ${date(day.date)}`} />
        <Stat name="Tổng Có" value={vnd(day.credit)} />
        <Stat name="Lệch" value={vnd(off)} text={off ? "Báo kỹ thuật ngay" : "Nợ bằng Có"} />
      </div>
      <Notice>Bút toán đã ghi thì không sửa, không xoá. Muốn sửa sai phải ghi một bút toán đảo.</Notice>
      {!day.entries.length && <Panel><Empty>Ngày này chưa có bút toán nào.</Empty></Panel>}
      {day.entries.map((entry) => (
        <Panel key={entry.id} title={entryTitle(entry)} action={<span className="text-caption text-ink-2">{[entry.reference, exactTime(entry.createdAt)].filter(Boolean).join(" · ")}</span>}>
          <table className="w-full border-separate border-spacing-0 text-sm">
            <thead>
              <tr className="text-caption text-ink-2">
                <th scope="col" className="rounded-l-sm bg-page px-4 py-2 text-left font-medium max-sm:px-2">Tài khoản kế toán</th>
                <th scope="col" className="w-1/4 bg-page px-4 py-2 text-right font-medium max-sm:px-2">Nợ</th>
                <th scope="col" className="w-1/4 rounded-r-sm bg-page px-4 py-2 text-right font-medium max-sm:px-2">Có</th>
              </tr>
            </thead>
            <tbody>
              {entry.lines.map((line, i) => (
                <tr key={i} className="tabular-nums">
                  <td className="px-4 pt-3 font-semibold max-sm:px-2">{ACCOUNTS[line.account] ?? line.account}</td>
                  <td className="px-4 pt-3 text-right max-sm:px-2">{line.side === "DEBIT" && vnd(line.amount)}</td>
                  <td className="px-4 pt-3 text-right max-sm:px-2">{line.side === "CREDIT" && vnd(line.amount)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </Panel>
      ))}
      {day.entryCount > day.entries.length && <p className="text-center text-sm text-ink-2">Hiện {count(day.entries.length)} bút toán mới nhất trong {count(day.entryCount)}. Tổng ở trên tính cả ngày.</p>}
    </>
  );
}
