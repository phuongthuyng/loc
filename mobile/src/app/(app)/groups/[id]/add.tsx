import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { AmountField, Field } from "@/components/field";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Avatar, Card, Chips, Pending, Problem, Row } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useBank } from "@/lib/api";
import { equally, myId, nameIn, present, shortName, upperFirst } from "@/lib/groups";
import { vnd } from "@/lib/money";
import type { Group } from "@/lib/types";

const LOWEST = 1000;

export default function AddExpense() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: group, error, mutate } = useBank<Group>(`/groups/${id}`);
  if (!group) return <Screen title="Thêm khoản chi"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  return <Form group={group} />;
}

function Form({ group }: { group: Group }) {
  const router = useRouter();
  const given = useLocalSearchParams<{ title?: string; amount?: string }>();
  const send = useMoneyRequest();
  const { busy, error, run } = useAction();
  const [title, setTitle] = useState(given.title ?? "");
  const [amount, setAmount] = useState(Number(given.amount) || 0);
  const [paidBy, setPaidBy] = useState(myId(group));
  const [how, setHow] = useState<"EQUAL" | "OWN">("EQUAL");
  const [left, setLeft] = useState<string[]>([]);
  const [own, setOwn] = useState<Record<string, number>>({});
  const people = present(group);
  const among = people.map((m) => m.id).filter((id) => !left.includes(id));
  const equal = equally(amount, among);
  const typed = Object.values(own).reduce((sum, part) => sum + part, 0);
  const complete = how === "EQUAL" ? among.length > 0 : typed === amount;
  const name = (id: string) => upperFirst(shortName(nameIn(group, id)));
  const save = () => run(async () => {
    const shares = Object.entries(own).filter(([, part]) => part > 0).map(([memberId, part]) => ({ memberId, amount: part }));
    await send(`/groups/${group.id}/expenses`, { title: title.trim(), amount, paidBy, ...(how === "EQUAL" ? { among } : { shares }) });
    router.dismissTo(`/groups/${group.id}`);
  });
  return (
    <Screen title="Thêm khoản chi" footer={<><Problem error={error} /><Button busy={busy} disabled={!title.trim() || amount < LOWEST || !complete} onPress={() => void save()}>Lưu và báo cho nhóm</Button></>}>
      <Field label="Khoản chi" autoComplete="off" maxLength={100} value={title} onChangeText={setTitle} placeholder="Lẩu gà lá é" />
      <AmountField label="Số tiền" value={amount} onChange={setAmount} />
      <T weight="semibold">Người trả</T>
      <Chips options={people.map((m) => [m.id, name(m.id)] as const)} value={paidBy} onChange={setPaidBy} />
      <T weight="semibold">Cách chia</T>
      <Chips options={[["EQUAL", "Chia đều"], ["OWN", "Tự nhập"]] as const} value={how} onChange={setHow} />
      {how === "EQUAL" ? (
        <Card>
          {people.map((m) => {
            const out = left.includes(m.id);
            return <Row key={m.id} left={<Avatar name={m.name} tone={m.me ? "accent" : "brand"} />} title={name(m.id)} text={out ? "Không chia khoản này" : "Phần của 1 người"} right={vnd(equal[m.id] ?? 0)}
              onPress={() => setLeft((now) => (out ? now.filter((one) => one !== m.id) : [...now, m.id]))} />;
          })}
        </Card>
      ) : (
        <Card style={{ gap: 16 }}>
          {people.map((m) => <AmountField key={m.id} label={`Phần của ${shortName(nameIn(group, m.id))}`} value={own[m.id] ?? 0} onChange={(part) => setOwn((now) => ({ ...now, [m.id]: part }))} />)}
          {typed !== amount && <T color="negative" role="alert">{typed < amount ? `Còn thiếu ${vnd(amount - typed)}` : `Thừa ${vnd(typed - amount)}`}</T>}
        </Card>
      )}
      {how === "EQUAL" && <T size="caption" color="ink3">Bấm vào tên để bỏ người không tham gia khoản này.</T>}
    </Screen>
  );
}
