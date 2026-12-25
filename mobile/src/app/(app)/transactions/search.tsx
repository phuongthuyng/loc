import { useState } from "react";
import { View } from "react-native";
import { Field } from "@/components/field";
import { Search as SearchIcon } from "@/components/icons";
import { StatementRow } from "@/components/rows";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Chips, Empty, Pending } from "@/components/ui";
import { useStatement } from "@/hooks/use-statement";
import { dayOf, monthOf } from "@/lib/format";
import { signed } from "@/lib/money";
import { plain } from "@/lib/statement";

const PERIODS = [["all", "Mọi lúc"], ["week", "7 ngày"], ["month", "Tháng này"]] as const;

export default function Search() {
  const [text, setText] = useState("");
  const [period, setPeriod] = useState<(typeof PERIODS)[number][0]>("all");
  const { data: rows, error, mutate } = useStatement(100);
  const wanted = plain(text.trim());
  const now = new Date();
  const weekAgo = dayOf(new Date(now.getTime() - 6 * 86_400_000));
  const found = rows?.filter((row) => plain(`${row.title} ${row.category} ${Math.abs(row.amount)}`).includes(wanted)
    && (period === "all" || (period === "week" ? dayOf(row.at) >= weekAgo : monthOf(row.at) === monthOf(now))));
  return (
    <Screen title="Tìm giao dịch">
      <Field label="Tên, danh mục hoặc số tiền" value={text} onChangeText={setText} autoFocus autoCorrect={false} returnKeyType="search" />
      <Chips options={PERIODS} value={period} onChange={setPeriod} />
      {!found ? <Card><Pending error={error} retry={() => mutate()} /></Card> : !found.length ? (
        <Card><Empty Icon={SearchIcon} title="Không tìm thấy giao dịch">Thử từ khác hoặc khoảng thời gian dài hơn.</Empty></Card>
      ) : (
        <>
          <View style={{ flexDirection: "row", justifyContent: "space-between", paddingHorizontal: 8 }}>
            <T weight="semibold">{found.length} giao dịch</T><T weight="semibold">{signed(found.reduce((sum, row) => sum + row.amount, 0))}</T>
          </View>
          <Card>{found.map((line) => <StatementRow key={line.id} line={line} withDay />)}</Card>
        </>
      )}
    </Screen>
  );
}
