import { create } from "qrcode";
import { useMemo } from "react";
import { View } from "react-native";
import Svg, { Path } from "react-native-svg";
import { colors, radius } from "@/theme";
import { Mark } from "./brand";

/** The highest error correction keeps the code readable with the logo over its middle. */
export function Qr({ content, size, label }: { content: string; size: number; label: string }) {
  const { path, width } = useMemo(() => {
    const { modules } = create(content, { errorCorrectionLevel: "H" });
    let path = "";
    for (let y = 0; y < modules.size; y++) for (let x = 0; x < modules.size; x++) if (modules.get(y, x)) path += `M${x} ${y}h1v1h-1z`;
    return { path, width: modules.size };
  }, [content]);
  return (
    <View role="img" aria-label={label} style={{ width: size, height: size, alignItems: "center", justifyContent: "center" }}>
      <Svg width={size} height={size} viewBox={`0 0 ${width} ${width}`} style={{ position: "absolute" }}><Path d={path} fill={colors.ink} /></Svg>
      <View style={{ backgroundColor: colors.surface, borderRadius: radius.sm, padding: 4 }}><Mark size={size * 0.15} /></View>
    </View>
  );
}
