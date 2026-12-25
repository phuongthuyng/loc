import { Download } from "lucide-react";
import { useState } from "react";
import { useNavigate, useParams } from "react-router";
import useSWRInfinite from "swr/infinite";
import { columns, Page } from "@/components/shell";
import { Table } from "@/components/table";
import { Button, Chips, Facts, Notice, Panel, Side } from "@/components/ui";
import { api, type ApiError } from "@/lib/api";
import { csv, downloadCsv } from "@/lib/csv";
import { dayOf, exactTime, shortTime } from "@/lib/format";
import { AUDIT_GROUPS, auditAction, disputeText, ROLES, TARGETS } from "@/lib/labels";
import { useMay } from "@/lib/session";
import type { AuditLine } from "@/lib/types";

const SIZE = 50;
type Group = keyof typeof AUDIT_GROUPS;

const ACTORS = { STAFF: "Nhân viên", CUSTOMER: "Khách hàng", SYSTEM: "Hệ thống" };
const actor = (line: AuditLine) => line.actorName ?? ACTORS[line.actorType];
const target = (line: AuditLine) => TARGETS[line.targetType] ?? line.targetType;

const download = (lines: AuditLine[]) => downloadCsv(csv(
  ["Lúc", "Người thực hiện", "Vai trò", "Hành động", "Đối tượng", "Mã đối tượng", "Lý do", "IP", "Correlation ID"],
  lines.map((line) => [
    exactTime(line.createdAt), actor(line), line.role ? ROLES[line.role] : "", auditAction(line.action), target(line), line.targetId ?? "", disputeText(line.reason ?? ""),
    line.ip ?? "", line.correlationId ?? "",
  ]),
), `nhat-ky-${dayOf(new Date())}.csv`);

export function AuditPage() {
  const { id } = useParams();
  const allowed = useMay()("VIEW_AUDIT");
  const navigate = useNavigate();
  const [group, setGroup] = useState<Group>("ALL");
  const { data, error, size, setSize, isValidating } = useSWRInfinite<AuditLine[], ApiError>(
    (page, previous: AuditLine[] | null) => {
      if (!allowed || (previous && previous.length < SIZE)) return null;
      return `/audit-logs?limit=${SIZE}&action=${AUDIT_GROUPS[group].join(",")}${page ? `&before=${previous!.at(-1)!.id}` : ""}`;
    },
    api<AuditLine[]>,
    { revalidateFirstPage: false },
  );
  const lines = data?.flat();
  const chosen = lines?.find((line) => String(line.id) === id);
  return (
    <Page
      title="Nhật ký" needs="VIEW_AUDIT"
      action={<Button variant="outline" disabled={!lines?.length} onClick={() => download(lines!)}><Download size={18} aria-hidden /> Tải Excel</Button>}
    >
      <div className={columns}>
        <Panel>
          <Chips
            label="Lọc nhật ký" value={group}
            onChange={(next) => {
              setGroup(next);
              void navigate("/audit");
            }}
            options={[["ALL", "Tất cả"], ["PRIVATE", "Xem dữ liệu khách"], ["MONEY", "Thay đổi tiền"], ["ROLES", "Đổi quyền"], ["DENIED", "Bị từ chối"]]}
          />
          <Table
            rows={lines} error={error} id={(line) => String(line.id)} selected={id} to={(line) => `/audit/${line.id}`} empty="Chưa có dòng nhật ký nào."
            columns={[
              { name: "Hành động", cell: (line) => auditAction(line.action) },
              { name: "Người thực hiện", cell: actor },
              { name: "Đối tượng", hide: "md", cell: target },
              { name: "Thời gian", hide: "sm", cell: (line) => <span className="whitespace-nowrap">{shortTime(line.createdAt)}</span> },
            ]}
          />
          {data && data.at(-1)!.length === SIZE && <Button variant="outline" className="mt-4 w-full" busy={isValidating} onClick={() => void setSize(size + 1)}>Xem cũ hơn</Button>}
          <div className="mt-4"><Notice>Nhật ký không sửa, không xoá được, kể cả với Quản trị.</Notice></div>
        </Panel>
        <Side chosen={chosen && id}>
          {chosen ? <Line line={chosen} /> : <Panel><p className="text-sm text-ink-2">Chọn một dòng để xem trước và sau khi thay đổi.</p></Panel>}
        </Side>
      </div>
    </Page>
  );
}

const text = (value: unknown) => (value === undefined || value === null ? "Không có" : typeof value === "object" ? JSON.stringify(value) : String(value));

function Line({ line }: { line: AuditLine }) {
  const names = [...new Set([...Object.keys(line.before ?? {}), ...Object.keys(line.after ?? {})])];
  return (
    <>
      <Panel title={auditAction(line.action)}>
        <Facts
          items={[
            ["Lúc", exactTime(line.createdAt)],
            ["Người thực hiện", actor(line)],
            line.role ? ["Vai trò lúc đó", ROLES[line.role]] : null,
            ["Đối tượng", target(line)],
            line.targetId ? ["Mã đối tượng", line.targetId] : null,
            line.reason ? ["Lý do", disputeText(line.reason)] : null,
            ["IP", line.ip ?? "Không có"],
            ["Correlation ID", line.correlationId ?? "Không có"],
          ]}
        />
      </Panel>
      {names.length > 0 && (
        <Panel title={line.before ? "Trước và sau khi thay đổi" : "Nội dung"}>
          <Table
            rows={names} id={(name) => name} empty=""
            columns={[
              { name: "Mục", cell: (name) => name },
              ...(line.before ? [{ name: "Trước", cell: (name: string) => text(line.before![name]) }] : []),
              { name: line.before ? "Sau" : "Giá trị", cell: (name) => <span className="[overflow-wrap:anywhere]">{text(line.after?.[name])}</span> },
            ]}
          />
        </Panel>
      )}
    </>
  );
}
