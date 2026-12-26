import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { UserRound, Users } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Card, Choice, Empty, Facts, Pending, Problem } from "@/components/ui";
import { T } from "@/components/text";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { toNumber, vnd } from "@/lib/money";
import type { Group, GroupInvite } from "@/lib/types";

export default function JoinGroup() {
  const router = useRouter();
  const { code } = useLocalSearchParams<{ code: string }>();
  const { data: invite, error, mutate } = useBank<GroupInvite>(`/group-invites/${encodeURIComponent(code)}`);
  const { busy, error: failure, run } = useAction();
  const [place, setPlace] = useState<string | null>(null);
  if (!invite) return <Screen title="Vào nhóm"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  const free = invite.members.filter((m) => !m.usesLoc);
  return (
    <Screen title="Vào nhóm" footer={<><Problem error={failure} /><Button busy={busy} onPress={() => void run(async () => {
      const group = await bank<Group>(`/group-invites/${encodeURIComponent(code)}/members`, { method: "POST", body: { memberId: place } });
      router.replace(`/groups/${group.id}`);
      await reloadAll();
    })}>Vào nhóm</Button></>}>
      <Card><Empty Icon={Users} title={`Nhóm ${invite.name}`}>Vào nhóm để thêm khoản chi và trả nợ ngay trong Lộc.</Empty><Facts items={[["Số người", String(invite.members.length)], ["Cả nhóm chi", vnd(toNumber(invite.total))]]} /></Card>
      {!!free.length && (
        <>
          <T size="body" weight="semibold" role="heading">Bạn là ai trong nhóm?</T>
          <View role="radiogroup" aria-label="Bạn là ai trong nhóm?" style={{ gap: 12 }}>
            {free.map((m) => <Choice key={m.id} Icon={UserRound} title={m.name} checked={place === m.id} onPress={() => setPlace(m.id)} />)}
            <Choice Icon={Users} title="Tôi là người mới" checked={place === null} onPress={() => setPlace(null)} />
          </View>
        </>
      )}
    </Screen>
  );
}
