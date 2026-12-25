import { Link } from "react-router";
import { LoadFailure } from "@/components/failure";
import { columns, Page, stack } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, linkClass, Loading, Panel, Stat } from "@/components/ui";
import { useApi } from "@/lib/api";
import { count, date, dayOf, percent, shortTime, waited } from "@/lib/format";
import { TASKS, type Label } from "@/lib/labels";
import { useMay } from "@/lib/session";
import type { Overview } from "@/lib/types";

const DAY = 86_400_000;

export function OverviewPage() {
  const { data, error } = useApi<Overview>("/overview");
  return (
    <Page title="Tổng quan">
      {data ? <Content {...data} /> : error ? <LoadFailure error={error} /> : <Loading />}
    </Page>
  );
}

function Content({ transfers, health, waiting }: Overview) {
  const may = useMay();
  const finished = transfers.succeeded + transfers.failed;
  const open = waiting.reduce((sum, task) => sum + task.count, 0);
  const oldest = waiting.map((task) => task.since).sort()[0];
  return (
    <div className={stack}>
      <div className="grid gap-4 sm:grid-cols-2 lg:gap-6 xl:grid-cols-4">
        <Stat name="Giao dịch hôm nay" value={count(transfers.today)} text={`Hôm qua ${count(transfers.yesterday)}`} />
        <Stat name="Tỷ lệ thành công" value={finished ? percent(transfers.succeeded / finished) : "–"} text={`${count(transfers.failed)} lệnh thất bại`} />
        <Stat name="Đang chờ ngân hàng" value={count(transfers.open)} text={`${count(health.unanswered)} lệnh chưa rõ kết quả`} />
        <Stat name="Việc cần làm" value={count(open)} text={oldest ? `Lâu nhất ${waited(oldest)}` : "Không có việc nào chờ"} />
      </div>
      <div className={columns}>
        <Panel title={`Giao dịch mỗi 2 giờ, ${date(dayOf(new Date()))}`}><Hours counts={transfers.perTwoHours} /></Panel>
        <Panel title="Tình trạng hệ thống"><Health {...health} mayOpenWebhooks={may("VIEW_MERCHANTS")} /></Panel>
      </div>
      <Panel title="Cần làm trước">
        <Table
          rows={waiting} id={(task) => task.task} empty="Không có việc nào đang chờ bạn." to={(task) => TASKS[task.task].href}
          columns={[
            { name: "Việc", cell: (task) => `${count(task.count)} ${TASKS[task.task].text}` },
            { name: "Nhóm", hide: "sm", cell: (task) => TASKS[task.task].group },
            { name: "Chờ từ", hide: "sm", cell: (task) => shortTime(task.since) },
            { name: "Mức", cell: (task) => <Badge label={Date.now() - Date.parse(task.since) > DAY ? { text: "Cao", tone: "negative" } : { text: "Vừa", tone: "warning" }} /> },
          ]}
        />
      </Panel>
    </div>
  );
}

function Hours({ counts }: { counts: number[] }) {
  const highest = Math.max(...counts, 1);
  return (
    <ul className="flex h-52 items-stretch gap-1.5 sm:gap-3">
      {counts.map((value, i) => {
        const top = value === highest;
        return (
          <li key={i} className="flex min-w-0 flex-1 flex-col text-center text-caption" title={`${i * 2} giờ đến ${i * 2 + 2} giờ: ${count(value)} giao dịch`}>
            <div className="flex min-h-0 flex-1 flex-col justify-end">
              <span className={top ? "font-semibold text-brand" : "text-ink-2"}>{value > 0 && count(value)}</span>
              <div className={`mt-1 min-h-1 rounded-sm ${top ? "bg-brand" : "bg-brand-soft"}`} style={{ height: `${(value / highest) * 82}%` }} />
            </div>
            <span className={`mt-1.5 ${top ? "font-semibold" : "text-ink-2"}`}>{String(i * 2).padStart(2, "0")}h</span>
          </li>
        );
      })}
    </ul>
  );
}

function Health({ accountsOff, ledgerCheckedAt, unsentEvents, unanswered, failingWebhooks, mayOpenWebhooks }: Overview["health"] & { mayOpenWebhooks: boolean }) {
  const fine: Label = { text: "Ổn", tone: "positive" };
  const rows: [string, string, Label][] = [
    ["Sổ cái", accountsOff === null ? "Chưa đối soát lần nào" : accountsOff ? `${count(accountsOff)} tài khoản lệch với bút toán` : `Số dư khớp bút toán, kiểm lúc ${shortTime(ledgerCheckedAt!)}`,
      accountsOff === null ? { text: "Chưa kiểm", tone: "neutral" } : accountsOff ? { text: "Lệch", tone: "negative" } : fine],
    ["Hàng đợi sự kiện", unsentEvents ? `${count(unsentEvents)} sự kiện chờ quá 30 giây` : "Không có sự kiện nào bị trễ", unsentEvents ? { text: "Chậm", tone: "warning" } : fine],
    ["Ngân hàng", unanswered ? `${count(unanswered)} lệnh chưa rõ kết quả` : "Lệnh nào cũng có câu trả lời", unanswered ? { text: "Theo dõi", tone: "warning" } : fine],
    ["Webhook", failingWebhooks ? `${count(failingWebhooks)} cửa hàng không nhận được` : "Cửa hàng nào cũng nhận được", failingWebhooks ? { text: "Theo dõi", tone: "warning" } : fine],
  ];
  return (
    <>
      <ul>
        {rows.map(([name, text, label]) => (
          <li key={name} className="flex items-center justify-between gap-4 border-b border-subtle py-3 text-sm last:border-0">
            <div className="min-w-0"><p className="font-semibold">{name}</p><p className="text-ink-2">{text}</p></div>
            <Badge label={label} />
          </li>
        ))}
      </ul>
      {failingWebhooks > 0 && mayOpenWebhooks && <Link to="/merchants/webhooks" className={`${linkClass} text-sm`}>Xem thông báo lỗi</Link>}
    </>
  );
}
