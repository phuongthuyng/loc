import { useRouter } from "expo-router";
import { View } from "react-native";
import { ArrowDownLeft, ArrowUpRight, Check, Landmark, QrCode, Wallet, type LucideIcon } from "@/components/icons";
import { Screen } from "@/components/screen";
import { useBalances } from "@/components/source-picker";
import { T } from "@/components/text";
import { Card, Row, Tile, type TileTone } from "@/components/ui";
import { useWallet } from "@/hooks/use-statement";
import { bankName } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import { colors } from "@/theme";

export default function About() {
  const router = useRouter();
  const balances = useBalances();
  const { data: wallet } = useWallet();
  const other = wallet?.banks[0] ? bankName(wallet.banks[0].bank) : "ngân hàng khác";
  return (
    <Screen title="Tài khoản và Ví">
      <Purse Icon={Landmark} tone="brand" title="Tài khoản Lộc" amount={balances?.ACCOUNT} uses={["Nhận lương, chuyển tiền, tiết kiệm", "Chuyển tới mọi ngân hàng"]} />
      <Purse Icon={Wallet} tone="accent" title="Ví Lộc" amount={balances?.WALLET} uses={["Quét QR, trả hoá đơn, nạp điện thoại", `Tối đa ${vnd(toNumber(wallet?.limit) || 20_000_000)} trong ví`]} />
      <Card title="Tiền đi thế nào">
        <Row left={<Tile Icon={ArrowDownLeft} tone="positive" />} title="Nạp ví" text={`Từ Tài khoản Lộc hoặc ${other}`} onPress={() => router.push("/wallet/top-up")} />
        <Row left={<Tile Icon={ArrowUpRight} />} title="Rút ví" text={`Về Tài khoản Lộc ngay, về ${other} trong 5 phút`} onPress={() => router.push("/wallet/withdraw")} />
        <Row left={<Tile Icon={QrCode} tone="brand" />} title="Quét QR" text={wallet?.defaultSource === "ACCOUNT" ? "Trừ Tài khoản Lộc trước, bạn đổi được" : wallet?.defaultSource === "ASK" ? "Hỏi bạn mỗi lần" : "Trừ Ví Lộc trước, bạn đổi được"} onPress={() => router.push("/wallet/source")} />
      </Card>
      <T color="ink2">Hai số dư tách riêng, không cộng chung. Mỗi lần nạp hoặc rút đều có biên lai.</T>
    </Screen>
  );
}

const Purse = ({ Icon, tone, title, amount, uses }: { Icon: LucideIcon; tone: TileTone; title: string; amount?: number; uses: string[] }) => (
  <Card style={{ gap: 10 }}>
    <View style={{ flexDirection: "row", alignItems: "center", gap: 12 }}>
      <Tile Icon={Icon} tone={tone} />
      <View><T weight="semibold">{title}</T><T size="body" weight="bold">{amount === undefined ? "…" : vnd(amount)}</T></View>
    </View>
    {uses.map((use) => <View key={use} style={{ flexDirection: "row", gap: 10 }}><Check size={18} color={colors.brand} /><T color="ink2" style={{ flex: 1 }}>{use}</T></View>)}
  </Card>
);
