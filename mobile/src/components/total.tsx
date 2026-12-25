import type { ReactNode } from "react";
import { View } from "react-native";
import { colors, radius } from "@/theme";
import { T } from "./text";

/** The coloured card with the most important number of a screen. */
export const Total = ({ label, value, tone = "brand", children }: { label: string; value: string; tone?: "brand" | "accent"; children?: ReactNode }) => (
  <View style={{ backgroundColor: colors[tone], borderRadius: radius.lg, padding: 20, gap: 2 }}>
    <T color={tone === "brand" ? "onBrandMuted" : "onAccent"}>{label}</T>
    <T size="h1" weight="bold" color={tone === "brand" ? "surface" : "onAccent"} adjustsFontSizeToFit numberOfLines={1}>{value}</T>
    {children}
  </View>
);
