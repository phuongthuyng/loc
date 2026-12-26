import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { Share } from "react-native";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Users } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Avatar, Badge, Card, Notice, Problem, Row } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useBank } from "@/lib/api";
import { inviteText } from "@/lib/invite";
import type { Group, Recipient } from "@/lib/types";
import { PersonForm, type Person } from "@/screens/group-people";

const SUGGESTED = 5;

const sameAs = (a: Person) => (b: Person) => (a.phone ? a.phone === b.phone : !b.phone && a.name === b.name);

export default function NewGroup() {
  const router = useRouter();
  const { title, amount } = useLocalSearchParams<{ title?: string; amount?: string }>();
  const send = useMoneyRequest();
  const { busy, error, run } = useAction();
  const { data: recipients } = useBank<Recipient[]>("/recipients");
  const [name, setName] = useState("");
  const [people, setPeople] = useState<Person[]>([]);
  const saved: Person[] = (recipients ?? []).filter((r) => r.bank === "LOC").slice(0, SUGGESTED).map((r) => ({ phone: r.accountNo, name: r.name }));
  const shown = [...saved, ...people.filter((p) => !saved.some(sameAs(p)))];
  const toggle = (person: Person) => setPeople((now) => (now.some(sameAs(person)) ? now.filter((p) => !sameAs(person)(p)) : [...now, person]));
  const create = (invite: boolean) => run(async () => {
    const group = await send<Group>("/groups", { name: name.trim(), people: people.map((p) => (p.phone ? { phone: p.phone } : { name: p.name })) });
    router.replace(amount ? { pathname: "/groups/[id]/add", params: { id: group.id, title, amount } } : `/groups/${group.id}`);
    if (invite) await Share.share({ message: inviteText(group) }).catch(() => undefined);
  });
  return (
    <Screen title="Tạo nhóm mới" footer={<><Problem error={error} /><Button busy={busy} disabled={!name.trim()} onPress={() => void create(false)}>{`Tạo nhóm ${people.length + 1} người`}</Button></>}>
      <Field label="Tên nhóm" autoComplete="off" maxLength={60} value={name} onChangeText={setName} placeholder="Đà Lạt" />
      <Card title="Thêm người" style={{ gap: 12 }}>
        {shown.map((p) => {
          const chosen = people.some(sameAs(p));
          return <Row key={p.phone ?? p.name} left={<Avatar name={p.name} tone={chosen ? "accent" : "brand"} />} title={p.name} text={p.phone ? undefined : "Chưa dùng Lộc"} right={<Badge tone={chosen ? "positive" : "neutral"}>{chosen ? "Đã chọn" : "Chọn"}</Badge>} onPress={() => toggle(p)} />;
        })}
        <PersonForm onAdd={(person) => { if (!people.some(sameAs(person))) toggle(person); }} />
      </Card>
      <Button variant="outline" disabled={busy || !name.trim()} onPress={() => void create(true)}>Mời bằng link</Button>
      <Notice Icon={Users}>Người chưa có Lộc vẫn xem được khoản chi qua link.</Notice>
    </Screen>
  );
}
