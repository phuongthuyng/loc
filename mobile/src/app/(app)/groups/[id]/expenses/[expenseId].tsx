import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { Confirm } from "@/components/confirm";
import { Screen, useBack } from "@/components/screen";
import { T } from "@/components/text";
import { Avatar, Card, Facts, Pending, Row } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { nameIn, shortName, upperFirst } from "@/lib/groups";
import { toNumber, vnd } from "@/lib/money";
import type { Group } from "@/lib/types";

export default function ExpenseDetail() {
  const router = useRouter();
  const back = useBack();
  const { id, expenseId } = useLocalSearchParams<{ id: string; expenseId: string }>();
  const { data: group, error, mutate } = useBank<Group>(`/groups/${id}`);
  const { busy, error: failure, run } = useAction();
  const [removing, setRemoving] = useState(false);
  const expense = group?.expenses.find((e) => e.id === expenseId);
  if (!group || !expense) return <Screen title="Khoản chi"><Card>{group ? <T color="ink2">Khoản chi này đã được xoá.</T> : <Pending error={error} retry={() => mutate()} />}</Card></Screen>;
  const name = (member: string) => upperFirst(shortName(nameIn(group, member)));
  return (
    <Screen title={expense.title} footer={expense.mine && <Button variant="outline" onPress={() => setRemoving(true)}>Xoá khoản chi</Button>}>
      <Card><Facts items={[["Số tiền", vnd(toNumber(expense.money))], ["Người trả", name(expense.paidBy)], ["Nhóm", group.name], ["Lúc", dateTime(expense.createdAt)]]} /></Card>
      <Card title={`Chia ${expense.shares.length} người`}>
        {expense.shares.map((s) => <Row key={s.memberId} left={<Avatar name={group.members.find((m) => m.id === s.memberId)?.name ?? ""} />} title={name(s.memberId)} right={vnd(toNumber(s.money))} />)}
      </Card>
      {removing && (
        <Confirm title={`Xoá ${expense.title}?`} action="Xoá khoản chi" busy={busy} error={failure} onClose={() => setRemoving(false)} onConfirm={() => void run(async () => {
          await bank(`/groups/${id}/expenses/${expenseId}`, { method: "DELETE" });
          setRemoving(false);
          if (router.canGoBack()) back(); else router.replace(`/groups/${id}`);
          await reloadAll();
        })}>Lộc tính lại ai nợ ai. Tiền đã trả nhau vẫn giữ nguyên.</Confirm>
      )}
    </Screen>
  );
}
