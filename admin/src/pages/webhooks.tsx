import { ArrowLeft } from "lucide-react";
import { Page } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, ButtonLink, Panel } from "@/components/ui";
import { useApi } from "@/lib/api";
import { shortTime } from "@/lib/format";
import type { FailedWebhook } from "@/lib/types";

export function WebhooksPage() {
  const { data, error } = useApi<FailedWebhook[]>("/merchants/failed-webhooks?limit=100");
  return (
    <Page title="Thông báo lỗi" needs="VIEW_MERCHANTS" action={<ButtonLink to="/merchants" variant="outline"><ArrowLeft size={18} aria-hidden /> Về cửa hàng</ButtonLink>}>
      <Panel>
        <Table
          rows={data} error={error} id={(message) => message.id} empty="Mọi thông báo đều đã tới cửa hàng."
          columns={[
            { name: "Cửa hàng", cell: (message) => <>{message.merchantName}<span className="block text-caption font-normal text-ink-2">{message.url}</span></> },
            { name: "Sự kiện", hide: "md", cell: (message) => message.event },
            { name: "Lần thử", right: true, hide: "sm", cell: (message) => message.attemptCount },
            { name: "Lỗi gần nhất", hide: "sm", cell: (message) => (message.responseCode ? `Máy chủ trả mã ${message.responseCode}` : message.error ? "Không kết nối được" : "Đang gửi lại") },
            { name: "Tạo lúc", hide: "md", cell: (message) => shortTime(message.createdAt) },
            {
              name: "Trạng thái",
              cell: (message) => <Badge label={message.status === "RETRYING" ? { text: `Thử lại ${shortTime(message.nextAttemptAt)}`, tone: "warning" } : { text: "Đã dừng gửi", tone: "negative" }} />,
            },
          ]}
        />
        <p className="mt-4 text-caption text-ink-2">Lộc tự gửi lại tối đa 5 lần. Sau đó cửa hàng bấm gửi lại trong trang Kết nối của họ.</p>
      </Panel>
    </Page>
  );
}
