import type { ReactNode } from "react";
import { View } from "react-native";
import { Check, CircleHelp, Clock, RefreshCw, X } from "./icons";
import { T } from "./text";
import { Tile } from "./ui";

const KINDS = {
  success: [Check, "accent"], failed: [X, "negative"], waiting: [Clock, "warning"], unclear: [CircleHelp, "warning"], returned: [RefreshCw, "neutral"],
} as const;

export function ResultHead({ kind, title, amount, children }: { kind: keyof typeof KINDS; title: string; amount?: string; children?: ReactNode }) {
  const [Icon, tone] = KINDS[kind];
  return (
    <View role="status" aria-live="polite" style={{ alignItems: "center", gap: 8, paddingTop: 24, paddingBottom: 12 }}>
      <View style={{ marginBottom: 8 }}><Tile Icon={Icon} tone={tone} size={80} round /></View>
      <T size="h2" weight="semibold" role="heading" center>{title}</T>
      {amount && <T size="amount" weight="bold" adjustsFontSizeToFit numberOfLines={1}>{amount}</T>}
      {children && <T color="ink2" center>{children}</T>}
    </View>
  );
}
