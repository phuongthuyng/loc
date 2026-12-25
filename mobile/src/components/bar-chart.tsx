import { StyleSheet, View } from "react-native";
import { monthName } from "@/lib/format";
import { millions, toNumber, vnd } from "@/lib/money";
import type { Report } from "@/lib/types";
import { colors, radius } from "@/theme";
import { T } from "./text";

const HEIGHT = 84;

/** Spending of the last months in millions, with the month on the screen in the strong colour. */
export function SpendingChart({ history, month }: { history: Report["history"]; month: string }) {
  const highest = Math.max(1, ...history.map((h) => toNumber(h.spent)));
  return (
    <View style={styles.chart}>
      {history.map((h) => {
        const spent = toNumber(h.spent);
        const on = h.month === month;
        return (
          <View key={h.month} role="img" aria-label={`${monthName(h.month)}: ${vnd(spent)}`} style={styles.column}>
            <T size="caption" weight="medium" color={on ? "brand" : "ink3"} maxFontSizeMultiplier={1}>{millions(spent)}</T>
            <View style={[styles.bar, { height: Math.max(3, (spent / highest) * HEIGHT), backgroundColor: on ? colors.brand : "#dfe4f6" }]} />
            <T size="caption" color={on ? "ink" : "ink3"} maxFontSizeMultiplier={1}>T{Number(h.month.slice(5))}</T>
          </View>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  chart: { flexDirection: "row", alignItems: "flex-end", gap: 10, minHeight: HEIGHT + 44, marginTop: 12 },
  column: { flex: 1, alignItems: "center", gap: 6 },
  bar: { width: "100%", borderRadius: radius.sm },
});
