import * as Haptics from "expo-haptics";
import { ActivityIndicator, Platform, Pressable, StyleSheet, View } from "react-native";
import { colors, radius, type Color } from "@/theme";
import type { LucideIcon } from "./icons";
import { T } from "./text";

const variants = {
  brand: { background: "brand", text: "surface" },
  accent: { background: "accent", text: "onAccent" },
  soft: { background: "brandSoft", text: "brand" },
  outline: { background: "surface", text: "ink" },
  danger: { background: "negative", text: "surface" },
} as const satisfies Record<string, { background: Color; text: Color }>;

type Props = {
  children: string;
  onPress: () => void;
  variant?: keyof typeof variants;
  Icon?: LucideIcon;
  busy?: boolean;
  disabled?: boolean;
  small?: boolean;
  grow?: boolean;
};

export function Button({ children, onPress, variant = "brand", Icon, busy, disabled, small, grow }: Props) {
  const { background, text } = variants[variant];
  return (
    <Pressable
      role="button" aria-label={children} aria-busy={busy} aria-disabled={disabled || busy} disabled={disabled || busy} onPress={onPress}
      style={({ pressed }) => [styles.button, small && styles.small, grow && { flex: 1 }, { backgroundColor: colors[background] },
        variant === "outline" && styles.outline, disabled && !busy && styles.disabled, pressed && styles.pressed]}
    >
      {busy ? <ActivityIndicator color={colors[text]} /> : (
        <View style={styles.content}>
          {Icon && <Icon size={20} color={colors[text]} />}
          <T size={small ? "small" : "body"} weight="semibold" color={text} center>{children}</T>
        </View>
      )}
    </Pressable>
  );
}

export const TextButton = ({ children, onPress, color = "brand", disabled }: { children: string; onPress: () => void; color?: Color; disabled?: boolean }) => (
  <Pressable role="button" disabled={disabled} onPress={onPress} hitSlop={12} style={({ pressed }) => [{ paddingVertical: 4 }, (pressed || disabled) && { opacity: 0.5 }]}>
    <T weight="semibold" color={color} center>{children}</T>
  </Pressable>
);

/** The phone taps back when a key or a switch is pressed. Browsers have nothing like it. */
export const tap = () => { if (Platform.OS !== "web") void Haptics.selectionAsync(); };

const styles = StyleSheet.create({
  button: { minHeight: 52, borderRadius: radius.md, paddingHorizontal: 20, paddingVertical: 10, justifyContent: "center" },
  small: { minHeight: 44, paddingHorizontal: 16, alignSelf: "center" },
  outline: { borderWidth: 1, borderColor: colors.lineStrong },
  content: { flexDirection: "row", alignItems: "center", justifyContent: "center", gap: 10 },
  disabled: { opacity: 0.4 },
  pressed: { opacity: 0.85, transform: [{ scale: 0.985 }] },
});
