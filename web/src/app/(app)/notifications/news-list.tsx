"use client";

import Link from "next/link";
import { useEffect } from "react";
import { PageTitle } from "@/components/shell";
import { Badge, Empty, Loading, Notice, Panel, Problem } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import { shortTime } from "@/lib/format";
import type { News } from "@/lib/types";

/** The links are written for the app, and some of its screens have another address here or none. */
function pageOf(link: string | null) {
  if (!link) return null;
  if (link.startsWith("/security")) return "/security";
  return /^\/(transfer|transactions|cards|savings|spending|account)(\/|$)/.test(link) ? link : null;
}

export function NewsList() {
  const { data: news, error } = useBank<News[]>("/notifications");
  useEffect(() => () => { void bank("/notifications/read", { method: "POST" }).then(reloadAll).catch(() => undefined); }, []);
  return (
    <>
      <PageTitle>Thông báo</PageTitle>
      <Panel className="max-w-[760px]">
        <Problem error={error} />
        {!news ? !error && <Loading /> : !news.length ? <Empty>Chưa có thông báo. Tiền vào, tiền ra và cảnh báo bảo mật sẽ hiện ở đây.</Empty> : (
          <ul className="divide-y divide-subtle">
            {news.map((n) => {
              const page = pageOf(n.link);
              return (
                <li key={n.id} className="flex items-start justify-between gap-4 py-3">
                  <div className="min-w-0">
                    {page ? <Link href={page} className="text-sm font-semibold hover:text-brand hover:underline">{n.title}</Link> : <p className="text-sm font-semibold">{n.title}</p>}
                    <p className="text-sm break-words text-ink-2">{[n.body, shortTime(n.createdAt)].filter(Boolean).join(", ")}</p>
                  </div>
                  {!n.read && <Badge tone="warning">Mới</Badge>}
                </li>
              );
            })}
          </ul>
        )}
        <div className="mt-4"><Notice>Chọn loại thông báo muốn nhận trong app Lộc.</Notice></div>
      </Panel>
    </>
  );
}
