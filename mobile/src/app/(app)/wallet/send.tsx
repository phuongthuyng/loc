import { useRouter } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { AmountField, Field } from "@/components/field";
import { Wallet } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { Screen } from "@/components/screen";
import { Notice, Problem } from "@/components/ui";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useWallet } from "@/hooks/use-statement";
import { useBank } from "@/lib/api";
import { errorText } from "@/lib/errors";
import { isPhone, phone as withSpaces } from "@/lib/format";
import { toNumber, vnd } from "@/lib/money";
import type { WalletMove } from "@/lib/types";

const LOWEST = 1000;

export default function SendToWallet() {
  const router = useRouter();
  const send = useMoneyRequest();
  const { data: wallet } = useWallet();
  const [phone, setPhone] = useState("");
  const [amount, setAmount] = useState(0);
  const [note, setNote] = useState("");
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const { data: receiver, error: unknown } = useBank<{ name: string }>(isPhone(phone) ? `/wallet/receivers/${phone}` : null, { shouldRetryOnError: false });
  const balance = toNumber(wallet?.balance);
  const short = !!wallet && amount > balance;
  return (
    <Screen title="Chuyển sang ví khác" footer={<><Problem error={error} /><Button disabled={!receiver || !wallet || amount < LOWEST || short} onPress={() => { setError(null); setAsking(true); }}>{amount ? `Chuyển ${vnd(amount)}` : "Chuyển"}</Button></>}>
      <Field label="Số điện thoại người nhận" inputMode="tel" autoComplete="off" value={withSpaces(phone)} onChangeText={(text) => setPhone(text.replace(/\D/g, "").slice(0, 10))}
        hint={receiver && `${receiver.name}, đang dùng Ví Lộc`} problem={!!unknown && errorText(unknown)} />
      <AmountField label="Số tiền" value={amount} onChange={setAmount} hint={wallet && `Ví Lộc còn ${vnd(balance)}`} problem={short && `Ví Lộc còn ${vnd(balance)}, không đủ`} />
      <Field label="Lời nhắn" autoComplete="off" maxLength={140} value={note} onChangeText={setNote} placeholder="Không bắt buộc" />
      <Notice Icon={Wallet}>Ví sang ví miễn phí và tới ngay.</Notice>
      {asking && receiver && (
        <PinSheet text={`Chuyển ${vnd(amount)} tới ví ${receiver.name}`} onClose={() => setAsking(false)} onFail={setError}
          onPin={async (pin) => {
            const move = await send<WalletMove>("/wallet/transfers", { phone, amount, note: note.trim() || null, pin });
            setAsking(false);
            router.replace(`/wallet/moves/${move.id}`);
          }} />
      )}
    </Screen>
  );
}
