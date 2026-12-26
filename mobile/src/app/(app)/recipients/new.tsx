import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { BankPicker } from "@/components/bank-picker";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Check } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Loading, Notice, Problem, Row, Switch } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import { errorText } from "@/lib/errors";
import type { Recipient } from "@/lib/types";
import { colors, radius } from "@/theme";

export default function NewRecipient() {
  const router = useRouter();
  const given = useLocalSearchParams<{ bank?: string; accountNo?: string }>();
  const [code, setCode] = useState(given.bank ?? "LOC");
  const [accountNo, setAccountNo] = useState(given.accountNo ?? "");
  const [nickname, setNickname] = useState("");
  const [favourite, setFavourite] = useState(true);
  const [asking, setAsking] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  const complete = code === "LOC" ? /^0\d{9}$/.test(accountNo) : /^\d{6,19}$/.test(accountNo);
  const { data: owner, error, isLoading } = useBank<{ ownerName: string }>(complete ? `/banks/${code}/accounts/${accountNo}` : null, { shouldRetryOnError: false });
  return (
    <Screen title="Thêm người nhận" footer={<Button disabled={!owner} onPress={() => { setFailure(null); setAsking(true); }}>Lưu người nhận</Button>}>
      <Card style={{ gap: 16 }}>
        <BankPicker value={code} onChange={setCode} />
        <Field label="Số tài khoản" inputMode="numeric" autoComplete="off" maxLength={19} value={accountNo} placeholder={code === "LOC" ? "Số điện thoại người nhận" : ""} onChangeText={(text) => setAccountNo(text.replace(/\D/g, ""))} />
        {complete && (error ? <Notice tone="negative">{errorText(error)}</Notice> : isLoading ? <Loading rows={1} /> : owner && (
          <View style={{ flexDirection: "row", alignItems: "center", gap: 12, padding: 14, borderRadius: radius.md, backgroundColor: colors.positiveSoft }}>
            <Check size={20} color={colors.positive} />
            <View><T weight="semibold">{owner.ownerName}</T><T size="caption" color="positive">Tên do ngân hàng trả về</T></View>
          </View>
        ))}
        <Field label="Tên gợi nhớ (không bắt buộc)" autoComplete="off" maxLength={50} value={nickname} onChangeText={setNickname} />
        <Row title="Thêm vào Hay chuyển" text="Hiện ở đầu danh sách" right={<Switch label="Thêm vào Hay chuyển" value={favourite} onChange={setFavourite} />} />
      </Card>
      <Problem error={failure} />
      {asking && (
        <PinSheet text={`Lưu ${owner?.ownerName} vào danh sách người nhận.`} onClose={() => setAsking(false)} onFail={setFailure} onPin={async (pin) => {
          const saved = await bank<Recipient>("/recipients", { method: "POST", body: { bank: code, accountNo, nickname: nickname.trim() || null, favourite, pin } });
          setAsking(false);
          void reloadAll();
          router.replace(`/recipients/${saved.id}`);
        }} />
      )}
    </Screen>
  );
}
