"use client";

import { Plus, ShieldCheck } from "lucide-react";
import { useState } from "react";
import { columns, PageTitle, stack } from "@/components/shell";
import { CopyButton } from "@/components/copy-button";
import { Badge, Button, Dialog, Empty, Loading, Notice, Panel, PinDialog, Problem, useAction } from "@/components/ui";
import { bank, reloadAll } from "@/lib/api";
import { date, dateTime, dayOf } from "@/lib/format";
import type { Tone } from "@/lib/labels";
import type { ApiKey } from "@/lib/types";
import { useShop, useShopData } from "@/lib/use-shop";
import { Code } from "./code";
import { WebhookPanel } from "./webhook-panel";

const KEY_STATUS: Record<ApiKey["status"], [string, Tone]> = {
  ACTIVE: ["Đang dùng", "positive"],
  EXPIRED: ["Hết hạn", "warning"],
  REVOKED: ["Đã thu hồi", "neutral"],
};

const REQUEST = `POST /api/v1/payment-requests
Authorization: Bearer {API_KEY}
Idempotency-Key: gb-2048-pay-1

{
  "orderId": "GB-2048",
  "amount": 630000,
  "currency": "VND",
  "returnUrl": "https://..."
}`;

const RESPONSE = `201 Created
{
  "id": "pay_...",
  "status": "PENDING",
  "checkoutUrl": "https://..."
}`;

const SIGNATURE = `Loc-Signature: t=1798000000,v1=...

v1 = HMAC-SHA256(secret, t + "." + body)`;

export function Developers() {
  const { may } = useShop();
  const [creating, setCreating] = useState(false);
  const [secret, setSecret] = useState<{ title: string; value: string } | null>(null);
  const { shop } = useShop();
  if (!may("MANAGE")) return <Notice tone="warning">Chỉ chủ shop mở được phần khoá API và webhook.</Notice>;
  return (
    <>
      <PageTitle action={<Button onClick={() => setCreating(true)}><Plus size={18} aria-hidden /> Tạo khoá mới</Button>}>Tích hợp API</PageTitle>
      <div className={columns}>
        <div className={stack}>
          <Keys />
          <WebhookPanel onSecret={(value) => setSecret({ title: "Mã bí mật của webhook", value })} />
        </div>
        <Panel title="Tạo yêu cầu thanh toán">
          <Code>{REQUEST}</Code>
          <h3 className="mt-4 mb-2 text-sm font-semibold">Trả về</h3>
          <Code>{RESPONSE}</Code>
          <p className="mt-3 text-sm text-ink-2">Gửi lại cùng Idempotency-Key thì nhận lại kết quả cũ, không tạo thêm đơn.</p>
          <h3 className="mt-4 mb-2 text-sm font-semibold">Kiểm tra chữ ký webhook</h3>
          <Code>{SIGNATURE}</Code>
          <p className="mt-3 text-sm text-ink-2">Trả về mã 200 khi đã nhận. Mã khác thì Lộc gửi lại, tối đa 5 lần.</p>
        </Panel>
      </div>
      {creating && (
        <PinDialog
          title="Tạo khoá API mới" text="Khoá có thể tạo đơn và hoàn tiền thay cửa hàng, nên Lộc cần mã PIN của bạn." action="Tạo khoá" onClose={() => setCreating(false)}
          onSubmit={async (pin) => {
            const { key } = await bank<{ key: string }>(`/merchants/${shop.id}/api-keys`, { method: "POST", body: { pin } });
            await reloadAll();
            setCreating(false);
            setSecret({ title: "Khoá API mới", value: key });
          }}
        />
      )}
      {secret && (
        <Dialog title={secret.title} onClose={() => setSecret(null)}>
          <div className="space-y-4">
            <Notice tone="warning">Chỉ hiện một lần này. Lưu vào máy chủ của bạn trước khi đóng.</Notice>
            <p className="rounded-md bg-page p-3 font-mono text-sm break-all">{secret.value}</p>
            <CopyButton text={secret.value} className="w-full" />
          </div>
        </Dialog>
      )}
    </>
  );
}

function Keys() {
  const { shop } = useShop();
  const { data: keys, error } = useShopData<ApiKey[]>(`/merchants/${shop.id}/api-keys`);
  const [revoking, setRevoking] = useState<ApiKey | null>(null);
  const { busy, error: failure, run } = useAction();
  return (
    <Panel title="Khoá API">
      <Problem error={error} />
      {!keys ? !error && <Loading rows={2} /> : !keys.length ? <Empty>Chưa có khoá nào. Tạo khoá để website của bạn gọi API.</Empty> : (
        <ul className="space-y-3">
          {keys.map((key) => {
            const [text, tone] = KEY_STATUS[key.status];
            return (
              <li key={key.id} className="flex flex-wrap items-center justify-between gap-3 rounded-md bg-page p-4 text-sm">
                <div className="min-w-0">
                  <p className="flex flex-wrap items-center gap-3 font-semibold"><span className="font-mono break-all">{key.hint}</span><Badge tone={tone}>{text}</Badge></p>
                  <p className="mt-1 text-ink-2">Hết hạn {date(dayOf(key.expiresAt))}. {key.lastUsedAt ? `Dùng lần cuối ${dateTime(key.lastUsedAt)}` : "Chưa dùng lần nào"}.</p>
                </div>
                {key.status === "ACTIVE" && <Button variant="outline" onClick={() => setRevoking(key)}>Thu hồi</Button>}
              </li>
            );
          })}
        </ul>
      )}
      <div className="mt-4"><Notice tone="warning" icon={<ShieldCheck size={18} aria-hidden />}>Chỉ gọi API từ máy chủ của bạn. Đừng đặt khoá trong app hoặc trang web.</Notice></div>
      {revoking && (
        <Dialog title="Thu hồi khoá API?" onClose={() => setRevoking(null)}>
          <p className="mb-4 text-sm text-ink-2">Website đang dùng khoá <span className="font-mono">{revoking.hint}</span> sẽ không tạo được đơn nữa. Không khôi phục lại được.</p>
          <Problem error={failure} />
          <Button className="mt-4 w-full" variant="danger" busy={busy} onClick={() => run(async () => {
            await bank(`/merchants/${shop.id}/api-keys/${revoking.id}`, { method: "DELETE" });
            await reloadAll();
            setRevoking(null);
          })}>Thu hồi</Button>
        </Dialog>
      )}
    </Panel>
  );
}
