import { Pressable, TextInput, View } from "react-native";
import { amountIdeas, inWords, parseAmount, vnd } from "@/lib/money";
import { colors, fonts, radius } from "@/theme";
import { NumberPad } from "./number-pad";
import { T } from "./text";

export function AmountDisplay({ amount, problem, onChange }: { amount: number; problem?: string | false; onChange: (amount: number) => void }) {
  return (
    <View style={{ alignItems: "center", gap: 8, paddingVertical: 16 }}>
      <T size="amount" weight="bold" aria-label="Số tiền" color={amount ? "ink" : "lineStrong"} adjustsFontSizeToFit numberOfLines={1}>{vnd(amount)}</T>
      <View aria-live="polite" style={{ minHeight: 24 }}><T color={problem ? "negative" : "ink2"} center>{problem || inWords(amount)}</T></View>
      <View style={{ flexDirection: "row", gap: 8, minHeight: 36 }}>
        {amountIdeas(amount).filter((idea) => idea !== amount).map((idea) => (
          <Pressable key={idea} role="button" onPress={() => onChange(idea)} style={{ paddingHorizontal: 12, paddingVertical: 7, borderRadius: radius.sm, backgroundColor: colors.brandSoft }}>
            <T size="caption" weight="medium" color="brand">{vnd(idea)}</T>
          </Pressable>
        ))}
      </View>
    </View>
  );
}

const DIGITS = 12;

export const AmountPad = ({ amount, onChange }: { amount: number; onChange: (amount: number) => void }) => (
  <NumberPad zeros onKey={(key) => { const next = `${amount || ""}${key}`; if (next.length <= DIGITS) onChange(Number(next)); }} onDelete={() => onChange(Math.floor(amount / 10))} />
);

type InputProps = { label: string; amount: number; onChange: (amount: number) => void; hint?: string; problem?: string | false };

/** A large amount that can be typed over, for forms where the ready amounts below it are usually enough. */
export const AmountInput = ({ label, amount, onChange, hint, problem }: InputProps) => (
  <View style={{ alignItems: "center", gap: 6, paddingTop: 12 }}>
    <T color="ink2">{label}</T>
    <TextInput
      aria-label={label} inputMode="numeric" value={vnd(amount)} onChangeText={(text) => onChange(parseAmount(text === vnd(amount).slice(0, -1) ? text.slice(0, -1) : text))}
      selection={{ start: vnd(amount).length - 1 }} maxFontSizeMultiplier={1.2}
      style={{ alignSelf: "stretch", textAlign: "center", fontFamily: fonts.bold, fontSize: 36, color: amount ? colors.ink : colors.lineStrong, padding: 0, outlineWidth: 0 }}
    />
    <View aria-live="polite"><T color={problem ? "negative" : "ink2"} center>{problem || hint || inWords(amount)}</T></View>
  </View>
);
