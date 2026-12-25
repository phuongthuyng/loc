import * as Clipboard from "expo-clipboard";
import { useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { DemoDeposit } from "@/components/demo-deposit";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Facts, Pending } from "@/components/ui";
import { useAccount } from "@/hooks/use-statement";
import { phone } from "@/lib/format";
import { toNumber, vnd } from "@/lib/money";
import { colors, radius } from "@/theme";

export default function AccountDetails() {
  const router = useRouter();
  const { data: account, error, mutate } = useAccount();
  const [copied, setCopied] = useState(false);
  if (!account) return <Screen title="Tài khoản Lộc"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  return (
    <Screen title="Tài khoản Lộc" refreshable footer={
      <>
        <Button onPress={async () => { await Clipboard.setStringAsync(account.accountNo); setCopied(true); setTimeout(() => setCopied(false), 2000); }}>{copied ? "Đã sao chép" : "Sao chép số tài khoản"}</Button>
        <Button variant="outline" onPress={() => router.navigate("/transactions")}>Xem giao dịch</Button>
      </>
    }>
      <View style={{ backgroundColor: colors.brand, borderRadius: radius.lg, padding: 20 }}>
        <T color="onBrandMuted">Số dư</T><T size="h1" weight="bold" color="surface">{vnd(toNumber(account.ledgerBalance))}</T>
      </View>
      <Card>
        <Facts items={[
          ["Chủ tài khoản", account.ownerName], ["Số tài khoản", phone(account.accountNo)], ["Loại", "Thanh toán, tiền Việt"],
          ["Đang giữ", vnd(toNumber(account.reservedBalance))], ["Dùng được", vnd(toNumber(account.availableBalance))], ["Phí duy trì", "0đ"],
        ]} />
      </Card>
      <DemoDeposit />
    </Screen>
  );
}
