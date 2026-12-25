"use client";

import { useState } from "react";
import { columns, PageTitle, stack } from "@/components/shell";
import { PayoutForm } from "@/components/shop/payout-form";
import { ButtonLink, Dialog, Facts, linkClass, Notice, Panel } from "@/components/ui";
import { bankName } from "@/lib/labels";
import { percent } from "@/lib/money";
import { useShop } from "@/lib/use-shop";
import { Members } from "./members";

export function Settings() {
  const { shop, may } = useShop();
  const [changing, setChanging] = useState(false);
  const account = shop.payoutAccount;
  if (!may("MANAGE")) return <Notice tone="warning">Chỉ chủ shop mở được phần cài đặt.</Notice>;
  return (
    <>
      <PageTitle action={<ButtonLink href="/shop/new" variant="outline">Mở cửa hàng khác</ButtonLink>}>Cài đặt</PageTitle>
      <div className={columns}>
        <Members />
        <div className={stack}>
          <Panel title="Cửa hàng">
            <Facts items={[
              ["Tên trên trang trả tiền", shop.name],
              ["Người đại diện", shop.representative],
              ["Mã số thuế", shop.taxCode],
              shop.website ? ["Website", shop.website] : null,
              ["Phí cổng", `${percent(shop.feeRate)} mỗi giao dịch`],
            ]} />
          </Panel>
          <Panel title="Tiền về" action={<button type="button" className={linkClass} onClick={() => setChanging(true)}>Đổi tài khoản</button>}>
            <Facts items={account ? [["Ngân hàng", bankName(account.bank)], ["Số tài khoản", account.accountNo], ["Chủ tài khoản", account.name]] : [["Tài khoản", "Chưa có"]]} />
          </Panel>
        </div>
      </div>
      {changing && (
        <Dialog title="Đổi tài khoản nhận tiền" onClose={() => setChanging(false)}>
          <PayoutForm shop={shop} action="Lưu tài khoản" onSaved={() => setChanging(false)} />
        </Dialog>
      )}
    </>
  );
}
