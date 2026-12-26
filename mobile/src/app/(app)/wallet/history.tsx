import { useState } from "react";
import { TextButton } from "@/components/button";
import { Wallet } from "@/components/icons";
import { StatementRow } from "@/components/rows";
import { Screen } from "@/components/screen";
import { Card, Empty, Pending } from "@/components/ui";
import { useStatement } from "@/hooks/use-statement";
import { dayTitle } from "@/lib/format";
import { byDay } from "@/lib/statement";

const PAGE = 30;
const MOST = 100;

export default function WalletHistory() {
  const [limit, setLimit] = useState(PAGE);
  const { data: rows, error, mutate } = useStatement(limit, "wallet");
  return (
    <Screen title="Giao dịch ví" refreshable>
      {!rows ? <Card><Pending error={error} retry={() => mutate()} rows={6} /></Card> : !rows.length ? <Card><Empty Icon={Wallet} title="Chưa có giao dịch" /></Card>
        : byDay(rows).map(({ day, rows: lines }) => <Card key={day} title={dayTitle(day)}>{lines.map((line) => <StatementRow key={line.id} line={line} />)}</Card>)}
      {rows?.length === limit && limit < MOST && <TextButton onPress={() => setLimit(Math.min(limit + PAGE, MOST))}>Xem thêm</TextButton>}
    </Screen>
  );
}
