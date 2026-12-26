import { useRouter } from "expo-router";
import { useState } from "react";
import { Pressable, StyleSheet, View } from "react-native";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Ticket, User } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { IconButton, Screen } from "@/components/screen";
import { SourcePicker, useBalances } from "@/components/source-picker";
import { T } from "@/components/text";
import { Loading, Notice, Problem } from "@/components/ui";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { useAccount } from "@/hooks/use-statement";
import { useBank } from "@/lib/api";
import { errorText } from "@/lib/errors";
import { isPhone, phone as withSpaces } from "@/lib/format";
import { SOURCES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Carrier, PaySource, ServicePayment } from "@/lib/types";
import { colors, radius } from "@/theme";

export default function PhoneTopUp() {
  const router = useRouter();
  const send = useMoneyRequest();
  const { data: account } = useAccount();
  const balances = useBalances();
  const own = account?.accountNo ?? "";
  const [typed, setTyped] = useState<string>();
  const [money, setMoney] = useState(100_000);
  const [source, setSource] = useState<PaySource>("ACCOUNT");
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const phone = typed ?? own;
  const { data: carrier, error: unknown } = useBank<Carrier>(isPhone(phone) ? `/phone-top-ups/offers?phone=${phone}` : null, { shouldRetryOnError: false, keepPreviousData: true });
  const known = isPhone(phone) && !unknown ? carrier : undefined;
  const price = (p: Carrier["prices"][number]) => toNumber(source === "ACCOUNT" ? p.fromAccount : p.fromWallet);
  const chosen = known?.prices.find((p) => toNumber(p.money) === money);
  const pay = chosen ? price(chosen) : 0;
  const cheaper = known?.prices.some((p) => toNumber(p.fromAccount) < toNumber(p.money));
  const short = !!balances && balances[source] < pay;
  return (
    <Screen title="Nạp điện thoại" right={<IconButton Icon={User} label="Dùng số của tôi" onPress={() => setTyped(own)} />} footer={
      <>
        <Problem error={error} />
        <View style={{ flexDirection: "row", justifyContent: "space-between", alignItems: "center" }}>
          <T color="ink2">Cần trả</T><T size="body" weight="bold" aria-label="Cần trả">{vnd(pay)}</T>
        </View>
        <Button disabled={!chosen || !balances || short} onPress={() => { setError(null); setAsking(true); }}>{`Nạp ${vnd(money)}`}</Button>
      </>
    }>
      <Field label="Số điện thoại" inputMode="tel" autoComplete="off" value={withSpaces(phone)} onChangeText={(text) => setTyped(text.replace(/\D/g, "").slice(0, 10))}
        hint={known && `${known.name}, trả trước`} problem={!!unknown && errorText(unknown)} />
      <T weight="semibold" role="heading">Mệnh giá</T>
      {!known ? !unknown && isPhone(phone) && <Loading /> : (
        <View role="radiogroup" aria-label="Mệnh giá" style={styles.grid}>
          {known.prices.map((p) => {
            const value = toNumber(p.money);
            const on = value === money;
            return (
              <Pressable key={value} role="radio" aria-checked={on} aria-label={vnd(value)} onPress={() => setMoney(value)} style={[styles.card, on && styles.on]}>
                <T size="body" weight="semibold" color={on ? "brand" : "ink"}>{vnd(value)}</T>
                <T size="caption" color="ink3">Trả {vnd(price(p))}</T>
              </Pressable>
            );
          })}
        </View>
      )}
      {cheaper && (
        <View style={styles.offer}><Ticket size={20} color={colors.positive} /><T color="positive" weight="medium" style={{ flex: 1 }}>Đang giảm 3% khi nạp bằng tài khoản Lộc</T></View>
      )}
      <SourcePicker value={source} onChange={setSource} amount={pay} first="ACCOUNT" />
      {short && <Notice tone="warning">{`${SOURCES[source]} không đủ để nạp. Lộc không tự lấy tiền từ nguồn khác.`}</Notice>}
      {asking && (
        <PinSheet text={`Trả ${vnd(pay)} từ ${SOURCES[source]}`} onClose={() => setAsking(false)} onFail={setError}
          onPin={async (pin) => {
            const payment = await send<ServicePayment>("/phone-top-ups", { phone, amount: money, source, pin });
            setAsking(false);
            router.replace(`/service-payments/${payment.id}`);
          }} />
      )}
    </Screen>
  );
}

const styles = StyleSheet.create({
  grid: { flexDirection: "row", flexWrap: "wrap", gap: 12 },
  card: { flexGrow: 1, flexBasis: "45%", padding: 15, gap: 2, borderRadius: radius.lg, borderWidth: 1, borderColor: colors.line, backgroundColor: colors.surface },
  on: { borderColor: colors.brand, backgroundColor: colors.brandSoft },
  offer: { flexDirection: "row", alignItems: "center", gap: 12, padding: 14, borderRadius: radius.md, backgroundColor: colors.positiveSoft },
});
