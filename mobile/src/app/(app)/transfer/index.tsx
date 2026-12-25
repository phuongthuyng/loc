import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { Pressable, ScrollView, View } from "react-native";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Lock, QrCode } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Avatar, Card, Loading, Notice, Row, Tile } from "@/components/ui";
import { useAccount, useTransfers } from "@/hooks/use-statement";
import { useBank } from "@/lib/api";
import { errorText } from "@/lib/errors";
import { maskAccount } from "@/lib/format";
import { BANKS, bankName } from "@/lib/labels";
import { recentRecipients } from "@/lib/statement";
import { colors, radius } from "@/theme";

type Params = { bank?: string; accountNo?: string; amount?: string; note?: string };

export default function Recipient() {
  const router = useRouter();
  const scanned = useLocalSearchParams<Params>();
  const { data: account } = useAccount();
  const { data: transfers } = useTransfers();
  const [bank, setBank] = useState(scanned.bank && scanned.bank in BANKS ? scanned.bank : "LOC");
  const [accountNo, setAccountNo] = useState((scanned.accountNo ?? "").replace(/\D/g, ""));
  const [typedName, setTypedName] = useState("");

  const inside = bank === "LOC";
  const complete = inside ? /^0\d{9}$/.test(accountNo) : /^\d{6,19}$/.test(accountNo);
  const own = inside && accountNo === account?.accountNo;
  const { data: owner, error, isLoading } = useBank<{ ownerName: string }>(
    inside && complete && !own ? `/accounts/${accountNo}/owner` : null, { shouldRetryOnError: false });
  const name = inside ? (owner?.ownerName ?? "") : typedName.trim();
  const next = (to: { bank: string; accountNo: string; name: string }) =>
    router.push({ pathname: "/transfer/send", params: { ...to, amount: scanned.amount ?? "", note: scanned.note ?? "" } });
  const others = recentRecipients(transfers ?? [], 5);

  return (
    <Screen title="Chuyển tiền" footer={<Button disabled={!complete || !name || own} onPress={() => next({ bank, accountNo, name })}>Tiếp tục</Button>}>
      <Card style={{ gap: 16 }}>
        <View style={{ gap: 6 }}>
          <T weight="semibold">Ngân hàng</T>
          <ScrollView horizontal showsHorizontalScrollIndicator={false} role="radiogroup" aria-label="Ngân hàng" contentContainerStyle={{ gap: 8 }}>
            {Object.entries(BANKS).map(([code, label]) => (
              <Pressable key={code} role="radio" aria-label={label} aria-checked={bank === code} onPress={() => { setBank(code); setTypedName(""); }}
                style={{ minHeight: 44, paddingHorizontal: 16, justifyContent: "center", borderRadius: radius.md, borderWidth: 1, borderColor: bank === code ? colors.brand : colors.line, backgroundColor: bank === code ? colors.brandSoft : colors.surface }}>
                <T weight="medium" color={bank === code ? "brand" : "ink2"}>{label}</T>
              </Pressable>
            ))}
          </ScrollView>
        </View>
        <Field label="Số tài khoản" inputMode="numeric" autoComplete="off" maxLength={19} value={accountNo} placeholder={inside ? "Số điện thoại người nhận" : ""} onChangeText={(text) => setAccountNo(text.replace(/\D/g, ""))} />
        {inside && complete && (own ? <Notice tone="warning">Đây là tài khoản của chính bạn.</Notice>
          : error ? <Notice tone="negative">{errorText(error)}</Notice>
          : isLoading ? <Loading rows={1} />
          : !!name && <Row left={<Avatar name={name} tone="accent" />} title={name} text={`Lộc · ${accountNo}`} />)}
        {!inside && <Field label="Tên người nhận" autoComplete="off" autoCorrect={false} maxLength={100} value={typedName} onChangeText={setTypedName} hint="Kiểm tra kỹ: Lộc không tra được tên ở ngân hàng khác." />}
      </Card>
      <Card><Row left={<Tile Icon={QrCode} tone="accent" />} title="Quét mã QR" text="Điền sẵn ngân hàng và số tài khoản" onPress={() => router.push("/scan")} /></Card>
      {!!others.length && (
        <Card title="Gần đây">
          {others.map((t) => <Row key={t.id} left={<Avatar name={t.toName} />} title={t.toName} text={`${bankName(t.toBank)} · ${maskAccount(t.toAccountNo)}`} onPress={() => next({ bank: t.toBank, accountNo: t.toAccountNo, name: t.toName })} />)}
        </Card>
      )}
      <Notice Icon={Lock}>Lệnh chỉ chạy khi bạn nhập mã PIN. Lộc không bao giờ hỏi PIN qua điện thoại hay tin nhắn.</Notice>
    </Screen>
  );
}
