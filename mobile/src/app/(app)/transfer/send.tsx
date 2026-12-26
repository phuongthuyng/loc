import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { AmountDisplay, AmountPad } from "@/components/amount-entry";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Landmark, Wallet } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { ResultHead } from "@/components/result";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Avatar, Card, Choice, Facts, Notice, Problem, Row, Tile } from "@/components/ui";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useAccount, useTransfers, useWallet } from "@/hooks/use-statement";
import { ApiError } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { bankName, isOpen } from "@/lib/labels";
import { inWords, parseAmount, toNumber, vnd } from "@/lib/money";
import type { Transfer } from "@/lib/types";

type Params = { bank: string; accountNo: string; name: string; amount?: string; note?: string };

export default function Send() {
  const router = useRouter();
  const send = useMoneyRequest();
  const params = useLocalSearchParams<Params>();
  const { bank, accountNo, name } = params;
  const { data: account } = useAccount();
  const { data: transfers } = useTransfers();
  const { data: wallet } = useWallet();
  const [amount, setAmount] = useState(() => parseAmount(params.amount ?? ""));
  const [note, setNote] = useState(params.note ?? "");
  const [checking, setChecking] = useState(false);
  const [showing, setShowing] = useState(false);
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const available = toNumber(account?.availableBalance);
  const short = !!account && amount > available;

  if (error instanceof ApiError && error.code === "transfer_in_progress") {
    const waiting = transfers?.find((t) => isOpen(t) && t.toBank === bank && t.toAccountNo === accountNo && toNumber(t.money) === amount);
    return (
      <Screen title="Chuyển tiền" onBack={() => setError(null)} footer={
        <>
          {waiting && <Button onPress={() => { router.dismissAll(); router.push(`/transfer/${waiting.id}`); }}>Xem lệnh đang chờ</Button>}
          <Button variant="outline" onPress={() => router.dismissTo("/transfer")}>Chọn người khác</Button>
        </>
      }>
        <ResultHead kind="waiting" title="Bạn đang có một lệnh chờ">Lệnh trước tới người này chưa có kết quả. Chờ xong rồi hãy chuyển tiếp.</ResultHead>
        <Card><Facts items={[["Tới", name], ["Số tiền", vnd(amount)], !!waiting && ["Gửi lúc", dateTime(waiting.createdAt)], !!waiting && ["Mã giao dịch", waiting.reference]]} /></Card>
      </Screen>
    );
  }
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
  if (showing) {
    return (
      <Screen title="Chọn nguồn tiền" onBack={() => setShowing(false)} footer={<Button onPress={() => setShowing(false)}>Dùng Tài khoản Lộc</Button>}>
        <T color="ink2">{`Chuyển ${vnd(amount)} tới ${bankName(bank)}`}</T>
        <Choice Icon={Landmark} title="Tài khoản Lộc" text={`Còn ${vnd(available)}`} checked onPress={() => undefined} />
        <Card title="Không dùng được cho lệnh này">
          <Row left={<Tile Icon={Wallet} />} title="Ví Lộc" text={`Còn ${vnd(toNumber(wallet?.balance))}, chỉ chuyển sang ví`} />
        </Card>
        <Notice>Lộc không tự gộp tiền từ nhiều nguồn.</Notice>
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
          ["Phí", "Miễn phí", "positive"], ["Còn lại sau khi chuyển", vnd(available - amount)],
        ]} />
      </Card>
      <Card><Row left={<Tile Icon={Landmark} />} title="Tài khoản Lộc" text="Nguồn tiền" onPress={() => setShowing(true)} /></Card>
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
