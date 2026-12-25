import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { AmountDisplay, AmountPad } from "@/components/amount-entry";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { PinSheet } from "@/components/pin";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Avatar, Card, Facts, Problem, Row } from "@/components/ui";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useAccount } from "@/hooks/use-statement";
import { bankName } from "@/lib/labels";
import { inWords, parseAmount, toNumber, vnd } from "@/lib/money";
import type { Transfer } from "@/lib/types";

type Params = { bank: string; accountNo: string; name: string; amount?: string; note?: string };

export default function Send() {
  const router = useRouter();
  const send = useMoneyRequest();
  const params = useLocalSearchParams<Params>();
  const { bank, accountNo, name } = params;
  const { data: account } = useAccount();
  const [amount, setAmount] = useState(() => parseAmount(params.amount ?? ""));
  const [note, setNote] = useState(params.note ?? "");
  const [checking, setChecking] = useState(false);
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const available = toNumber(account?.availableBalance);
  const short = !!account && amount > available;

  if (!checking) {
    return (
      <Screen tone="surface" title="Nhập số tiền" footer={
        <>
          <Button disabled={!amount || !account || short} onPress={() => { setError(null); setChecking(true); }}>Tiếp tục</Button>
          <AmountPad amount={amount} onChange={setAmount} />
        </>
      }>
        <Row left={<Avatar name={name} />} title={name} text={`${bankName(bank)} · ${accountNo}`} />
        <AmountDisplay amount={amount} onChange={setAmount} problem={short && `Bạn có ${vnd(available)}, không đủ để chuyển.`} />
        <Field label="Nội dung" autoComplete="off" maxLength={140} value={note} onChangeText={setNote} placeholder="Không bắt buộc" />
      </Screen>
    );
  }
  return (
    <Screen title="Kiểm tra lại" onBack={() => setChecking(false)} footer={<Button onPress={() => { setError(null); setAsking(true); }}>{`Chuyển ${vnd(amount)}`}</Button>}>
      <View style={{ alignItems: "center", gap: 6, paddingVertical: 16 }}>
        <T color="ink2">Số tiền chuyển</T>
        <T size="amount" weight="bold" adjustsFontSizeToFit numberOfLines={1}>{vnd(amount)}</T>
        <T color="ink2" center>{inWords(amount)}</T>
      </View>
      <Card>
        <Facts items={[
          ["Người nhận", name], ["Ngân hàng", bankName(bank)], ["Số tài khoản", accountNo], !!note.trim() && ["Nội dung", note.trim()],
          ["Phí", "Miễn phí", "positive"], ["Nguồn tiền", "Tài khoản Lộc"], ["Còn lại sau khi chuyển", vnd(available - amount)],
        ]} />
      </Card>
      <Problem error={error} />
      {asking && (
        <PinSheet
          title={`Chuyển ${vnd(amount)}`} text={`Tới ${name}. Nhập mã PIN để xác nhận.`} onClose={() => setAsking(false)} onFail={setError}
          onPin={async (pin) => {
            const transfer = await send<Transfer>("/transfers", { toBank: bank, toAccountNo: accountNo, toName: name, amount, note: note.trim() || null, pin });
            setAsking(false);
            // Going back from the result must not lead to the form again.
            router.dismissAll();
            router.push(`/transfer/${transfer.id}`);
          }}
        />
      )}
    </Screen>
  );
}
