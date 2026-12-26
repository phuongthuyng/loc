import * as Clipboard from "expo-clipboard";
import { StatusBar } from "expo-status-bar";
import { useState } from "react";
import { View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Leaves } from "@/components/brand";
import { Button } from "@/components/button";
import { Check, Copy } from "@/components/icons";
import { IconButton } from "@/components/screen";
import { T } from "@/components/text";
import { Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { phone } from "@/lib/format";
import { colors, radius } from "@/theme";

/** The first thing a new customer sees. */
export function Opened({ number, onEnter }: { number: string; onEnter: () => Promise<void> }) {
  const insets = useSafeAreaInsets();
  const [copied, setCopied] = useState(false);
  const { busy, error, run } = useAction();
  return (
    <View style={{ flex: 1, backgroundColor: colors.brand, overflow: "hidden", justifyContent: "flex-end", gap: 12, paddingHorizontal: 24, paddingBottom: Math.max(insets.bottom, 24) }}>
      <StatusBar style="light" />
      <Leaves height={460} accent style={{ top: 0, right: -40 }} />
      <T size="h1" weight="bold" color="surface" role="heading">{"Tài khoản\nđã sẵn sàng"}</T>
      <T size="body" color="onBrandMuted">Bạn có thể nhận và chuyển tiền ngay bây giờ.</T>
      <View style={{ flexDirection: "row", alignItems: "center", backgroundColor: colors.surface, borderRadius: radius.lg, padding: 16, marginVertical: 12 }}>
        <View style={{ flex: 1 }}><T size="caption" color="ink3">Số tài khoản trùng số điện thoại</T><T size="h2" weight="semibold">{phone(number)}</T></View>
        <IconButton Icon={copied ? Check : Copy} label="Chép số tài khoản" onPress={() => { void Clipboard.setStringAsync(number); setCopied(true); }} />
      </View>
      <Problem error={error} />
      <Button variant="accent" busy={busy} onPress={() => run(onEnter)}>Vào trang chủ</Button>
    </View>
  );
}
