"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { columns, PageTitle } from "@/components/shell";
import { AmountField, Avatar, Button, ButtonLink, Field, Notice, Panel, Problem, Select, useAction } from "@/components/ui";
import { initials } from "@/lib/format";
import { vnd } from "@/lib/money";
import type { Order } from "@/lib/types";
import { useMoneyRequest } from "@/lib/use-money-request";
import { useShop } from "@/lib/use-shop";

const LIFETIMES: [string, string][] = [["15", "15 phút"], ["60", "1 giờ"], ["1440", "1 ngày"], ["10080", "7 ngày"], ["43200", "30 ngày"]];

const newCode = () => `LINK-${crypto.randomUUID().slice(0, 8).toUpperCase()}`;

export function NewLink() {
  const { shop, may } = useShop();
  const router = useRouter();
  const [description, setDescription] = useState("");
  const [amount, setAmount] = useState(0);
  const [minutes, setMinutes] = useState("1440");
  const [code, setCode] = useState("");
  // Stays the same between tries, so that a try with an unknown result is not repeated as another order.
  const [ownCode] = useState(newCode);
  const send = useMoneyRequest(shop.id);
  const { busy, error, run } = useAction();
  return (
    <>
      <PageTitle action={<ButtonLink href="/shop/links" variant="outline">Về Link thanh toán</ButtonLink>}>Tạo link thanh toán</PageTitle>
      {!may("CREATE_PAYMENT") ? <Notice tone="warning">Vai trò của bạn chỉ xem được đơn, không tạo được link thanh toán.</Notice> : (
        <div className={columns}>
          <Panel>
            <form className="space-y-4" onSubmit={(e) => {
              e.preventDefault();
              void run(async () => {
                const order = await send<Order>("/payment-requests", {
                  orderId: code || ownCode, amount, currency: "VND", description: description.trim(), expiresInMinutes: Number(minutes),
                });
                router.push(`/shop/orders/${order.id}`);
              });
            }}>
              <Field label="Tên khoản thu" maxLength={140} value={description} onChange={(e) => setDescription(e.target.value)} hint="Khách sẽ thấy tên này" />
              <div className="grid gap-4 sm:grid-cols-2">
                <AmountField value={amount} onChange={setAmount} />
                <Select label="Link dùng được trong" value={minutes} onChange={setMinutes} options={LIFETIMES} />
              </div>
              <Field
                label="Mã đơn của bạn (không bắt buộc)" maxLength={64} autoComplete="off" value={code} hint="Chữ không dấu, số, dấu chấm và gạch. Bỏ trống thì Lộc tự đặt mã."
                onChange={(e) => setCode(e.target.value.replace(/[^A-Za-z0-9._-]/g, ""))}
              />
              <Problem error={error} />
              <Button type="submit" busy={busy} disabled={!description.trim() || !amount}>Tạo link</Button>
            </form>
          </Panel>
          <Panel title="Khách sẽ thấy">
            <div className="flex flex-col items-center gap-2 py-4 text-center">
              <Avatar text={initials(shop.name)} tone="solid" />
              <p className="text-sm font-semibold">{shop.name}</p>
              <p className="text-h1 font-bold tracking-tight tabular-nums">{vnd(amount)}</p>
              <p className="text-sm break-words text-ink-2">{description.trim() || "Tên khoản thu"}</p>
            </div>
          </Panel>
        </div>
      )}
    </>
  );
}
