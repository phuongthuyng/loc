import { useIsFocused, useRouter } from "expo-router";
import { StatusBar } from "expo-status-bar";
import { useMemo, useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { ReceiptText, Search } from "@/components/icons";
import { StatementRow, TransferRow } from "@/components/rows";
import { IconButton } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Chips, Empty, Loading, Pending } from "@/components/ui";
import { useStatement, useTransfers } from "@/hooks/use-statement";
import { reloadAll } from "@/lib/api";
import { dayTitle } from "@/lib/format";
import { isOpen } from "@/lib/labels";
import { signed } from "@/lib/money";
import { byDay } from "@/lib/statement";
import { colors } from "@/theme";

const PAGE = 50;
/** The most that the backend sends at once. */
const MOST = 100;

const KINDS = [["all", "Tất cả"], ["in", "Tiền vào"], ["out", "Tiền ra"]] as const;

export default function Transactions() {
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const [kind, setKind] = useState<(typeof KINDS)[number][0]>("all");
  const [limit, setLimit] = useState(PAGE);
  const [refreshing, setRefreshing] = useState(false);
  const { data: rows, error, mutate, isLoading } = useStatement(limit);
  const { data: transfers } = useTransfers();
  const days = useMemo(() => byDay((rows ?? []).filter((row) => kind === "all" || row.amount > 0 === (kind === "in"))), [rows, kind]);
  // Not on the statement: these only hold money so far.
  const open = kind === "in" ? [] : transfers?.filter(isOpen) ?? [];
  return (
    <View style={{ flex: 1, backgroundColor: colors.page, paddingTop: insets.top + 8 }}>
      {useIsFocused() && <StatusBar style="dark" />}
      <View style={styles.head}>
        <T size="h2" weight="bold" role="heading" style={{ flex: 1 }}>Giao dịch</T>
        <IconButton Icon={Search} label="Tìm giao dịch" onPress={() => router.push("/transactions/search")} />
      </View>
      <View style={{ paddingHorizontal: 16, paddingBottom: 12 }}><Chips options={KINDS} value={kind} onChange={setKind} /></View>
      <FlatList
        data={days} keyExtractor={(day) => day.day} contentContainerStyle={{ paddingHorizontal: 16, paddingBottom: 24, gap: 12 }}
        refreshing={refreshing} onRefresh={async () => { setRefreshing(true); await reloadAll().catch(() => undefined); setRefreshing(false); }}
        onEndReached={() => { if (rows?.length === limit && limit < MOST) setLimit(MOST); }}
        ListHeaderComponent={open.length ? <Card title="Đang chờ kết quả">{open.map((t) => <TransferRow key={t.id} transfer={t} />)}</Card> : undefined}
        ListEmptyComponent={
          <Card>
            {!rows ? <Pending error={error} retry={() => mutate()} rows={6} /> : (
              <Empty Icon={ReceiptText} title={kind === "all" ? "Chưa có giao dịch" : "Không có giao dịch nào"} action={kind === "all" ? "Chuyển tiền" : undefined} onAction={() => router.push("/transfer")}>
                {kind === "all" ? "Giao dịch đầu tiên sẽ hiện ở đây." : undefined}
              </Empty>
            )}
          </Card>
        }
        ListFooterComponent={rows && isLoading ? <Loading rows={2} /> : rows && rows.length >= MOST ? <T size="caption" color="ink3" center>App hiện {MOST} giao dịch gần nhất. Xem đủ sao kê trên website.</T> : undefined}
        renderItem={({ item }) => (
          <Card title={dayTitle(item.day)} action={<T color="ink2">{signed(item.total)}</T>}>
            {item.rows.map((line) => <StatementRow key={line.id} line={line} />)}
          </Card>
        )}
      />
    </View>
  );
}

const styles = StyleSheet.create({ head: { flexDirection: "row", alignItems: "center", paddingLeft: 24, paddingRight: 16, paddingBottom: 8 } });
