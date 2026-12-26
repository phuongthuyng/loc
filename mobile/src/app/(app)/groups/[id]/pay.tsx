import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { DemoDeposit } from "@/components/demo-deposit";
import { Users } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { Screen } from "@/components/screen";
import { SourcePicker, useBalances } from "@/components/source-picker";
import { T } from "@/components/text";
import { Card, Empty, Notice, Pending, Problem, Row, Tile } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { bank, reloadAll, useBank } from "@/lib/api";
import { dayOf, shortDate } from "@/lib/format";
import { iconFor } from "@/components/expense-icons";
import { myId, shortName } from "@/lib/groups";
import { SOURCES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Group, GroupReceipt, PaySource } from "@/lib/types";

export default function PayDebt() {
  const router = useRouter();
  const { id, to } = useLocalSearchParams<{ id: string; to: string }>();
  const { data: group, error, mutate } = useBank<Group>(`/groups/${id}`);
  const balances = useBalances();
  const send = useMoneyRequest();
  const { busy, error: failure, run } = useAction();
  const [picked, setPicked] = useState<PaySource>();
  const [asking, setAsking] = useState(false);
  const [refused, setRefused] = useState<unknown>(null);
  if (!group || !balances) return <Screen title="Trả nợ nhóm"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  const me = myId(group);
  const debt = group.debts.find((d) => d.from === me && d.to === to);
  const receiver = group.members.find((m) => m.id === to);
  if (!debt || !receiver) return <Screen title={`Nhóm ${group.name}`}><Card><Empty Icon={Users} title="Bạn không còn nợ khoản này" action="Về nhóm" onAction={() => router.dismissTo(`/groups/${id}`)} /></Card></Screen>;
  const amount = toNumber(debt.money);
  const source = picked ?? (balances.WALLET >= amount ? "WALLET" : "ACCOUNT");
  const enough = balances[source] >= amount;
  // Debts are netted over the whole group, so the expenses only explain the amount and need not add up to it.
  const reasons = group.expenses.filter((e) => e.paidBy === to).flatMap((e) => {
    const share = e.shares.find((s) => s.memberId === me);
    return share ? [{ ...e, share }] : [];
  });
  const inCash = () => run(async () => {
    await bank(`/groups/${id}/cash`, { method: "POST", body: { to, amount } });
    router.dismissTo(`/groups/${id}`);
    await reloadAll();
  });
  return (
    <Screen title={`Nhóm ${group.name}`} footer={
      <>
        <Problem error={refused ?? failure} />
        {receiver.usesLoc && <Button disabled={!enough || !!debt.waitingPaymentId} onPress={() => { setRefused(null); setAsking(true); }}>{`Trả ${shortName(receiver.name)} ${vnd(amount)}`}</Button>}
        <Button variant="outline" busy={busy} disabled={!!debt.waitingPaymentId} onPress={() => void inCash()}>Tôi đã đưa tiền mặt</Button>
      </>
    }>
      <View style={{ alignItems: "center", gap: 4, paddingVertical: 8 }}>
        <T color="ink2">Bạn đang nợ</T>
        <T size="amount" weight="bold" adjustsFontSizeToFit numberOfLines={1}>{vnd(amount)}</T>
        <T color="ink2">{receiver.name}</T>
      </View>
      {!!reasons.length && (
        <Card title="Từ các khoản">
          {reasons.map((e) => <Row key={e.id} left={<Tile Icon={iconFor(e.title)} />} title={e.title} text={`${shortDate(dayOf(e.createdAt))}, chia ${e.shares.length} người`} right={vnd(toNumber(e.share.money))} />)}
        </Card>
      )}
      {debt.waitingPaymentId ? <Notice tone="warning">{`Bạn đã báo đưa tiền mặt. Chờ ${shortName(receiver.name)} xác nhận.`}</Notice> : receiver.usesLoc ? (
        <>
          <T size="body" weight="semibold" role="heading">Trả từ</T>
          <SourcePicker value={source} onChange={setPicked} amount={amount} />
          {balances.WALLET < amount && balances.ACCOUNT < amount && <DemoDeposit />}
          <Notice Icon={Users}>Trả qua Lộc thì khoản nợ tự xoá, không cần báo lại cho nhóm.</Notice>
        </>
      ) : <Notice Icon={Users}>{`${shortName(receiver.name)} chưa dùng Lộc. Trả bằng cách khác rồi bấm báo đã đưa.`}</Notice>}
      {asking && (
        <PinSheet text={`Trả ${vnd(amount)} từ ${SOURCES[source]}`} onClose={() => setAsking(false)} onFail={setRefused} onPin={async (pin) => {
          const paid = await send<GroupReceipt>(`/groups/${id}/payments`, { to, amount, source, pin });
          setAsking(false);
          router.replace(`/group-payments/${paid.id}`);
        }} />
      )}
    </Screen>
  );
}
