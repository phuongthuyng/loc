import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { BILL_ICONS } from "@/components/bill-icons";
import { Button, TextButton } from "@/components/button";
import { Confirm } from "@/components/confirm";
import { Bell, RefreshCw } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { Screen, useBack } from "@/components/screen";
import { SourcePicker, useBalances } from "@/components/source-picker";
import { T } from "@/components/text";
import { Card, Empty, Facts, Notice, Pending, Problem, Row, Switch, Tile } from "@/components/ui";
import { VoucherBar } from "@/components/voucher-bar";
import { VoucherList } from "@/components/voucher-list";
import { useAction } from "@/hooks/use-action";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { bank, reloadAll, useBank } from "@/lib/api";
import { date, monthName } from "@/lib/format";
import { billTitle, SOURCES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Bill, Offers, PaySource, ServicePayment, Voucher } from "@/lib/types";
import { usable, worth } from "@/lib/vouchers";

export default function BillDetails() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: bill, error, mutate } = useBank<Bill>(`/bills/${encodeURIComponent(id)}`);
  const { data: offers, error: noOffers } = useBank<Offers>("/offers");
  if (!bill || (!offers && !noOffers)) return <Screen title="Hoá đơn"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  return bill.period?.status === "DUE" ? <Due bill={bill} period={bill.period} vouchers={offers?.vouchers ?? []} /> : <Settled bill={bill} />;
}

function Due({ bill, period, vouchers }: { bill: Bill; period: NonNullable<Bill["period"]>; vouchers: Voucher[] }) {
  const router = useRouter();
  const send = useMoneyRequest();
  const balances = useBalances();
  const amount = toNumber(period.money);
  const fitting = usable(vouchers, "BILL", amount);
  const [voucher, setVoucher] = useState<Voucher | null>(fitting[0] ?? null);
  const [picked, setPicked] = useState<PaySource>();
  const [choosing, setChoosing] = useState(false);
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const pay = amount - (voucher ? worth(voucher, amount) : 0);
  const source = picked ?? (balances && balances.WALLET < pay && balances.ACCOUNT >= pay ? "ACCOUNT" : "WALLET");
  const short = !!balances && balances[source] < pay;
  if (choosing) return <VoucherList vouchers={fitting} value={voucher} onChange={setVoucher} onClose={() => setChoosing(false)} />;
  return (
    <Screen title={billTitle(bill)} footer={<><Problem error={error} /><Button disabled={!balances || short} onPress={() => { setError(null); setAsking(true); }}>{`Trả ${vnd(pay)}`}</Button></>}>
      <View style={{ alignItems: "center", gap: 4, paddingVertical: 12 }}>
        <T color="ink2">Kỳ {monthName(period.month).toLowerCase()}</T>
        <T size="amount" weight="bold" adjustsFontSizeToFit numberOfLines={1}>{vnd(amount)}</T>
        <T color="ink2">Hạn trả {date(period.dueOn)}</T>
      </View>
      <Card><Facts items={[["Nhà cung cấp", bill.providerName], ["Khách hàng", bill.customerName], ["Mã khách hàng", bill.customerCode], !!period.used && ["Lượng dùng", period.used]]} /></Card>
      {!!fitting.length && <VoucherBar action={voucher ? "Đổi" : "Chọn"} onPress={() => setChoosing(true)}>{voucher ? `${voucher.title} cho ${voucher.description.toLowerCase()}` : "Bạn có mã giảm giá"}</VoucherBar>}
      <SourcePicker value={source} onChange={setPicked} amount={pay} />
      {short && <Notice tone="warning">{`${SOURCES[source]} không đủ. Lộc không tự gộp tiền từ hai nguồn.`}</Notice>}
      <Card><Facts items={[["Cần trả", vnd(pay)]]} /></Card>
      <Settings bill={bill} />
      {asking && (
        <PinSheet text={`Trả ${vnd(pay)} từ ${SOURCES[source]}`} onClose={() => setAsking(false)} onFail={setError}
          onPin={async (pin) => {
            const payment = await send<ServicePayment>(`/bills/periods/${period.id}/payments`, { source, voucher: voucher?.code ?? null, pin });
            setAsking(false);
            router.replace(`/service-payments/${payment.id}`);
          }} />
      )}
    </Screen>
  );
}

const Settled = ({ bill }: { bill: Bill }) => (
  <Screen title={billTitle(bill)} refreshable>
    <Card><Empty Icon={BILL_ICONS[bill.category]} title={bill.period?.status === "PAYING" ? "Đang trả kỳ này" : "Kỳ này đã trả"}>{bill.period ? `Kỳ ${monthName(bill.period.month).toLowerCase()}, ${vnd(toNumber(bill.period.money))}` : "Chưa có hoá đơn mới"}</Empty></Card>
    <Card><Facts items={[["Nhà cung cấp", bill.providerName], ["Khách hàng", bill.customerName], ["Mã khách hàng", bill.customerCode]]} /></Card>
    <Settings bill={bill} />
  </Screen>
);

function Settings({ bill }: { bill: Bill }) {
  const router = useRouter();
  const back = useBack();
  const { busy, error, run } = useAction();
  const [removing, setRemoving] = useState(false);
  return (
    <>
      <Card>
        <Row left={<Tile Icon={RefreshCw} />} title="Tự trả hoá đơn này" text={bill.autopay ? `Đang bật, tối đa ${vnd(toNumber(bill.autopay.max))} mỗi kỳ` : "Đang tắt"} onPress={() => router.push(`/bills/${bill.id}/autopay`)} />
        <Row left={<Tile Icon={Bell} />} title="Nhắc trước hạn" text="Trước 3 ngày" right={
          <Switch label="Nhắc trước hạn" value={bill.reminds} disabled={busy} onChange={(reminds) => void run(async () => { await bank(`/bills/${bill.id}/reminder`, { method: "PUT", body: { reminds } }); await reloadAll(); })} />
        } />
      </Card>
      {!removing && <Problem error={error} />}
      <TextButton color="negative" onPress={() => setRemoving(true)}>Xoá hoá đơn này</TextButton>
      {removing && (
        <Confirm title={`Xoá ${billTitle(bill)}?`} action="Xoá hoá đơn" busy={busy} error={error} onClose={() => setRemoving(false)}
          onConfirm={() => run(async () => { await bank(`/bills/${bill.id}`, { method: "DELETE" }); setRemoving(false); back(); await reloadAll(); })}>
          Lộc ngừng lấy hoá đơn, ngừng nhắc và ngừng tự trả. Biên lai các kỳ đã trả vẫn còn.
        </Confirm>
      )}
    </>
  );
}
