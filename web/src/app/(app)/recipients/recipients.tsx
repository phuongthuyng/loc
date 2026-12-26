"use client";

import { Smartphone } from "lucide-react";
import { useState } from "react";
import { PageTitle } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Empty, Field, Loading, Notice, Panel, Problem } from "@/components/ui";
import { useBank } from "@/lib/api";
import { maskAccount, plain } from "@/lib/format";
import { bankName } from "@/lib/labels";
import type { Recipient } from "@/lib/types";

export function Recipients() {
  const { data: recipients, error } = useBank<Recipient[]>("/recipients");
  const [query, setQuery] = useState("");
  const found = recipients?.filter((r) => plain(`${r.name} ${r.nickname ?? ""} ${r.accountNo} ${bankName(r.bank)}`).includes(plain(query.trim())));
  return (
    <>
      <PageTitle>Người nhận</PageTitle>
      <Panel>
        <Problem error={error} />
        {!found ? !error && <Loading /> : (
          <div className="space-y-4">
            <Field label="Tìm người nhận" type="search" placeholder="Tên, số tài khoản hoặc ngân hàng" value={query} onChange={(e) => setQuery(e.target.value)} />
            {!found.length ? <Empty>{recipients?.length ? "Không tìm thấy ai." : "Chưa lưu ai. Người bạn lưu trên app sẽ hiện ở đây."}</Empty> : (
              <Table rows={found} id={(r) => r.id} columns={[
                { name: "Người nhận", cell: (r) => r.name },
                { name: "Ngân hàng", cell: (r) => bankName(r.bank) },
                { name: "Số tài khoản", cell: (r) => maskAccount(r.accountNo), hide: "sm" },
                { name: "Tên gợi nhớ", cell: (r) => r.nickname ?? "Không có", hide: "md" },
                { name: "Loại", cell: (r) => <Badge tone={r.favourite ? "positive" : "neutral"}>{r.favourite ? "Hay chuyển" : "Đã lưu"}</Badge> },
              ]} />
            )}
            <Notice icon={<Smartphone size={18} aria-hidden />}>Thêm hoặc xoá người nhận làm trên app, vì cần mã PIN.</Notice>
          </div>
        )}
      </Panel>
    </>
  );
}
