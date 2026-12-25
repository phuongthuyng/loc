import { useRouter } from "expo-router";
import { Pressable, StyleSheet, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { colors, radius } from "@/theme";
import { ChartPie, House, QrCode, ReceiptText, UserRound, type LucideIcon } from "./icons";
import { T } from "./text";

const TABS: [name: string, label: string, Icon: LucideIcon][] = [
  ["index", "Trang chủ", House], ["transactions", "Giao dịch", ReceiptText], ["spending", "Chi tiêu", ChartPie], ["account", "Tài khoản", UserRound],
];

export function TabBar({ active, onOpen }: { active: string; onOpen: (name: string) => void }) {
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const tabs = TABS.map(([name, label, Icon]) => {
    const on = name === active;
    return (
      <Pressable key={name} role="tab" aria-selected={on} aria-label={label} onPress={() => onOpen(name)} style={styles.tab}>
        <Icon size={24} color={on ? colors.brand : colors.ink3} strokeWidth={1.8} />
        <T size="caption" weight="medium" color={on ? "brand" : "ink3"} maxFontSizeMultiplier={1.1} numberOfLines={1}>{label}</T>
      </Pressable>
    );
  });
  return (
    <View role="tablist" style={[styles.bar, { paddingBottom: Math.max(insets.bottom, 12) }]}>
      {tabs.slice(0, 2)}
      <Pressable role="button" aria-label="Quét QR" onPress={() => router.push("/scan")} style={styles.tab}>
        <View style={styles.scan}><QrCode size={26} color={colors.onAccent} strokeWidth={1.8} /></View>
        <T size="caption" weight="medium" maxFontSizeMultiplier={1.1} numberOfLines={1}>Quét QR</T>
      </Pressable>
      {tabs.slice(2)}
    </View>
  );
}

const styles = StyleSheet.create({
  bar: { flexDirection: "row", alignItems: "flex-end", backgroundColor: colors.surface, paddingTop: 8, borderTopWidth: 1, borderTopColor: colors.subtle },
  tab: { flex: 1, alignItems: "center", gap: 4, minHeight: 48, justifyContent: "flex-end" },
  scan: { width: 52, height: 52, borderRadius: radius.lg, backgroundColor: colors.accent, alignItems: "center", justifyContent: "center" },
});
