import * as Clipboard from "expo-clipboard";
import { useIsFocused, useRouter } from "expo-router";
import { StatusBar } from "expo-status-bar";
import { useState } from "react";
import { Pressable, RefreshControl, ScrollView, StyleSheet, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Leaves } from "@/components/brand";
import { TextButton } from "@/components/button";
import { DemoDeposit } from "@/components/demo-deposit";
import { ArrowDownLeft, ArrowUpRight, Bell, Check, Copy, CreditCard, Eye, EyeOff, Landmark, LayoutGrid, ReceiptText, Smartphone, Users, Wallet, type LucideIcon } from "@/components/icons";
import { StatementRow } from "@/components/rows";
import { IconButton } from "@/components/screen";
import { T } from "@/components/text";
import { Avatar, Card, Empty, Pending, Problem, Progress, Row, Tile } from "@/components/ui";
import { useAccount, useStatement, useWallet } from "@/hooks/use-statement";
import { reloadAll, useBank } from "@/lib/api";
import { givenName, monthOf, phone } from "@/lib/format";
import { shortName, signed } from "@/lib/groups";
import { short, toNumber, vnd } from "@/lib/money";
import { useSession } from "@/lib/session";
import type { Groups, Jar, Report } from "@/lib/types";
import { colors, radius } from "@/theme";

export default function Home() {
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { state } = useSession();
  const [refreshing, setRefreshing] = useState(false);
  const { data: rows, error, mutate } = useStatement(5);
  const name = state.status === "in" ? state.customer.name : "";
  const refresh = async () => {
    setRefreshing(true);
    await reloadAll().catch(() => undefined);
    setRefreshing(false);
  };
  return (
    <View style={{ flex: 1, backgroundColor: colors.page }}>
      {useIsFocused() && <StatusBar style="light" />}
      <ScrollView refreshControl={<RefreshControl refreshing={refreshing} onRefresh={refresh} tintColor={colors.surface} />} contentContainerStyle={{ paddingBottom: 24 }}>
        <View style={[styles.hero, { paddingTop: insets.top + 12 }]}>
          <Leaves height={330} style={{ top: insets.top - 4, right: -48 }} />
          <View style={{ flexDirection: "row", alignItems: "center", gap: 12, marginBottom: 16 }}>
            <Avatar name={name} tone="accent" />
            <T size="body" weight="semibold" color="surface" role="heading" style={{ flex: 1 }}>Chào {givenName(name)}</T>
            <NewsButton />
          </View>
          <Balance />
          <View style={{ flexDirection: "row", marginTop: 20 }}>
            <Quick Icon={ArrowUpRight} label="Chuyển tiền" onPress={() => router.push("/transfer")} />
            <Quick Icon={ArrowDownLeft} label="Nhận tiền" onPress={() => router.push("/receive")} />
            <Quick Icon={Smartphone} label="Nạp ĐT" onPress={() => router.push("/phone-top-up")} />
            <Quick Icon={Users} label="Chia tiền" onPress={() => router.push("/groups")} />
          </View>
        </View>
        <View style={{ padding: 16, gap: 12 }}>
          <Card style={{ flexDirection: "row" }}>
            <Quick plain Icon={CreditCard} label="Thẻ" onPress={() => router.push("/cards")} />
            <Quick plain Icon={Landmark} label="Tiết kiệm" onPress={() => router.push("/savings")} />
            <Quick plain Icon={ReceiptText} label="Hoá đơn" onPress={() => router.push("/bills")} />
            <Quick plain Icon={LayoutGrid} label="Tất cả" onPress={() => router.push("/services")} />
          </Card>
          <View style={{ flexDirection: "row", gap: 12 }}><JarTile /><SecondTile /></View>
          <WalletRow />
          <Card title="Giao dịch gần đây" action={!!rows?.length && <TextButton onPress={() => router.navigate("/transactions")}>Xem tất cả</TextButton>}>
            {!rows ? <Pending error={error} retry={() => mutate()} /> : rows.length ? rows.map((line) => <StatementRow key={line.id} line={line} withDay />) : (
              <>
                <Empty Icon={ReceiptText} title="Chưa có giao dịch">Lộc không dùng tiền thật. Nạp tiền thử để chuyển khoản, mở thẻ và gửi tiết kiệm.</Empty>
                <DemoDeposit />
              </>
            )}
          </Card>
        </View>
      </ScrollView>
    </View>
  );
}

function Balance() {
  const { data: account, error } = useAccount();
  const [hidden, setHidden] = useState(false);
  const [copied, setCopied] = useState(false);
  const reserved = toNumber(account?.reservedBalance);
  const Shown = hidden ? EyeOff : Eye;
  const Copying = copied ? Check : Copy;
  return (
    <View>
      <Pressable role="button" aria-label={hidden ? "Hiện số dư" : "Ẩn số dư"} hitSlop={8} onPress={() => setHidden(!hidden)} style={styles.line}>
        <T color="onBrandMuted">Tài khoản Lộc</T><Shown size={18} color={colors.onBrandMuted} />
      </Pressable>
      <T size="amount" weight="bold" color="surface" aria-label="Số dư khả dụng" adjustsFontSizeToFit numberOfLines={1}>{hidden ? "••••••" : account ? vnd(toNumber(account.availableBalance)) : "…"}</T>
      {account && (
        <Pressable role="button" aria-label="Sao chép số tài khoản" hitSlop={8} style={styles.line} onPress={async () => {
          await Clipboard.setStringAsync(account.accountNo);
          setCopied(true);
          setTimeout(() => setCopied(false), 2000);
        }}>
          <T weight="medium" color="onBrandMuted">{phone(account.accountNo)}</T><Copying size={18} color={colors.onBrandMuted} />
        </Pressable>
      )}
      {reserved > 0 && !hidden && <T size="caption" color="onBrandMuted">Đang giữ {vnd(reserved)} cho lệnh chưa xong</T>}
      <Problem error={!account && error} />
    </View>
  );
}

function NewsButton() {
  const router = useRouter();
  const { data } = useBank<{ count: number }>("/notifications/unread", { refreshInterval: 30_000 });
  const count = data?.count ?? 0;
  return (
    <View>
      <IconButton Icon={Bell} label={count ? `Thông báo, ${count} tin mới` : "Thông báo"} onBrand onPress={() => router.push("/notifications")} />
      {count > 0 && <View pointerEvents="none" style={styles.unread} />}
    </View>
  );
}

function WalletRow() {
  const router = useRouter();
  const { data: wallet } = useWallet();
  return (
    <Card>
      <Row left={<Tile Icon={Wallet} />} title="Ví Lộc" text="Nạp, rút, trả hoá đơn" right={wallet ? vnd(toNumber(wallet.balance)) : "…"} onPress={() => router.push("/wallet")} />
    </Card>
  );
}

/** On the blue head by default, on a white card when plain. */
const Quick = ({ Icon, label, onPress, plain }: { Icon: LucideIcon; label: string; onPress: () => void; plain?: boolean }) => (
  <Pressable role="button" aria-label={label} onPress={onPress} style={({ pressed }) => [{ flex: 1, alignItems: "center", gap: 6 }, pressed && { opacity: 0.6 }]}>
    {plain ? <Tile Icon={Icon} tone="brand" /> : <View style={styles.quick}><Icon size={22} color={colors.onAccent} strokeWidth={1.8} /></View>}
    <T size="caption" weight="medium" color={plain ? "ink" : "surface"} center maxFontSizeMultiplier={1.15}>{label}</T>
  </Pressable>
);

function JarTile() {
  const router = useRouter();
  const { data } = useBank<Jar[]>("/jars");
  const jar = data?.find((j) => j.status === "OPEN");
  return (
    <Pressable role="button" onPress={() => router.push(jar ? `/jars/${jar.id}` : "/jars")} style={[styles.tile, { backgroundColor: colors.accent }]}>
      <T weight="semibold" color="onAccent" numberOfLines={1}>{jar ? `Hũ ${jar.name}` : "Hũ Lộc"}</T>
      {jar ? (
        <>
          <T size="body" weight="bold" color="onAccent">{vnd(toNumber(jar.balance))}</T>
          <View style={{ marginTop: "auto", gap: 6 }}>
            <Progress percent={jar.percent} color="onAccent" label={jar.name} />
            <T size="caption" color="onAccent">{jar.percent}% của {short(toNumber(jar.target))}</T>
          </View>
        </>
      ) : <T size="caption" color="onAccent">Để dành cho một chuyến đi, một món đồ hay quỹ dự phòng.</T>}
    </Pressable>
  );
}

/** A group with open debts matters more today than the spending of the month. */
function SecondTile() {
  const router = useRouter();
  const { data } = useBank<Groups>("/groups");
  const group = data?.groups.find((g) => toNumber(g.net) !== 0);
  if (!group) return <SpendingTile />;
  const net = toNumber(group.net);
  return (
    <Pressable role="button" onPress={() => router.push(`/groups/${group.id}`)} style={[styles.tile, { backgroundColor: colors.surface }]}>
      <T weight="semibold" numberOfLines={1}>Nhóm {group.name}</T>
      <T size="body" weight="bold" color={net > 0 ? "positive" : "ink"}>{signed(net)}</T>
      <T size="caption" color="ink3" style={{ marginTop: "auto" }}>{net > 0 ? "Bạn được nhận" : group.withName ? `Bạn nợ ${shortName(group.withName)}` : "Bạn đang nợ"}</T>
    </Pressable>
  );
}

function SpendingTile() {
  const router = useRouter();
  const { data: report } = useBank<Report>(`/finance/months/${monthOf(new Date())}`);
  const left = toNumber(report?.left);
  return (
    <Pressable role="button" onPress={() => router.navigate("/spending")} style={[styles.tile, { backgroundColor: colors.surface }]}>
      <T weight="semibold">Đã tiêu tháng này</T>
      <T size="body" weight="bold">{report ? vnd(toNumber(report.spent)) : "…"}</T>
      <T size="caption" color={report?.budget ? (left < 0 ? "negative" : "positive") : "ink3"} style={{ marginTop: "auto" }}>
        {!report?.budget ? "Đặt ngân sách để Lộc nhắc khi sắp tiêu quá tay." : left < 0 ? `Vượt ngân sách ${vnd(-left)}` : `Còn ${vnd(left)} trong ngân sách`}
      </T>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  hero: { backgroundColor: colors.brand, paddingHorizontal: 24, paddingBottom: 24, overflow: "hidden" },
  line: { flexDirection: "row", alignItems: "center", gap: 8, alignSelf: "flex-start" },
  quick: { width: 44, height: 44, borderRadius: radius.md, backgroundColor: colors.surface, alignItems: "center", justifyContent: "center" },
  unread: { position: "absolute", top: 8, right: 8, width: 10, height: 10, borderRadius: 5, backgroundColor: colors.accent },
  tile: { flex: 1, minHeight: 124, padding: 16, borderRadius: radius.lg, gap: 2 },
});
