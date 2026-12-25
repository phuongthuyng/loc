"use client";

import { RefreshCw } from "lucide-react";
import { useState } from "react";
import { columns, PageTitle, stack } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, ButtonLink, Chips, Empty, Facts, Loading, Notice, Panel, Problem, useAction } from "@/components/ui";
import { bank, reloadAll } from "@/lib/api";
import { dateTime, shortTime } from "@/lib/format";
import { WEBHOOK_STATUS } from "@/lib/orders";
import type { WebhookMessage } from "@/lib/types";
import { useShop, useShopData } from "@/lib/use-shop";
import { Code } from "../code";

const ERRORS: Record<string, string> = {
  TIMEOUT: "Website trả lời quá chậm",
  CONNECTION_FAILED: "Không kết nối được tới website",
  ADDRESS_NOT_ALLOWED: "Địa chỉ không được phép",
};

const answer = ({ responseCode, error }: WebhookMessage["deliveries"][number]) =>
  responseCode ? `Website trả về ${responseCode}` : ERRORS[error ?? ""] ?? "Không gửi được";

export function WebhookLog() {
  const { shop, may } = useShop();
  const [filter, setFilter] = useState<"ALL" | "RETRYING" | "EXHAUSTED">("ALL");
  const [chosen, setChosen] = useState<string | null>(null);
  const { data, error } = useShopData<WebhookMessage[]>(may("MANAGE") ? `/merchants/${shop.id}/webhook/messages?limit=100` : null, { refreshInterval: 3000 });
  const messages = data?.filter((message) => filter === "ALL" || message.status === filter);
  const message = messages?.find(({ id }) => id === chosen) ?? messages?.[0];
  if (!may("MANAGE")) return <Notice tone="warning">Chỉ chủ shop xem được nhật ký webhook.</Notice>;
  return (
    <>
      <PageTitle action={<ButtonLink href="/shop/developers" variant="outline">Về Tích hợp API</ButtonLink>}>Nhật ký webhook</PageTitle>
      <div className={stack}>
        <Panel>
          <div className="mb-4"><Chips label="Trạng thái" value={filter} onChange={setFilter} options={[["ALL", "Tất cả"], ["RETRYING", "Đang gửi lại"], ["EXHAUSTED", "Hết lượt gửi"]]} /></div>
          {error?.code === "webhook_not_found" ? <Empty>Cửa hàng chưa có địa chỉ nhận thông báo.</Empty> : <Problem error={error} />}
          {!messages ? !error && <Loading rows={4} /> : !messages.length ? <Empty>Chưa có thông báo nào ở mục này.</Empty> : (
            <Table rows={messages} id={({ id }) => id} columns={[
              { name: "Sự kiện", cell: (m) => <button type="button" aria-pressed={m.id === message?.id} onClick={() => setChosen(m.id)} className={`text-left hover:underline ${m.id === message?.id ? "text-brand" : ""}`}>{m.event}</button> },
              { name: "Thời gian", hide: "sm", cell: (m) => <span className="whitespace-nowrap">{shortTime(m.createdAt)}</span> },
              { name: "Website trả về", hide: "md", cell: (m) => m.deliveries.at(-1)?.responseCode ?? (m.deliveries.length ? "Không trả lời" : "Chưa gửi") },
              { name: "Số lần gửi", right: true, hide: "md", cell: (m) => m.deliveries.length },
              { name: "Trạng thái", cell: (m) => <Badge tone={WEBHOOK_STATUS[m.status].tone}>{WEBHOOK_STATUS[m.status].text}</Badge> },
            ]} />
          )}
        </Panel>
        {message && <Message key={message.id} message={message} />}
      </div>
    </>
  );
}

function Message({ message }: { message: WebhookMessage }) {
  const { shop } = useShop();
  const { busy, error, run } = useAction();
  return (
    <div className={columns}>
      <Panel title={message.event} action={message.status !== "DELIVERED" && (
        <Button busy={busy} onClick={() => run(async () => {
          await bank(`/merchants/${shop.id}/webhook/messages/${message.id}/resend`, { method: "POST" });
          await reloadAll();
        })}><RefreshCw size={18} aria-hidden /> Gửi lại ngay</Button>
      )}>
        <Problem error={error} />
        {message.deliveries.length ? (
          <Facts items={message.deliveries.map((d) => [`Lần ${d.attemptNo}, ${dateTime(d.createdAt)}`, `${answer(d)}, ${d.durationMs} ms`] as const)} />
        ) : <Empty>Chưa gửi lần nào.</Empty>}
        {message.status === "RETRYING" && <p className="mt-3 text-sm text-ink-2">Lộc tự gửi lại lúc {dateTime(message.nextAttemptAt)}.</p>}
      </Panel>
      <Panel title="Nội dung gửi"><Code>{JSON.stringify(JSON.parse(message.body), null, 2)}</Code></Panel>
    </div>
  );
}
