import { useState, type ReactNode } from "react";
import { StyleSheet, TextInput, View, type TextInputProps } from "react-native";
import { inWords, parseAmount, vnd } from "@/lib/money";
import { colors, fonts, radius } from "@/theme";
import { T } from "./text";

type Props = TextInputProps & { label: string; hint?: string; problem?: string | false; right?: ReactNode };

export function Field({ label, hint, problem, right, style, multiline, ...props }: Props) {
  const [focused, setFocused] = useState(false);
  return (
    <View style={{ gap: 6 }}>
      <T weight="semibold">{label}</T>
      <View style={[styles.box, focused && styles.focused, !!problem && { borderColor: colors.negative }]}>
        <TextInput
          aria-label={label} placeholderTextColor={colors.ink3} maxFontSizeMultiplier={1.4} multiline={multiline} {...props}
          onFocus={(e) => { setFocused(true); props.onFocus?.(e); }} onBlur={(e) => { setFocused(false); props.onBlur?.(e); }}
          style={[styles.input, multiline && { minHeight: 112, textAlignVertical: "top" }, style]}
        />
        {right}
      </View>
      {(problem || hint) && <T size="caption" color={problem ? "negative" : "ink3"}>{problem || hint}</T>}
    </View>
  );
}

/** Shows what was typed as an amount, and in words, so that a wrong zero stands out. */
export const AmountField = ({ value, onChange, hint, ...props }: Omit<Props, "value" | "onChange"> & { value: number; onChange: (amount: number) => void }) => (
  <Field
    {...props} inputMode="numeric" hint={inWords(value) || hint} placeholder="0đ" value={value ? vnd(value).slice(0, -1) : ""}
    onChangeText={(text) => onChange(parseAmount(text))} right={value ? <T size="body" color="ink2">đ</T> : undefined}
  />
);

const styles = StyleSheet.create({
  box: { flexDirection: "row", alignItems: "center", gap: 8, minHeight: 56, paddingHorizontal: 16, borderWidth: 1, borderColor: colors.lineStrong, borderRadius: radius.md, backgroundColor: colors.surface },
  focused: { borderColor: colors.brand, borderWidth: 1.5, paddingHorizontal: 15.5 },
  input: { flex: 1, minWidth: 0, fontFamily: fonts.regular, fontSize: 16, color: colors.ink, paddingVertical: 14, outlineWidth: 0, outlineStyle: "none" as "solid" },
});
