import { Pressable, View } from "react-native";
import { colors, radius } from "@/theme";
import { Ticket } from "./icons";
import { T } from "./text";

/** The voucher that will be used, or could be. */
export const VoucherBar = ({ children, action, onPress }: { children: string; action: string; onPress: () => void }) => (
  <Pressable role="button" aria-label={`${children}. ${action}`} onPress={onPress} style={{ flexDirection: "row", alignItems: "center", gap: 12, padding: 14, borderRadius: radius.md, backgroundColor: colors.accentSoft }}>
    <Ticket size={20} color={colors.onAccent} />
    <View style={{ flex: 1 }}><T weight="medium" color="onAccent">{children}</T></View>
    <T weight="semibold" color="onAccent">{action}</T>
  </Pressable>
);
