import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { AmountField } from "@/components/field";
import { PinSheet } from "@/components/pin";
import { ResultHead } from "@/components/result";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Chips, Facts, Notice, Pending, Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { date } from "@/lib/format";
import { billTitle, SOURCES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Autopay, Bill, PaySource } from "@/lib/types";

const LOWEST = 10_000;
const HIGHEST = 50_000_000;
const STEP = 100_000;

const SOURCE_OPTIONS = [["ACCOUNT", SOURCES.ACCOUNT], ["WALLET", SOURCES.WALLET]] as const;
const WHEN = [["WHEN_ISSUED", "Khi có hoá đơn"], ["BEFORE_DUE", "Trước hạn 3 ngày"]] as const;

export default function BillAutopay() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: bill, error, mutate } = useBank<Bill>(`/bills/${encodeURIComponent(id)}`);
  const [editing, setEditing] = useState(false);
  if (!bill) return <Screen title="Tự trả hoá đơn"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  return bill.autopay && !editing ? <Active bill={bill} autopay={bill.autopay} onEdit={() => setEditing(true)} /> : <Form bill={bill} onDone={() => setEditing(false)} />;
}

function Form({ bill, onDone }: { bill: Bill; onDone: () => void }) {
  const due = toNumber(bill.period?.money);
  const [source, setSource] = useState<PaySource>(bill.autopay?.source ?? "ACCOUNT");
  const [when, setWhen] = useState<Autopay["when"]>(bill.autopay?.when ?? "BEFORE_DUE");
  const [max, setMax] = useState(toNumber(bill.autopay?.max) || Math.max(5 * STEP, Math.ceil((due * 1.5) / STEP) * STEP));
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const problem = max < LOWEST ? `Ít nhất ${vnd(LOWEST)}` : max > HIGHEST && `Tối đa ${vnd(HIGHEST)}`;
  return (
    <Screen title="Tự trả hoá đơn" footer={<><Problem error={error} /><Button disabled={!!problem} onPress={() => { setError(null); setAsking(true); }}>{bill.autopay ? "Lưu thay đổi" : "Bật tự trả"}</Button></>}>
      <Card><Facts items={[["Hoá đơn", billTitle(bill)], ["Mã khách hàng", bill.customerCode], bill.period?.status === "DUE" && ["Kỳ này", vnd(due)]]} /></Card>
      <T weight="semibold" role="heading">Trả từ</T>
      <Chips options={SOURCE_OPTIONS} value={source} onChange={setSource} />
      <T weight="semibold" role="heading">Trả lúc nào</T>
      <Chips options={WHEN} value={when} onChange={setWhen} />
      <AmountField label="Không tự trả nếu quá" value={max} onChange={setMax} problem={problem} />
      <T size="caption" color="ink3">Quá mức này Lộc hỏi bạn trước</T>
      <Notice>Lộc báo trước một ngày. Không đủ tiền thì chưa trả và nhắc bạn ngay.</Notice>
      {asking && (
        <PinSheet text={`Tự trả ${billTitle(bill)}, tối đa ${vnd(max)}`} onClose={() => setAsking(false)} onFail={setError}
          onPin={async (pin) => {
            await bank(`/bills/${bill.id}/autopay`, { method: "PUT", body: { source, when, max, pin } });
            await reloadAll();
            setAsking(false);
            onDone();
          }} />
      )}
    </Screen>
  );
}

function Active({ bill, autopay, onEdit }: { bill: Bill; autopay: Autopay; onEdit: () => void }) {
  const router = useRouter();
  const { busy, error, run } = useAction();
  return (
    <Screen title="Tự trả hoá đơn" footer={
      <>
        <Problem error={error} />
        <Button onPress={() => router.dismissTo("/bills")}>Về Hoá đơn</Button>
        <Button variant="outline" disabled={busy} onPress={onEdit}>Đổi cách tự trả</Button>
        <Button variant="outline" busy={busy} onPress={() => run(async () => { await bank(`/bills/${bill.id}/autopay`, { method: "DELETE" }); await reloadAll(); })}>Tắt tự trả</Button>
      </>
    }>
      <ResultHead kind="success" title="Đã bật tự trả" />
      <Card>
        <Facts items={[
          ["Hoá đơn", billTitle(bill)], ["Lần tới", autopay.nextOn ? `${date(autopay.nextOn)}, 08:00` : "Khi có hoá đơn mới"],
          !!autopay.nextOn && !!bill.period && ["Số tiền kỳ này", vnd(toNumber(bill.period.money))], ["Tối đa mỗi kỳ", vnd(toNumber(autopay.max))], ["Trả từ", SOURCES[autopay.source]],
        ]} />
      </Card>
    </Screen>
  );
}
