import { StyleSheet, View } from "react-native";
import { cardNumber } from "@/lib/format";
import type { Card, CardSecrets } from "@/lib/types";
import { colors, radius } from "@/theme";
import { Leaves, Mark } from "./brand";
import { T } from "./text";

export const CardFace = ({ card, secrets }: { card?: Card; secrets?: CardSecrets | null }) => (
  <View style={[styles.card, card?.status === "FROZEN" && { opacity: 0.6 }]}>
    <Leaves height={270} style={{ top: -16, right: -44 }} />
    <View style={styles.line}>
      <View style={{ flexDirection: "row", alignItems: "center", gap: 6 }}><Mark size={28} onBrand /><T size="h3" weight="bold" color="surface">Lộc</T></View>
      <T size="caption" color="onBrandMuted">Ghi nợ</T>
    </View>
    <View style={{ gap: 6 }}>
      <T size="body" weight="semibold" color="surface" aria-label="Số thẻ" style={{ letterSpacing: 1 }}>{secrets ? cardNumber(secrets.number) : `•••• •••• •••• ${card?.last4 ?? "••••"}`}</T>
      <View style={{ flexDirection: "row", gap: 20 }}>
        <T size="caption" color="onBrandMuted" numberOfLines={1} style={{ flexShrink: 1 }}>{card?.holderName ?? "TÊN CỦA BẠN"}</T>
        {card && <T size="caption" color="onBrandMuted">{card.expiry}</T>}
        {secrets && <T size="caption" weight="semibold" color="accent">CVV {secrets.securityCode}</T>}
      </View>
    </View>
  </View>
);

const styles = StyleSheet.create({
  card: { width: "100%", maxWidth: 380, alignSelf: "center", aspectRatio: 1.6, padding: 22, justifyContent: "space-between", overflow: "hidden", borderRadius: radius.xl, backgroundColor: colors.brand },
  line: { flexDirection: "row", justifyContent: "space-between", alignItems: "flex-start" },
});
