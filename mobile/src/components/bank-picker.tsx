import { Pressable, ScrollView, View } from "react-native";
import { BANKS } from "@/lib/labels";
import { colors, radius } from "@/theme";
import { T } from "./text";

/** @param without a bank that makes no sense here, such as Lộc itself when linking another one */
export const BankPicker = ({ value, onChange, without, label = "Ngân hàng" }: { value: string; onChange: (code: string) => void; without?: string; label?: string }) => (
  <View style={{ gap: 6 }}>
    <T weight="semibold">{label}</T>
    <ScrollView horizontal showsHorizontalScrollIndicator={false} role="radiogroup" aria-label={label} contentContainerStyle={{ gap: 8 }}>
      {Object.entries(BANKS).filter(([code]) => code !== without).map(([code, name]) => (
        <Pressable key={code} role="radio" aria-label={name} aria-checked={value === code} onPress={() => onChange(code)}
          style={{ minHeight: 44, paddingHorizontal: 16, justifyContent: "center", borderRadius: radius.md, borderWidth: 1, borderColor: value === code ? colors.brand : colors.line, backgroundColor: value === code ? colors.brandSoft : colors.surface }}>
          <T weight="medium" color={value === code ? "brand" : "ink2"}>{name}</T>
        </Pressable>
      ))}
    </ScrollView>
  </View>
);
