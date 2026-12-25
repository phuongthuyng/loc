"use client";

import { ArrowLeftRight, Code, House, LayoutGrid, Link2, ReceiptText, Settings2 } from "lucide-react";
import { useState, type ReactNode } from "react";
import { Frame, type NavPage } from "@/components/shell";
import { Loading, Notice, Problem, Select } from "@/components/ui";
import { useBank } from "@/lib/api";
import { may, type Permission } from "@/lib/orders";
import type { Shop } from "@/lib/types";
import { rememberedShop, rememberShop, ShopContext } from "@/lib/use-shop";
import { Application } from "./application";

const PAGES: [NavPage, Permission?][] = [
  [["/shop", "Tổng quan", LayoutGrid]],
  [["/shop/orders", "Giao dịch", ReceiptText]],
  [["/shop/payouts", "Tiền về", ArrowLeftRight], "VIEW_SETTLEMENTS"],
  [["/shop/links", "Link thanh toán", Link2]],
  [["/shop/developers", "Tích hợp API", Code], "MANAGE"],
  [["/shop/settings", "Cài đặt", Settings2], "MANAGE"],
];

const isOpen = (shop: Shop) => shop.status === "ACTIVE" || shop.status === "SUSPENDED";

/** Shows the pages of one shop, or its application for as long as it is not approved. */
export function Portal({ children }: { children: ReactNode }) {
  const [chosen, setChosen] = useState(rememberedShop);
  const { data: shops, error } = useBank<Shop[]>("/merchants", {
    refreshInterval: (latest) => (latest?.some((shop) => shop.status === "PENDING_REVIEW") ? 10_000 : 0),
  });
  if (!shops) return <main className="mx-auto max-w-xl px-5 py-16">{error ? <Problem error={error} /> : <Loading />}</main>;

  const shop = shops.find(({ id }) => id === chosen) ?? shops.find(isOpen) ?? shops[0];
  const choose = (id: string) => {
    rememberShop(id);
    setChosen(id);
  };
  const chooser = shop && shops.length > 1 && (
    <Select label="Cửa hàng" value={shop.id} onChange={choose} options={shops.map(({ id, name }) => [id, name])} />
  );
  if (!shop || !isOpen(shop)) return <Application key={shop?.id} shop={shop} chooser={chooser} onCreated={choose} />;

  return (
    <ShopContext value={shop}>
      <Frame
        home="/shop" tag="Chủ shop" other={["/overview", "Tài khoản cá nhân", House]} top={chooser && <div className="mb-4">{chooser}</div>}
        pages={PAGES.filter(([, permission]) => !permission || may(shop.role, permission)).map(([page]) => page)}
      >
        {shop.status === "SUSPENDED" && (
          <div className="mb-6"><Notice tone="warning">Cửa hàng đang bị tạm khoá nên khách chưa trả tiền được{shop.reviewNote && `: ${shop.reviewNote}`}.</Notice></div>
        )}
        {/* Forms of one shop must not keep what was typed for another. */}
        <div key={shop.id}>{children}</div>
      </Frame>
    </ShopContext>
  );
}
