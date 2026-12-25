import { Pressable, StyleSheet, View } from "react-native";
import { colors } from "@/theme";
import { tap } from "./button";
import { Delete } from "./icons";
import { T } from "./text";

const KEYS = ["1", "2", "3", "4", "5", "6", "7", "8", "9"];

/** Our own keys, so that no other keyboard on the phone sees a PIN or an amount. */
export function NumberPad({ onKey, onDelete, zeros }: { onKey: (digits: string) => void; onDelete: () => void; zeros?: boolean }) {
  const key = (label: string) => (
    <Pressable key={label} role="button" aria-label={label} onPress={() => { tap(); onKey(label); }} style={({ pressed }) => [styles.key, pressed && styles.pressed]}>
      <T size="h2" weight="semibold">{label}</T>
    </Pressable>
  );
  return (
    <View style={styles.pad}>
      {KEYS.map(key)}
      {zeros ? key("000") : <View style={styles.key} />}
      {key("0")}
      <Pressable role="button" aria-label="Xoá" onPress={() => { tap(); onDelete(); }} style={({ pressed }) => [styles.key, pressed && styles.pressed]}>
        <Delete size={26} color={colors.ink} strokeWidth={1.8} />
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  pad: { flexDirection: "row", flexWrap: "wrap" },
  key: { width: "33.33%", height: 58, alignItems: "center", justifyContent: "center", borderRadius: 12 },
  pressed: { backgroundColor: colors.subtle },
});
