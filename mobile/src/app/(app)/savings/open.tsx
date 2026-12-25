import { useRouter } from "expo-router";
import { useState } from "react";
import { Pressable, View } from "react-native";
import { Button, tap } from "@/components/button";
import { AmountField } from "@/components/field";
import { PinSheet } from "@/components/pin";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Facts, Loading, Notice, Problem, Row, Switch } from "@/components/ui";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useAccount } from "@/hooks/use-statement";
import { useBank } from "@/lib/api";
import { date } from "@/lib/format";
import { percent, toNumber, vnd } from "@/lib/money";
import type { Deposit, Quote, Rate } from "@/lib/types";
import { colors, radius } from "@/theme";

const LOWEST = 100_000;
const HIGHEST = 10_000_000_000;

export default function OpenDeposit() {
  const router = useRouter();
  const send = useMoneyRequest();
  const { data: account } = useAccount();
  const { data: rates } = useBank<Rate[]>("/savings/rates");
  const [amount, setAmount] = useState(0);
  const [chosen, setChosen] = useState<number | null>(null);
  const [renews, setRenews] = useState(true);
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const term = chosen ?? rates?.at(-1)?.termMonths;
  const available = toNumber(account?.availableBalance);
  const short = !!account && amount > available;
  const valid = amount >= LOWEST && amount <= HIGHEST && !!term;
  const { data: quote } = useBank<Quote>(valid ? `/savings/quote?amount=${amount}&termMonths=${term}` : null);
  return (
    <Screen title="Mở sổ tiết kiệm" footer={<Button disabled={!quote || short} onPress={() => { setError(null); setAsking(true); }}>Tiếp tục</Button>}>
      <Card style={{ gap: 16 }}><AmountField label="Số tiền gửi" value={amount} onChange={setAmount} hint={`Từ ${vnd(LOWEST)}. Tài khoản dùng được ${vnd(available)}`} problem={short && "Số dư không đủ."} /></Card>
      <Card title="Kỳ hạn">
        {!rates ? <Loading rows={2} /> : (
          <View role="radiogroup" aria-label="Kỳ hạn" style={{ flexDirection: "row", flexWrap: "wrap", gap: 8 }}>
            {rates.map((r) => {
              const on = r.termMonths === term;
              return (
                <Pressable key={r.termMonths} role="radio" aria-checked={on} aria-label={`${r.termMonths} tháng`} onPress={() => { tap(); setChosen(r.termMonths); }}
                  style={{ flexBasis: "47%", flexGrow: 1, padding: 14, borderRadius: radius.md, borderWidth: 1.5, borderColor: on ? colors.brand : colors.line, backgroundColor: on ? colors.brandSoft : colors.surface }}>
                  <T weight="semibold">{r.termMonths} tháng</T><T size="caption" color="positive" weight="medium">{percent(Number(r.rate))}/năm</T>
                </Pressable>
              );
            })}
          </View>
        )}
      </Card>
      <Card>
        <Facts items={[["Đến hạn", quote ? date(quote.maturesOn) : "…"], ["Lãi", quote ? vnd(toNumber(quote.interest)) : "…"], ["Nhận khi đến hạn", quote ? vnd(toNumber(quote.total)) : "…"]]} />
        <Row title="Tự gửi tiếp" text="Đến hạn thì gửi tiếp cả gốc và lãi" right={<Switch label="Tự gửi tiếp" value={renews} onChange={setRenews} />} />
      </Card>
      <Notice>Rút trước hạn thì chỉ được lãi 0,1%/năm cho những ngày đã gửi.</Notice>
      <Problem error={error} />
      {asking && quote && (
        <PinSheet title={`Gửi ${vnd(amount)}`} text={`Kỳ hạn ${term} tháng, đến hạn ${date(quote.maturesOn)}.`} onClose={() => setAsking(false)} onFail={setError}
          onPin={async (pin) => {
            const deposit = await send<Deposit>("/savings", { amount, termMonths: term, renews, pin });
            setAsking(false);
            router.replace(`/savings/${deposit.id}`);
          }} />
      )}
    </Screen>
  );
}
