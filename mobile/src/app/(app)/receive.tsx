import { useState } from "react";
import { Share, useWindowDimensions, View } from "react-native";
import { Leaves } from "@/components/brand";
import { Button, TextButton } from "@/components/button";
import { AmountField, Field } from "@/components/field";
import { Qr } from "@/components/qr";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Pending } from "@/components/ui";
import { useAccount } from "@/hooks/use-statement";
import { phone } from "@/lib/format";
import { vnd } from "@/lib/money";
import { accountQr } from "@/lib/vietqr";
import { colors, radius } from "@/theme";

export default function Receive() {
  const { width } = useWindowDimensions();
  const { data: account, error, mutate } = useAccount();
  const [amount, setAmount] = useState(0);
  const [note, setNote] = useState("");
  const [editing, setEditing] = useState(false);
  if (!account) return <Screen title="Nhận tiền"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  if (editing) {
    return (
      <Screen title="Số tiền muốn nhận" onBack={() => setEditing(false)} footer={<Button onPress={() => setEditing(false)}>Xong</Button>}>
        <Card style={{ gap: 16 }}>
          <AmountField label="Số tiền" value={amount} onChange={setAmount} hint="Để trống thì người chuyển tự nhập" />
          <Field label="Nội dung" value={note} onChangeText={setNote} maxLength={25} placeholder="Không bắt buộc" />
        </Card>
      </Screen>
    );
  }
  return (
    <Screen tone="brand" title="Nhận tiền" behind={<Leaves height={430} style={{ top: 160, right: -90 }} />}
      footer={<Button variant="accent" onPress={() => void Share.share({ message: `Số tài khoản Lộc: ${account.accountNo}\nTên: ${account.ownerName}${amount ? `\nSố tiền: ${vnd(amount)}` : ""}` }).catch(() => undefined)}>Chia sẻ số tài khoản</Button>}>
      <View style={{ alignItems: "center", gap: 4, padding: 24, borderRadius: radius.xl, backgroundColor: colors.surface }}>
        <Qr content={accountQr(account.accountNo, amount, note)} size={Math.min(width - 96, 264)} label="Mã QR nhận tiền" />
        <T size="body" weight="semibold" center style={{ marginTop: 16 }}>{account.ownerName}</T>
        <T color="ink2">{phone(account.accountNo)} · Lộc</T>
        {amount > 0 && <T size="h2" weight="bold" style={{ marginTop: 8 }}>{vnd(amount)}</T>}
        {!!note.trim() && <T color="ink2">{note.trim()}</T>}
      </View>
      <View style={{ paddingVertical: 8 }}><TextButton color="accent" onPress={() => setEditing(true)}>{amount ? "Đổi số tiền" : "Thêm số tiền"}</TextButton></View>
      <T size="caption" color="onBrandMuted" center>Mã này chỉ dùng giữa các tài khoản Lộc, app ngân hàng thật không chuyển vào được.</T>
    </Screen>
  );
}
