import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Badge, Button, Checkbox, Field, linkClass, Loading, Notice, Panel, Problem, useAction } from "@/components/ui";
import { bank, reloadAll } from "@/lib/api";
import { dateTime } from "@/lib/format";
import type { Webhook } from "@/lib/types";
import { useShop, useShopData } from "@/lib/use-shop";

/** @param onSecret gets the signing secret, which the backend shows only when the address is created */
export function WebhookPanel({ onSecret }: { onSecret: (secret: string) => void }) {
  const { shop } = useShop();
  const { data: webhook, error } = useShopData<Webhook>(`/merchants/${shop.id}/webhook`, { shouldRetryOnError: false });
  const missing = error?.code === "webhook_not_found";
  return (
    <Panel title="Webhook" action={webhook && <Link href="/shop/developers/webhooks" className={linkClass}>Xem nhật ký</Link>}>
      {error && !missing ? <Problem error={error} /> : !webhook && !missing ? <Loading rows={2} /> : <WebhookForm key={webhook?.url} webhook={webhook} onSecret={onSecret} />}
    </Panel>
  );
}

function WebhookForm({ webhook, onSecret }: { webhook?: Webhook; onSecret: (secret: string) => void }) {
  const { shop } = useShop();
  const router = useRouter();
  const [url, setUrl] = useState(webhook?.url ?? "");
  const [enabled, setEnabled] = useState(webhook?.enabled ?? true);
  const { busy, error, run } = useAction();
  const path = `/merchants/${shop.id}/webhook`;
  return (
    <form className="space-y-4" onSubmit={(e) => {
      e.preventDefault();
      void run(async () => {
        const saved = await bank<Webhook>(path, { method: "PUT", body: { url: url.trim(), enabled } });
        if (saved.secret) onSecret(saved.secret);
        await reloadAll();
      });
    }}>
      {webhook && !webhook.enabled && <Notice tone="warning">Webhook đang tắt. Thông báo mới được giữ 7 ngày và gửi khi bạn bật lại.</Notice>}
      {webhook?.enabled && webhook.failingSince && <Notice tone="warning">Website không nhận được thông báo từ {dateTime(webhook.failingSince)}. Sau 3 ngày Lộc sẽ tự tắt webhook.</Notice>}
      <Field label="Địa chỉ nhận thông báo" type="url" maxLength={500} placeholder="https://" value={url} onChange={(e) => setUrl(e.target.value)} hint="Lộc ký mỗi thông báo bằng HMAC-SHA256 để bạn kiểm tra" />
      <div className="flex flex-wrap gap-2" aria-label="Sự kiện được gửi">
        {["payment.succeeded", "payment.failed", "refund.succeeded", "refund.failed", "settlement.paid", "settlement.failed"].map((event) => <Badge key={event} tone="neutral">{event}</Badge>)}
      </div>
      {webhook && <Checkbox label="Gửi thông báo tới địa chỉ này" checked={enabled} onChange={setEnabled} />}
      <Problem error={error} />
      <div className="flex flex-wrap gap-3">
        <Button type="submit" busy={busy} disabled={!url.trim() || (url.trim() === webhook?.url && enabled === webhook.enabled)}>Lưu</Button>
        {webhook?.enabled && (
          <Button variant="outline" disabled={busy} onClick={() => run(async () => {
            await bank(`${path}/test`, { method: "POST" });
            router.push("/shop/developers/webhooks");
          })}>Gửi thử</Button>
        )}
      </div>
    </form>
  );
}
