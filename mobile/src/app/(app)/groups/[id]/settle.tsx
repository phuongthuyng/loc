import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { Confirm } from "@/components/confirm";
import { ResultHead } from "@/components/result";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Avatar, Badge, Card, Facts, Notice, Pending, Problem, Row, type Fact } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { isEven, mine, myId, nameIn, net as netOf, shortName, upperFirst } from "@/lib/groups";
import { toNumber, vnd } from "@/lib/money";
import type { Debt, Group } from "@/lib/types";
import { colors, radius } from "@/theme";

export default function Settle() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: group, error, mutate } = useBank<Group>(`/groups/${id}`, { refreshInterval: 5000 });
  const { busy, error: failure, run } = useAction();
  const [asked, setAsked] = useState<Debt>();
  const [closing, setClosing] = useState(false);
  if (!group) return <Screen title="Tất toán nhóm"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  if (isEven(group)) return <Even group={group} />;

  const me = myId(group);
  const net = netOf(group);
  const { owedToMe, iOwe } = mine(group);
  const done = group.payments.filter((p) => p.status === "DONE" && (!group.settledAt || p.createdAt > group.settledAt));
  const forMe = owedToMe.filter((d) => d.waitingPaymentId).length;
  const name = (member: string) => shortName(nameIn(group, member));
  const line = (from: string, to: string) => `${upperFirst(name(from))} trả ${name(to)}`;
  const change = (path: string, body?: object) => run(async () => {
    await bank(`/groups/${id}/${path}`, { method: "POST", body });
    setAsked(undefined);
    setClosing(false);
    await reloadAll();
  });
  return (
    <Screen title="Tất toán nhóm" refreshable footer={
      <>
        <Problem error={!asked && !closing && failure} />
        {!!owedToMe.length && <Button onPress={() => setClosing(true)}>{owedToMe.length === group.debts.length ? "Đã nhận đủ, tất toán nhóm" : "Đã nhận đủ phần của tôi"}</Button>}
        {iOwe.map((d) => <Button key={d.to} disabled={!!d.waitingPaymentId} onPress={() => router.push({ pathname: "/groups/[id]/pay", params: { id, to: d.to } })}>{`Trả ${name(d.to)} ${vnd(toNumber(d.money))}`}</Button>)}
      </>
    }>
      <View style={{ backgroundColor: colors.brand, borderRadius: radius.lg, padding: 20, gap: 4 }}>
        <T color="onBrandMuted">Nhóm {group.name}</T>
        <T size="h2" weight="bold" color="surface">{done.length + group.debts.length} lần chuyển là xong</T>
        <T color="surface">{[done.length && `${done.length} lần đã xong`, forMe && `${forMe} lần chờ bạn xác nhận`, !done.length && !forMe && "Lộc gộp các khoản để cả nhóm chuyển ít lần nhất"].filter(Boolean).join(", ")}</T>
      </View>
      <Card title="Ai trả ai">
        {done.map((p) => <Row key={p.id} left={<Avatar name={nameIn(group, p.from)} />} title={line(p.from, p.to)} text={p.method === "LOC" ? "Chuyển qua Lộc" : "Tiền mặt"} right={<Amount money={toNumber(p.money)} badge="Đã trả" tone="positive" />} />)}
        {group.debts.map((d) => {
          const waiting = !!d.waitingPaymentId;
          return (
            <Row key={d.from + d.to} left={<Avatar name={nameIn(group, d.from)} tone="accent" />} title={line(d.from, d.to)} text={waiting ? "Báo đã đưa tiền mặt" : undefined}
              right={<Amount money={toNumber(d.money)} badge={!waiting ? "Chưa trả" : d.to === me ? "Chờ bạn nhận" : "Chờ xác nhận"} tone={waiting ? "warning" : "neutral"} />}
              onPress={waiting && d.to === me ? () => setAsked(d) : undefined} />
          );
        })}
      </Card>
      {asked && <CashAnswer who={upperFirst(name(asked.from))} amount={vnd(toNumber(asked.money))} busy={busy} error={failure} onClose={() => setAsked(undefined)} onAnswer={(received) => void change(`cash/${asked.waitingPaymentId}/answer`, { received })} />}
      <Card><Facts items={[["Cả nhóm chi", vnd(toNumber(group.total))], ["Phần của bạn", vnd(toNumber(group.share))], ["Bạn đã trả trước", vnd(toNumber(group.paid))], [net < 0 ? "Bạn còn nợ" : "Bạn nhận lại", vnd(Math.abs(net)), net > 0 ? "positive" : undefined]]} /></Card>
      {forMe > 0 && <Notice>Bấm vào người báo đã đưa tiền mặt để xác nhận bạn đã nhận.</Notice>}
      {closing && (
        <Confirm title="Bạn đã nhận đủ?" action="Đã nhận đủ" busy={busy} error={failure} onClose={() => setClosing(false)} onConfirm={() => void change("received-all")}>
          {`Các khoản mọi người còn nợ bạn, tổng ${vnd(net)}, được xoá và báo cho từng người.`}
        </Confirm>
      )}
    </Screen>
  );
}

const Amount = ({ money, badge, tone }: { money: number; badge: string; tone: "positive" | "warning" | "neutral" }) => (
  <View style={{ alignItems: "flex-end", gap: 4 }}><T weight="semibold">{vnd(money)}</T><Badge tone={tone}>{badge}</Badge></View>
);

type AnswerProps = { who: string; amount: string; busy: boolean; error: unknown; onClose: () => void; onAnswer: (received: boolean) => void };

function CashAnswer({ who, amount, busy, error, onClose, onAnswer }: AnswerProps) {
  return (
    <Card title={`${who} đã đưa bạn ${amount}?`} style={{ gap: 12 }}>
      <Problem error={error} />
      <Button busy={busy} onPress={() => onAnswer(true)}>Đã nhận tiền mặt</Button>
      <Button variant="outline" disabled={busy} onPress={() => onAnswer(false)}>Chưa nhận được</Button>
      <Button variant="outline" disabled={busy} onPress={onClose}>Để sau</Button>
    </Card>
  );
}

function Even({ group }: { group: Group }) {
  const router = useRouter();
  const me = myId(group);
  const paid = (from: string) => group.payments.filter((p) => p.from === from && p.status === "DONE").reduce((sum, p) => sum + toNumber(p.money), 0);
  const received = group.payments.filter((p) => p.to === me && p.status === "DONE").reduce((sum, p) => sum + toNumber(p.money), 0);
  const others = group.members.filter((m) => !m.me && !m.left).map((m): Fact => [shortName(m.name), paid(m.id) ? `Đã trả ${vnd(paid(m.id))}` : "Không nợ ai"]);
  return (
    <Screen title="Tất toán nhóm" footer={<><Button onPress={() => router.dismissTo("/groups")}>Xong</Button><Button variant="outline" onPress={() => router.dismissTo(`/groups/${group.id}`)}>Xem lại các khoản chi</Button></>}>
      <ResultHead kind="success" title={`Nhóm ${group.name} đã tất toán`} amount={vnd(0)} />
      <Card><Facts items={[received > 0 && ["Bạn nhận lại", vnd(received), "positive"], paid(me) > 0 && ["Bạn đã trả", vnd(paid(me))], ...others]} /></Card>
    </Screen>
  );
}
