"use client";

import { useEffect } from "react";
import { ResultHead } from "@/components/result";
import { PageTitle, stack } from "@/components/shell";
import { Button, ButtonLink, Facts, Loading, Panel, Problem } from "@/components/ui";
import { reloadAll, useBank } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { bankName, FAILURES, isOpen } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Transfer } from "@/lib/types";
import { useAccount } from "@/lib/use-statement";
import { DisputePanel } from "./dispute";

export function TransferResult({ id }: { id: string }) {
  const { data: transfer, error } = useBank<Transfer>(`/transfers/${encodeURIComponent(id)}`, {
    refreshInterval: (latest) => (latest && isOpen(latest) ? 2000 : 0),
  });
  const { data: account } = useAccount();
  const waiting = !!transfer && isOpen(transfer);
  const finished = !!transfer && !waiting;
  // The bank can answer before this page has seen the transfer waiting, but after the balance was read.
  useEffect(() => {
    if (finished) void reloadAll();
  }, [finished]);

  return (
    <>
      <PageTitle action={<ButtonLink href="/transactions" variant="outline" className="no-print">Về Giao dịch</ButtonLink>}>Chuyển tiền</PageTitle>
      <div className={`mx-auto max-w-[560px] ${stack}`}>
        <Panel>
          <Problem error={error} />
          {!transfer && !error && <Loading />}
          {transfer && (
            <>
              <Head transfer={transfer} />
              <Facts items={[
                ["Người nhận", transfer.toName],
                ["Ngân hàng", `${bankName(transfer.toBank)} · ${transfer.toAccountNo}`],
                !!transfer.note && ["Nội dung", transfer.note],
                ["Phí", "Miễn phí"],
                ["Thời gian", dateTime(transfer.createdAt)],
                ["Mã giao dịch", transfer.reference],
                !!account && ["Còn dùng được", vnd(toNumber(account.availableBalance))],
              ]} />
              <div className="no-print mt-6 grid gap-3 sm:grid-cols-2">
                {transfer.status === "FAILED"
                  ? <ButtonLink href={`/transfer?to=${transfer.id}`} variant="outline">Chuyển lại</ButtonLink>
                  : <Button variant="outline" onClick={() => window.print()}>In hoặc lưu biên lai</Button>}
                <ButtonLink href="/overview">Về tổng quan</ButtonLink>
              </div>
            </>
          )}
        </Panel>
        {transfer && ["SUCCEEDED", "UNKNOWN", "REVERSED"].includes(transfer.status) && <DisputePanel transfer={transfer} />}
      </div>
    </>
  );
}

function Head({ transfer }: { transfer: Transfer }) {
  const amount = vnd(toNumber(transfer.money));
  switch (transfer.status) {
    case "SUCCEEDED":
      return <ResultHead kind="success" title={`Đã chuyển ${amount}`}>{transfer.toName} đã nhận được tiền.</ResultHead>;
    case "FAILED":
      return <ResultHead kind="failed" title={`Chưa chuyển được ${amount}`}>{FAILURES[transfer.failureCode ?? ""] ?? "Ngân hàng nhận từ chối lệnh này."} Tiền vẫn ở trong tài khoản của bạn.</ResultHead>;
    case "REVERSED":
      return <ResultHead kind="returned" title={`Đã hoàn ${amount}`}>Lộc đã chuyển lại số tiền này vào tài khoản của bạn.</ResultHead>;
    case "UNKNOWN":
      return <ResultHead kind="unclear" title="Chưa rõ kết quả">Đừng chuyển lại. Lộc đang tự hỏi lại {bankName(transfer.toBank)}. Nếu thất bại, {amount} được trả lại đủ.</ResultHead>;
    default:
      return <ResultHead kind="waiting" title={`Đang chuyển ${amount}`}>Đang chờ {bankName(transfer.toBank)} xác nhận. Trang này tự cập nhật, bạn có thể rời đi.</ResultHead>;
  }
}
