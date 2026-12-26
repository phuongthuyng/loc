import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { Button, TextButton } from "@/components/button";
import { Check, Plus, ReceiptText, SlidersHorizontal } from "@/components/icons";
import { IconButton, Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Avatar, Card, Empty, Notice, Pending, Problem, Row, Tile } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { shortTime } from "@/lib/format";
import { iconFor } from "@/components/expense-icons";
import { listNames, mine, myId, nameIn, net as netOf, shortName, upperFirst } from "@/lib/groups";
import { short, toNumber, vnd } from "@/lib/money";
import type { Debt, Group } from "@/lib/types";
import { colors, radius } from "@/theme";

export default function GroupHome() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: group, error, mutate } = useBank<Group>(`/groups/${id}`);
  const { busy, error: failure, run } = useAction();
  const [reminded, setReminded] = useState<string[]>();
  if (!group) return <Screen title="Chia tiền nhóm"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  const net = netOf(group);
  const me = myId(group);
  const { owedToMe } = mine(group);
  const canRemind = owedToMe.some((d) => group.members.find((m) => m.id === d.from)?.usesLoc);
  const others = group.debts.filter((d) => d.from !== me && d.to !== me);
  const remind = () => run(async () => {
    setReminded((await bank<{ names: string[] }>(`/groups/${id}/reminders`, { method: "POST" })).names);
    await reloadAll();
  });
  return (
    <Screen title={`Nhóm ${group.name}`} refreshable right={<IconButton Icon={SlidersHorizontal} label="Người trong nhóm" onPress={() => router.push(`/groups/${id}/people`)} />}
      footer={<Button Icon={Plus} onPress={() => router.push(`/groups/${id}/add`)}>Thêm khoản chi</Button>}>
      <View style={styles.head}>
        <T color="onBrandMuted">{net > 0 ? "Bạn được nhận lại" : net < 0 ? "Bạn đang nợ" : "Không ai nợ ai"}</T>
        <T size="amount" weight="bold" color="surface" aria-label="Phần của bạn" adjustsFontSizeToFit numberOfLines={1}>{vnd(Math.abs(net))}</T>
        <View style={styles.line}>
          <T color="surface" style={{ flex: 1 }}>Cả nhóm chi {short(toNumber(group.total))}</T>
          {canRemind && <Button small variant="accent" busy={busy} onPress={() => void remind()}>Nhắc cả nhóm</Button>}
        </View>
      </View>
      <Problem error={failure} />
      {reminded && <View role="status"><Notice Icon={Check}>{reminded.length ? `Đã nhắc ${listNames(reminded)}` : "Hôm nay bạn đã nhắc rồi. Mai nhắc tiếp nhé."}</Notice></View>}
      {!!group.debts.length && (
        <Card title="Ai nợ ai" action={<TextButton onPress={() => router.push(`/groups/${id}/settle`)}>Tất toán</TextButton>}>
          {[...group.debts.filter((d) => !others.includes(d)), ...others].map((d) => <DebtRow key={d.from + d.to} group={group} debt={d} />)}
        </Card>
      )}
      <Card title="Khoản chi">
        {group.expenses.length ? group.expenses.map((e) => (
          <Row key={e.id} left={<Tile Icon={iconFor(e.title)} />} title={e.title} text={`${upperFirst(shortName(nameIn(group, e.paidBy)))} trả, chia ${e.shares.length} người`}
            right={vnd(toNumber(e.money))} onPress={() => router.push(`/groups/${id}/expenses/${e.id}`)} />
        )) : <Empty Icon={ReceiptText} title="Chưa có khoản chi">Ai trả trước thì thêm vào đây, Lộc tự chia và tính ai nợ ai.</Empty>}
      </Card>
    </Screen>
  );
}

function DebtRow({ group, debt }: { group: Group; debt: Debt }) {
  const router = useRouter();
  const me = myId(group);
  const name = nameIn(group, debt.from === me ? debt.to : debt.from);
  const status = debt.waitingPaymentId ? "Báo đã đưa tiền mặt" : debt.to !== me ? undefined : debt.remindedAt ? `Nhắc lần cuối ${shortTime(debt.remindedAt).toLowerCase()}` : "Chưa nhắc";
  return (
    <Row left={<Avatar name={name} />} title={`${upperFirst(shortName(nameIn(group, debt.from)))} nợ ${shortName(nameIn(group, debt.to))}`} text={status} right={vnd(toNumber(debt.money))}
      onPress={debt.from === me && !debt.waitingPaymentId ? () => router.push({ pathname: "/groups/[id]/pay", params: { id: group.id, to: debt.to } }) : undefined} />
  );
}

const styles = StyleSheet.create({
  head: { backgroundColor: colors.brand, borderRadius: radius.lg, padding: 20, gap: 4 },
  line: { flexDirection: "row", alignItems: "center", gap: 12, marginTop: 8 },
});
