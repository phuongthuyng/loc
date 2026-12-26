import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { Share } from "react-native";
import { Button } from "@/components/button";
import { Confirm } from "@/components/confirm";
import { Field } from "@/components/field";
import { Share2, Users, X } from "@/components/icons";
import { IconButton, Screen } from "@/components/screen";
import { Avatar, Card, Notice, Pending, Problem, Row } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { present, shortName } from "@/lib/groups";
import { inviteText } from "@/lib/invite";
import { toNumber, vnd } from "@/lib/money";
import type { Group, GroupMember } from "@/lib/types";
import { PersonForm } from "@/screens/group-people";

export default function GroupPeople() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: group, error, mutate } = useBank<Group>(`/groups/${id}`);
  const { busy, error: failure, run } = useAction();
  const [name, setName] = useState<string>();
  const [leaving, setLeaving] = useState<GroupMember>();
  if (!group) return <Screen title="Người trong nhóm"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  const newName = (name ?? group.name).trim();
  const owes = (m: GroupMember) => {
    const net = toNumber(m.net);
    return [net > 0 ? `Được nhận ${vnd(net)}` : net < 0 ? `Đang nợ ${vnd(-net)}` : "Không nợ ai", !m.usesLoc && "chưa dùng Lộc"].filter(Boolean).join(", ");
  };
  return (
    <Screen title="Người trong nhóm" refreshable footer={<Button Icon={Share2} onPress={() => void Share.share({ message: inviteText(group) }).catch(() => undefined)}>Mời bằng link</Button>}>
      <Card title="Tên nhóm" style={{ gap: 12 }}>
        <Field label="Tên nhóm" autoComplete="off" maxLength={60} value={name ?? group.name} onChangeText={setName} />
        <Problem error={!leaving && failure} />
        {!!newName && newName !== group.name && <Button variant="outline" busy={busy} onPress={() => void run(async () => { await bank(`/groups/${id}`, { method: "PUT", body: { name: newName } }); setName(undefined); await reloadAll(); })}>Đổi tên nhóm</Button>}
      </Card>
      <Card title={`${present(group).length} người`}>
        {present(group).map((m) => <Row key={m.id} left={<Avatar name={m.name} tone={m.me ? "accent" : "brand"} />} title={m.me ? "Bạn" : m.name} text={owes(m)} right={<IconButton Icon={X} label={m.me ? "Rời nhóm" : `Bỏ ${m.name}`} onPress={() => setLeaving(m)} />} />)}
      </Card>
      <Card title="Thêm người" style={{ gap: 12 }}>
        <PersonForm onAdd={async (p) => { await bank(`/groups/${id}/members`, { method: "POST", body: p.phone ? { phone: p.phone } : { name: p.name } }); await reloadAll(); }} />
      </Card>
      <Notice Icon={Users}>Người chưa có Lộc vẫn xem được khoản chi qua link. Ai có link cũng xem được, nên chỉ gửi cho người trong nhóm.</Notice>
      {leaving && (
        <Confirm title={leaving.me ? "Rời nhóm này?" : `Bỏ ${shortName(leaving.name)} khỏi nhóm?`} action={leaving.me ? "Rời nhóm" : "Bỏ khỏi nhóm"} busy={busy} error={failure} onClose={() => setLeaving(undefined)}
          onConfirm={() => void run(async () => {
            await bank(`/groups/${id}/members/${leaving.id}`, { method: "DELETE" });
            setLeaving(undefined);
            if (leaving.me) router.dismissTo("/groups");
            await reloadAll();
          })}>Các khoản chi cũ vẫn giữ tên người này.</Confirm>
      )}
    </Screen>
  );
}
