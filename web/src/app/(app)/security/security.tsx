"use client";

import { useState } from "react";
import { columns, PageTitle, stack } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, Dialog, Empty, Facts, Loading, Panel, Problem, useAction } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import { shortTime } from "@/lib/format";
import type { Tone } from "@/lib/labels";
import type { OpenSession, SignIn } from "@/lib/types";

const UNNAMED = "Thiết bị không rõ tên";
const isStrange = (s: SignIn) => s.outcome === "OK" && s.newDevice && !s.answer;

function outcome(s: SignIn): [string, Tone] {
  if (s.outcome === "WRONG_PIN") return ["Sai PIN", "warning"];
  if (s.outcome === "REFUSED" || s.answer === "NOT_MINE") return ["Đã chặn", "negative"];
  return isStrange(s) ? ["Lạ", "negative"] : ["Thành công", "positive"];
}

export function Security() {
  const { data: sessions, error } = useBank<OpenSession[]>("/security/sessions");
  const { data: signIns } = useBank<SignIn[]>("/security/sign-ins");
  const [asking, setAsking] = useState(false);
  const { busy, error: failure, run } = useAction();
  const strange = signIns?.find(isStrange);
  const answer = (path: string) => run(async () => {
    await bank(`/security/sign-ins/${strange!.id}/${path}`, { method: "POST" });
    await reloadAll();
  });
  const others = sessions?.some((s) => !s.current);
  return (
    <>
      <PageTitle action={others && <Button variant="outline" onClick={() => setAsking(true)}>Đăng xuất mọi thiết bị khác</Button>}>Bảo mật</PageTitle>
      <div className={columns}>
        <div className={stack}>
          <Panel title="Thiết bị đang đăng nhập">
            <Problem error={error} />
            {!sessions ? !error && <Loading /> : (
              <Table rows={sessions} id={(s) => s.id} columns={[
                { name: "Thiết bị", cell: (s) => s.device ?? UNNAMED },
                { name: "Lần cuối", cell: (s) => (s.current ? "Đang hoạt động" : shortTime(s.lastUsedAt)) },
                { name: "Trạng thái", cell: (s) => <Badge tone={s.current ? "positive" : "neutral"}>{s.current ? "Phiên này" : "Đang đăng nhập"}</Badge>, hide: "sm" },
              ]} />
            )}
          </Panel>
          <Panel title="Lịch sử đăng nhập">
            {!signIns ? <Loading /> : !signIns.length ? <Empty>Chưa có lần đăng nhập nào.</Empty> : (
              <Table rows={signIns} id={(s) => s.id} columns={[
                { name: "Thiết bị", cell: (s) => s.deviceName ?? UNNAMED },
                { name: "Địa chỉ mạng", cell: (s) => s.ipAddress ?? "Không rõ", hide: "md" },
                { name: "Lúc", cell: (s) => shortTime(s.createdAt) },
                { name: "Kết quả", cell: (s) => { const [text, tone] = outcome(s); return <Badge tone={tone}>{text}</Badge>; } },
              ]} />
            )}
          </Panel>
        </div>
        <div className={stack}>
          {strange && (
            <Panel title="Có đăng nhập lạ">
              <p className="mb-4 text-sm text-ink-2">{strange.deviceName ?? UNNAMED}, {shortTime(strange.createdAt).toLowerCase()}. Không phải bạn thì đăng xuất máy đó ngay.</p>
              <div className="grid gap-3">
                <Problem error={!asking && failure} />
                <Button variant="danger" busy={busy} onClick={() => answer("lock")}>Đăng xuất máy lạ</Button>
                <Button variant="outline" disabled={busy} onClick={() => answer("confirmation")}>Đúng là máy của tôi</Button>
              </div>
            </Panel>
          )}
          <Panel title="Phiên web"><Facts items={[["Tự đăng xuất", "Sau 5 phút không dùng"], ["Đổi mã PIN", "Chỉ trên app"]]} /></Panel>
        </div>
      </div>
      {asking && (
        <Dialog title="Đăng xuất mọi thiết bị khác?" onClose={() => setAsking(false)}>
          <div className="grid gap-4">
            <p className="text-sm text-ink-2">Chỉ trình duyệt này còn đăng nhập. Nếu thấy thiết bị lạ, hãy đổi cả mã PIN trên app.</p>
            <Problem error={failure} />
            <Button variant="danger" busy={busy} onClick={() => run(async () => { await bank("/security/sessions", { method: "DELETE" }); setAsking(false); await reloadAll(); })}>Đăng xuất</Button>
          </div>
        </Dialog>
      )}
    </>
  );
}
