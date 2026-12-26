import { useFocusEffect, useRouter } from "expo-router";
import { StatusBar } from "expo-status-bar";
import { useCallback, useState, type ReactNode } from "react";
import { BackHandler, KeyboardAvoidingView, Pressable, RefreshControl, ScrollView, StyleSheet, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { reloadAll } from "@/lib/api";
import { colors } from "@/theme";
import { ArrowLeft, type LucideIcon } from "./icons";
import { T } from "./text";

export const IconButton = ({ Icon, label, onPress, onBrand }: { Icon: LucideIcon; label: string; onPress: () => void; onBrand?: boolean }) => (
  <Pressable role="button" aria-label={label} onPress={onPress} hitSlop={6} style={({ pressed }) => [styles.icon, pressed && { opacity: 0.5 }]}>
    <Icon size={24} color={onBrand ? colors.surface : colors.ink} strokeWidth={1.8} />
  </Pressable>
);

/** Goes home when the screen was opened directly, for example by a link. */
export function useBack() {
  const router = useRouter();
  return () => (router.canGoBack() ? router.back() : router.replace("/"));
}

type Props = {
  children: ReactNode;
  title?: string;
  /** A large title of a tab, without a way back. */
  tab?: boolean;
  tone?: "page" | "surface" | "brand" | "brandStrong";
  right?: ReactNode;
  footer?: ReactNode;
  onBack?: (() => void) | null;
  refreshable?: boolean;
  behind?: ReactNode;
};

export function Screen({ children, title, tab, tone = "page", right, footer, onBack, refreshable, behind }: Props) {
  const insets = useSafeAreaInsets();
  const back = useBack();
  const [refreshing, setRefreshing] = useState(false);
  const onBrand = tone.startsWith("brand");
  // The back button of Android has to go one step back inside a form too, like the arrow at the top.
  useFocusEffect(useCallback(() => {
    if (!onBack) return;
    const listener = BackHandler.addEventListener("hardwareBackPress", () => { onBack(); return true; });
    return () => listener.remove();
  }, [onBack]));
  const refresh = async () => {
    setRefreshing(true);
    await reloadAll().catch(() => undefined);
    setRefreshing(false);
  };
  return (
    <KeyboardAvoidingView behavior="padding" style={{ flex: 1, backgroundColor: colors[tone] }}>
      <StatusBar style={onBrand ? "light" : "dark"} />
      {behind}
      <View style={[styles.head, { paddingTop: insets.top + 8, minHeight: insets.top + 60 }]}>
        {!tab && (onBack === null ? <View style={styles.icon} /> : <IconButton Icon={ArrowLeft} label="Quay lại" onPress={onBack ?? back} onBrand={onBrand} />)}
        <T size={tab ? "h2" : "body"} weight={tab ? "bold" : "semibold"} color={onBrand ? "surface" : "ink"} role="heading" center={!tab} numberOfLines={1} style={{ flex: 1, paddingLeft: tab ? 8 : 0 }}>{title}</T>
        {right ?? (!tab && <View style={styles.icon} />)}
      </View>
      <ScrollView
        style={{ flex: 1 }} contentContainerStyle={[styles.content, tone !== "page" && { paddingHorizontal: 24 }]} keyboardShouldPersistTaps="handled"
        refreshControl={refreshable ? <RefreshControl refreshing={refreshing} onRefresh={refresh} tintColor={colors.brand} /> : undefined}
      >
        {children}
      </ScrollView>
      {footer && <View style={[styles.footer, { paddingBottom: Math.max(insets.bottom, 16) }]}>{footer}</View>}
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  head: { flexDirection: "row", alignItems: "center", paddingHorizontal: 16, paddingBottom: 8 },
  icon: { width: 44, height: 44, alignItems: "center", justifyContent: "center" },
  content: { paddingHorizontal: 16, paddingTop: 8, paddingBottom: 24, gap: 12, flexGrow: 1 },
  footer: { paddingHorizontal: 24, paddingTop: 12, gap: 12 },
});
