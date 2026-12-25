import { Text, type TextProps } from "react-native";
import { colors, fonts, type Color } from "@/theme";

const sizes = { caption: [12, 18], small: [14, 21], body: [16, 24], h3: [18, 26], h2: [24, 34], h1: [30, 40], amount: [40, 52] } as const;

type Props = TextProps & { size?: keyof typeof sizes; weight?: keyof typeof fonts; color?: Color; center?: boolean };

export function T({ size = "small", weight = "regular", color = "ink", center, style, ...props }: Props) {
  const [fontSize, lineHeight] = sizes[size];
  return (
    <Text
      // Large amounts fill the width already, so they grow less with the font size of the phone.
      maxFontSizeMultiplier={size === "amount" || size === "h1" ? 1.1 : 1.4}
      {...props}
      style={[{ fontFamily: fonts[weight], fontSize, lineHeight, color: colors[color], fontVariant: ["tabular-nums"] }, center && { textAlign: "center" }, style]}
    />
  );
}
