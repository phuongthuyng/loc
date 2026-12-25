import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { AmountDisplay, AmountPad } from "@/components/amount-entry";
import { Button, TextButton } from "@/components/button";
import { Confirm } from "@/components/confirm";
import { Sprout } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Empty, Facts, Pending, Problem, Progress, Row } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useAccount } from "@/hooks/use-statement";
import { bank, reloadAll, useBank } from "@/lib/api";
import { date, shortTime } from "@/lib/format";
import { signed, toNumber, vnd } from "@/lib/money";
import type { Jar, JarMove } from "@/lib/types";

const MOVES: Record<JarMove["kind"], string> = { DEPOSIT: "Bỏ vào", MONTHLY: "Tự bỏ vào", ROUND_UP: "Gom tiền lẻ", WITHDRAWAL: "Rút về tài khoản" };

export default function JarDetails() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data, error, mutate } = useBank<Jar[]>("/jars");
  const { data: moves } = useBank<JarMove[]>(`/jars/${encodeURIComponent(id)}/moves?limit=20`);
  const [moving, setMoving] = useState<"deposits" | "withdrawals" | null>(null);
  const [closing, setClosing] = useState(false);
  const close = useAction();
  const jar = data?.find((j) => j.id === id);
  if (!jar) return <Screen title="Hũ Lộc"><Card>{data ? <Empty Icon={Sprout} title="Không tìm thấy hũ này" /> : <Pending error={error} retry={() => mutate()} />}</Card></Screen>;
  if (moving) return <Move jar={jar} kind={moving} onDone={() => setMoving(null)} />;
  const balance = toNumber(jar.balance);
  return (
    <Screen title={jar.name} refreshable footer={jar.status === "OPEN" && (
      <View style={{ flexDirection: "row", gap: 12 }}>
        <Button grow variant="outline" disabled={!balance} onPress={() => setMoving("withdrawals")}>Rút ra</Button>
        <Button grow onPress={() => setMoving("deposits")}>Bỏ thêm</Button>
      </View>
    )}>
      <Card style={{ gap: 8 }}>
        <T color="ink2">Đang có</T>
        <T size="h1" weight="bold" aria-label="Tiền trong hũ">{vnd(balance)}</T>
        <Progress percent={jar.percent} label={jar.name} />
        <T size="caption" color="ink3">{jar.percent}% của {vnd(toNumber(jar.target))}</T>
      </Card>
      <Card>
        <Facts items={[
          !!jar.targetDate && ["Muốn có trước", date(jar.targetDate)], !!jar.monthlyAmount && ["Mỗi tháng", `${vnd(toNumber(jar.monthlyAmount))}, ngày ${jar.monthlyDay}`],
          !!jar.nextDepositOn && ["Lần tới", date(jar.nextDepositOn)], !!jar.fullOn && ["Dự kiến đủ", date(jar.fullOn)], ["Gom tiền lẻ", jar.roundUp ? "Đang bật" : "Đang tắt"],
        ]} />
      </Card>
      {!!moves?.length && (
        <Card title="Gần đây">
          {moves.map((m) => <Row key={m.id} title={MOVES[m.kind]} text={shortTime(m.createdAt)} right={<T weight="semibold" color={m.kind === "WITHDRAWAL" ? "ink" : "positive"}>{signed(m.kind === "WITHDRAWAL" ? -toNumber(m.money) : toNumber(m.money))}</T>} />)}
        </Card>
      )}
      {jar.status === "OPEN" && <TextButton color="negative" onPress={() => setClosing(true)}>Đóng hũ</TextButton>}
      {closing && (
        <Confirm title="Đóng hũ này?" action="Đóng hũ" busy={close.busy} error={close.error} onClose={() => setClosing(false)} onConfirm={() => close.run(async () => {
          await bank(`/jars/${jar.id}`, { method: "DELETE" });
          setClosing(false);
          await reloadAll();
          router.dismissTo("/jars");
        })}>{balance ? `${vnd(balance)} trong hũ về lại tài khoản Lộc.` : "Hũ đang trống."}</Confirm>
      )}
    </Screen>
  );
}

function Move({ jar, kind, onDone }: { jar: Jar; kind: "deposits" | "withdrawals"; onDone: () => void }) {
  const send = useMoneyRequest();
  const { data: account } = useAccount();
  const { busy, error, run } = useAction();
  const [amount, setAmount] = useState(0);
  const adding = kind === "deposits";
  const most = toNumber(adding ? account?.availableBalance : jar.balance);
  const over = amount > most;
  return (
    <Screen tone="surface" title={adding ? `Bỏ thêm vào ${jar.name}` : `Rút từ ${jar.name}`} onBack={onDone} footer={
      <>
        <Problem error={error} />
        <Button busy={busy} disabled={!amount || over} onPress={() => run(async () => { await send(`/jars/${jar.id}/${kind}`, { amount }); onDone(); })}>{adding ? "Bỏ vào hũ" : "Rút về tài khoản"}</Button>
        <AmountPad amount={amount} onChange={setAmount} />
      </>
    }>
      <AmountDisplay amount={amount} onChange={setAmount} problem={over && (adding ? "Số dư không đủ." : "Trong hũ không có đủ.")} />
      <T color="ink2" center>{adding ? "Tài khoản dùng được" : "Trong hũ có"} {vnd(most)}</T>
    </Screen>
  );
}
