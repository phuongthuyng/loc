"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { ResultHead } from "@/components/result";
import { PageTitle } from "@/components/shell";
import { TimeLeft } from "@/components/time-left";
import { Button, ButtonLink, Facts, Loading, Notice, Panel, Problem, useAction } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import { bankName } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { WebOrder } from "@/lib/types";

/** Waits here until the customer has decided on the phone. */
export function Approval({ id }: { id: string }) {
  const router = useRouter();
  const { data: order, error, mutate } = useBank<WebOrder>(`/web-orders/${encodeURIComponent(id)}`, {
    refreshInterval: (latest) => (latest?.status === "WAITING" ? 2000 : 0),
  });
  const { busy, error: failure, run } = useAction();
  const transferId = order?.transferId;
  useEffect(() => {
    if (!transferId) return;
    void reloadAll();
    router.replace(`/transfer/${transferId}`);
  }, [transferId, router]);

  const again = () => run(async () => {
    const { toBank, toAccountNo, toName, money, note } = order!;
    const next = await bank<WebOrder>("/web-orders/transfers", { method: "POST", body: { toBank, toAccountNo, toName, amount: toNumber(money), note } });
    router.replace(`/transfer/approve/${next.id}`);
  });
  const waiting = order?.status === "WAITING" || order?.status === "APPROVED";
  return (
    <>
      <PageTitle>Chuyển tiền</PageTitle>
      <Panel className="mx-auto max-w-[560px]">
        <Problem error={error} />
        {!order && !error && <Loading />}
        {order && (
          <>
            {waiting
              ? <><ResultHead kind="phone" title="Mở điện thoại để duyệt">App Lộc đang hỏi mã PIN. Kiểm tra tên và số tiền trên điện thoại trước khi duyệt.</ResultHead><p className="mb-2 text-center"><TimeLeft until={order.expiresAt} /></p></>
              : <ResultHead kind="waiting" title={order.status === "CANCELLED" ? "Lệnh đã huỷ" : "Lệnh chưa được duyệt"}>{order.status === "CANCELLED" ? "Tiền chưa bị trừ." : "Đã quá 5 phút hoặc bạn bấm từ chối trên điện thoại. Tiền chưa bị trừ."}</ResultHead>}
            <Facts items={[
              ["Người nhận", order.toName], ["Ngân hàng", `${bankName(order.toBank ?? "")} · ${order.toAccountNo}`],
              ["Số tiền", vnd(toNumber(order.money))], !!order.note && ["Nội dung", order.note], ["Phí", "Miễn phí"],
            ]} />
            <div className="mt-5 grid gap-3">
              <Problem error={failure} />
              {waiting ? (
                <>
                  <p role="status" className="text-center text-sm font-semibold text-brand">Đang chờ bạn duyệt</p>
                  <Button variant="outline" busy={busy} onClick={() => run(async () => { await mutate(await bank<WebOrder>(`/web-orders/${id}`, { method: "DELETE" }), { revalidate: false }); })}>Huỷ lệnh</Button>
                </>
              ) : (
                <>
                  {order.status !== "CANCELLED" && <Notice tone="warning">Nếu bạn không lập lệnh này, hãy đăng xuất web và đổi mã PIN ngay.</Notice>}
                  <div className="grid gap-3 sm:grid-cols-2"><ButtonLink variant="outline" href="/security">Kiểm tra bảo mật</ButtonLink><Button busy={busy} onClick={again}>Gửi lại để duyệt</Button></div>
                </>
              )}
            </div>
          </>
        )}
      </Panel>
    </>
  );
}
