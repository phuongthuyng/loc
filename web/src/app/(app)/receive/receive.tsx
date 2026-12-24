"use client";

import { useState } from "react";
import { downloadQr, Qr } from "@/components/qr";
import { columns, PageTitle } from "@/components/shell";
import { Button, ButtonLink, Facts, Loading, Notice, Panel, Problem } from "@/components/ui";
import { phone } from "@/lib/format";
import { useAccount } from "@/lib/use-statement";
import { accountQr } from "@/lib/vietqr";

export function Receive() {
  const { data: account, error } = useAccount();
  const [copied, setCopied] = useState(false);
  if (!account) return <><PageTitle>Nhận tiền</PageTitle>{error ? <Problem error={error} /> : <Loading />}</>;
  const qr = accountQr(account.accountNo);
  return (
    <>
      <PageTitle action={<ButtonLink href="/overview" variant="outline">Về tổng quan</ButtonLink>}>Nhận tiền</PageTitle>
      <div className={columns}>
        <Panel className="text-center">
          <h2 className="mb-4 font-semibold">Mã VietQR của bạn</h2>
          <Qr content={qr} className="mx-auto w-full max-w-[280px] rounded-xl border border-line p-6" />
          <p className="mt-4 font-semibold">{account.ownerName}</p>
          <p className="mx-auto mt-2 max-w-md text-sm text-ink-2">
            Mã theo chuẩn VietQR nhưng mang số ngân hàng giả lập, nên app ngân hàng thật không chuyển tiền vào được.
          </p>
        </Panel>
        <Panel title="Thông tin tài khoản">
          <Facts items={[["Ngân hàng", "Lộc"], ["Số tài khoản", phone(account.accountNo)], ["Chủ tài khoản", account.ownerName]]} />
          <div className="mt-4 grid gap-3">
            <Button onClick={() => navigator.clipboard.writeText(account.accountNo).then(() => setCopied(true))}>
              {copied ? "Đã sao chép" : "Sao chép số tài khoản"}
            </Button>
            <Button variant="outline" onClick={() => downloadQr(qr, `loc-${account.accountNo}.png`)}>Tải ảnh mã QR</Button>
            <Notice>Người dùng Lộc khác chuyển tới số này thì tiền vào ngay.</Notice>
          </div>
        </Panel>
      </div>
    </>
  );
}
