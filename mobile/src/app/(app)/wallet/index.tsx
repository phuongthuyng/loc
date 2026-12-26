import { useRouter, type Href } from "expo-router";
import { Pressable, View } from "react-native";
import { TextButton } from "@/components/button";
import { ArrowDownLeft, ArrowUpRight, CircleHelp, Landmark, Link2, ReceiptText, SlidersHorizontal, Ticket, Wallet, type LucideIcon } from "@/components/icons";
import { StatementRow } from "@/components/rows";
import { IconButton, Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Empty, Pending, Row, Tile } from "@/components/ui";
import { useAccount, useStatement, useWallet } from "@/hooks/use-statement";
import { hiddenAccount } from "@/lib/format";
import { bankName } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import { colors, radius } from "@/theme";

export default function WalletHome() {
  const router = useRouter();
  const { data: wallet, error, mutate } = useWallet();
  const { data: account } = useAccount();
  const { data: rows } = useStatement(5, "wallet");
  if (!wallet) return <Screen title="Ví Lộc"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  return (
    <Screen title="Ví Lộc" refreshable right={<IconButton Icon={CircleHelp} label="Tài khoản và Ví khác gì nhau" onPress={() => router.push("/wallet/about")} />}>
      <View style={{ backgroundColor: colors.brand, borderRadius: radius.lg, padding: 20, gap: 4 }}>
        <T color="onBrandMuted">Số dư ví</T>
        <T size="amount" weight="bold" color="surface" aria-label="Số dư ví" adjustsFontSizeToFit numberOfLines={1}>{vnd(toNumber(wallet.balance))}</T>
        <T color="surface">Để chi hằng ngày, tách khỏi tài khoản nhận lương</T>
      </View>
      <Card style={{ flexDirection: "row" }}>
        <Quick Icon={ArrowDownLeft} label="Nạp ví" to="/wallet/top-up" />
        <Quick Icon={Landmark} label="Rút về" to="/wallet/withdraw" />
        <Quick Icon={ReceiptText} label="Hoá đơn" to="/bills" />
        <Quick Icon={Ticket} label="Ưu đãi" to="/offers" />
      </Card>
      <Card title="Nguồn tiền">
        <Row left={<Tile Icon={Wallet} tone="brand" />} title="Tài khoản Lộc" text={account && vnd(toNumber(account.availableBalance))} onPress={() => router.push("/account-details")} />
        {wallet.banks.map((b) => <Row key={b.id} left={<Tile Icon={Landmark} />} title={bankName(b.bank)} text={hiddenAccount(b.accountNo)} onPress={() => router.push(`/wallet/banks/${b.id}`)} />)}
        <Row left={<Tile Icon={Link2} />} title={wallet.banks.length ? "Liên kết ngân hàng khác" : "Liên kết ngân hàng"} text="Tài khoản đứng tên bạn" onPress={() => router.push("/wallet/banks/new")} />
        <Row left={<Tile Icon={ArrowUpRight} />} title="Chuyển sang ví khác" text="Theo số điện thoại, miễn phí" onPress={() => router.push("/wallet/send")} />
        <Row left={<Tile Icon={SlidersHorizontal} />} title="Khi quét QR, trừ tiền từ" text={{ WALLET: "Ví Lộc", ACCOUNT: "Tài khoản Lộc", ASK: "Hỏi tôi mỗi lần" }[wallet.defaultSource]} onPress={() => router.push("/wallet/source")} />
      </Card>
      <Card title="Giao dịch ví" action={!!rows?.length && <TextButton onPress={() => router.push("/wallet/history")}>Xem tất cả</TextButton>}>
        {!rows ? <Pending error={null} retry={() => undefined} /> : rows.length ? rows.map((line) => <StatementRow key={line.id} line={line} withDay />)
          : <Empty Icon={Wallet} title="Chưa có giao dịch">Nạp ví từ Tài khoản Lộc hoặc ngân hàng của bạn, không mất phí.</Empty>}
      </Card>
    </Screen>
  );
}

function Quick({ Icon, label, to }: { Icon: LucideIcon; label: string; to: Href }) {
  const router = useRouter();
  return (
    <Pressable role="button" aria-label={label} onPress={() => router.push(to)} style={({ pressed }) => [{ flex: 1, alignItems: "center", gap: 6 }, pressed && { opacity: 0.6 }]}>
      <Tile Icon={Icon} tone="brand" />
      <T size="caption" weight="medium" center>{label}</T>
    </Pressable>
  );
}
