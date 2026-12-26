import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { AmountInput } from "@/components/amount-entry";
import { Button, TextButton } from "@/components/button";
import { Landmark, Wallet } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { Screen } from "@/components/screen";
import { useBalances } from "@/components/source-picker";
import { T } from "@/components/text";
import { Card, Chips, Choice, Facts, Pending, Problem } from "@/components/ui";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useAccount, useWallet } from "@/hooks/use-statement";
import { hiddenAccount, phone } from "@/lib/format";
import { bankName } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { WalletMove } from "@/lib/types";

const LOWEST = 10_000;
const ACCOUNT = "ACCOUNT";

const TEXTS = {
  in: { title: "Nạp ví", verb: "Nạp", amount: "Số tiền nạp", place: "Nạp từ", fee: "Phí nạp", after: "Số dư ví sau khi nạp", ideas: [200_000, 500_000, 1_000_000] },
  out: { title: "Rút về ngân hàng", verb: "Rút", amount: "Số tiền rút", place: "Rút về", fee: "Phí rút", after: "Số dư ví sau khi rút", ideas: [300_000, 500_000] },
};

/** Money into the wallet or out of it. Both ways ask for an amount and for the other side. */
export function WalletForm({ way }: { way: "in" | "out" }) {
  const router = useRouter();
  const texts = TEXTS[way];
  const params = useLocalSearchParams<{ amount?: string; bankId?: string }>();
  const send = useMoneyRequest();
  const { data: wallet, error: loading, mutate } = useWallet();
  const { data: account } = useAccount();
  const balances = useBalances();
  const [amount, setAmount] = useState(Number(params.amount) || texts.ideas[0]!);
  const [place, setPlace] = useState(params.bankId ?? ACCOUNT);
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<unknown>(null);
  if (!wallet || !balances) return <Screen title={texts.title}><Card><Pending error={loading} retry={() => mutate()} /></Card></Screen>;

  const limit = toNumber(wallet.limit);
  const after = way === "in" ? balances.WALLET + amount : balances.WALLET - amount;
  const problem = amount < LOWEST ? `Ít nhất ${vnd(LOWEST)}`
    : way === "out" ? after < 0 && `Trong ví có ${vnd(balances.WALLET)}, không đủ để rút`
    : after > limit ? `Ví giữ tối đa ${vnd(limit)}` : place === ACCOUNT && amount > balances.ACCOUNT && "Tài khoản Lộc không đủ số dư";
  const linked = wallet.banks.find((b) => b.id === place);
  const other = linked ? bankName(linked.bank) : "Tài khoản Lộc";
  const ideas = texts.ideas.map((idea) => [String(idea), vnd(idea)] as const);
  const all = way === "out" && balances.WALLET >= LOWEST && !texts.ideas.includes(balances.WALLET);
  return (
    <Screen title={texts.title} footer={<><Problem error={error} /><Button disabled={!!problem} onPress={() => { setError(null); setAsking(true); }}>{`${texts.verb} ${vnd(amount)}`}</Button></>}>
      <AmountInput label={texts.amount} amount={amount} onChange={setAmount} problem={problem} hint={way === "out" ? `Trong ví có ${vnd(balances.WALLET)}` : undefined} />
      <View style={{ alignItems: "center", paddingVertical: 8 }}>
        <Chips value={String(amount)} onChange={(value) => setAmount(Number(value))} options={all ? [...ideas, [String(balances.WALLET), "Rút hết"] as const] : ideas} />
      </View>
      <T size="body" weight="semibold" role="heading">{texts.place}</T>
      <View role="radiogroup" aria-label={texts.place} style={{ gap: 12 }}>
        <Choice Icon={Wallet} title="Tài khoản Lộc" checked={place === ACCOUNT} onPress={() => setPlace(ACCOUNT)} text={way === "in" ? `Còn ${vnd(balances.ACCOUNT)}` : `${phone(account?.accountNo ?? "")}, về ngay`} />
        {wallet.banks.map((b) => (
          <Choice key={b.id} Icon={Landmark} title={bankName(b.bank)} checked={place === b.id} onPress={() => setPlace(b.id)} text={`${hiddenAccount(b.accountNo)}, ${way === "in" ? "đã liên kết" : "trong 5 phút"}`} />
        ))}
      </View>
      {!wallet.banks.length && <TextButton onPress={() => router.push("/wallet/banks/new")}>Liên kết ngân hàng của bạn</TextButton>}
      <Card><Facts items={[[texts.fee, "Miễn phí"], [texts.after, vnd(Math.max(after, 0))]]} /></Card>
      {asking && (
        <PinSheet text={way === "in" ? `Nạp ${vnd(amount)} vào Ví Lộc` : `Rút ${vnd(amount)} về ${other}`} onClose={() => setAsking(false)} onFail={setError}
          onPin={async (pin) => {
            const move = await send<WalletMove>(way === "in" ? "/wallet/top-ups" : "/wallet/withdrawals", { bankId: linked?.id ?? null, amount, pin });
            setAsking(false);
            // Someone who only wanted to pay goes back to that order after the top-up.
            router.replace({ pathname: "/wallet/moves/[id]", params: { id: move.id, ...(params.amount && { back: "1" }) } });
          }} />
      )}
    </Screen>
  );
}
