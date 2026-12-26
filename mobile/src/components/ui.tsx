import type { ReactNode } from "react";
import { Pressable, StyleSheet, Switch as NativeSwitch, View, type StyleProp, type ViewStyle } from "react-native";
import { errorText } from "@/lib/errors";
import { initials } from "@/lib/format";
import type { Tone } from "@/lib/labels";
import { colors, radius, type Color } from "@/theme";
import { Button, tap } from "./button";
import { ChevronRight, CircleHelp, TriangleAlert, type LucideIcon } from "./icons";
import { T } from "./text";

export const Card = ({ children, title, action, style }: { children: ReactNode; title?: string; action?: ReactNode; style?: StyleProp<ViewStyle> }) => (
  <View style={[styles.card, !title && !style && styles.list, style]}>
    {title && (
      <View style={styles.cardHead}>
        <T size="body" weight="semibold" role="heading" style={{ flex: 1 }}>{title}</T>
        {action}
      </View>
    )}
    {children}
  </View>
);

export type TileTone = "neutral" | "brand" | "accent" | "warning" | "negative" | "positive";

const TILES: Record<TileTone, [Color, Color]> = {
  neutral: ["subtle", "ink"], brand: ["brandSoft", "brand"], accent: ["accent", "onAccent"],
  warning: ["warningSoft", "warning"], negative: ["negativeSoft", "negative"], positive: ["positiveSoft", "positive"],
};

export const Tile = ({ Icon, tone = "neutral", size = 44, round }: { Icon: LucideIcon; tone?: TileTone; size?: number; round?: boolean }) => (
  <View style={[styles.centered, { width: size, height: size, borderRadius: round ? size / 2 : radius.md, backgroundColor: colors[TILES[tone][0]] }]}>
    <Icon size={Math.round(size * 0.48)} color={colors[TILES[tone][1]]} strokeWidth={1.8} />
  </View>
);

export const Avatar = ({ name, tone = "brand", size = 44 }: { name: string; tone?: "neutral" | "brand" | "accent"; size?: number }) => (
  <View style={[styles.centered, { width: size, height: size, borderRadius: size / 2, backgroundColor: colors[TILES[tone][0]] }]}>
    <T size={size > 60 ? "h2" : "small"} weight="semibold" color={TILES[tone][1]}>{initials(name)}</T>
  </View>
);

type RowProps = {
  title: string;
  text?: string;
  textColor?: Color;
  left?: ReactNode;
  right?: ReactNode;
  onPress?: () => void;
  chevron?: boolean;
};

export function Row({ title, text, textColor = "ink3", left, right, onPress, chevron = !!onPress && !right }: RowProps) {
  const content = (
    <>
      {left}
      <View style={{ flex: 1 }}>
        <T weight="semibold">{title}</T>
        {!!text && <T size="caption" color={textColor}>{text}</T>}
      </View>
      {typeof right === "string" ? <T weight="semibold">{right}</T> : right}
      {chevron && <ChevronRight size={20} color={colors.ink3} />}
    </>
  );
  if (!onPress) return <View style={styles.row}>{content}</View>;
  return <Pressable role="button" onPress={onPress} style={({ pressed }) => [styles.row, pressed && { opacity: 0.6 }]}>{content}</Pressable>;
}

export const Switch = ({ label, value, onChange, disabled }: { label: string; value: boolean; onChange: (on: boolean) => void; disabled?: boolean }) => (
  <NativeSwitch
    aria-label={label} value={value} disabled={disabled} onValueChange={(on) => { tap(); onChange(on); }}
    trackColor={{ true: colors.brand, false: "#9aa1b1" }} thumbColor={colors.surface} ios_backgroundColor="#9aa1b1" {...webSwitch}
  />
);
const webSwitch = { activeThumbColor: colors.surface };

export type Fact = [label: string, value: ReactNode, color?: Color] | false;

export const Facts = ({ items }: { items: Fact[] }) => (
  <View>
    {items.filter((item) => item !== false).map(([label, value, color], i) => (
      <View key={label} style={[styles.fact, i > 0 && styles.divided]}>
        <T color="ink2" style={{ flexShrink: 0, maxWidth: "55%" }}>{label}</T>
        {typeof value === "string" ? <T weight="semibold" color={color} style={{ flex: 1, textAlign: "right" }}>{value}</T> : <View style={{ flex: 1, alignItems: "flex-end" }}>{value}</View>}
      </View>
    ))}
  </View>
);

const NOTICES = { info: ["brandSoft", "brand", CircleHelp], warning: ["warningSoft", "warning", TriangleAlert], negative: ["negativeSoft", "negative", TriangleAlert] } as const;

export function Notice({ children, tone = "info", Icon }: { children: ReactNode; tone?: keyof typeof NOTICES; Icon?: LucideIcon }) {
  const [background, color, Usual] = NOTICES[tone];
  const Shown = Icon ?? Usual;
  return (
    <View role={tone === "negative" ? "alert" : undefined} style={[styles.notice, { backgroundColor: colors[background] }]}>
      <Shown size={20} color={colors[color]} />
      <T color={color} style={{ flex: 1 }}>{children}</T>
    </View>
  );
}

export const Problem = ({ error }: { error: unknown }) => (error ? <Notice tone="negative">{errorText(error)}</Notice> : null);

const BADGES: Record<Tone, [Color, Color]> = {
  positive: ["positiveSoft", "positive"], warning: ["warningSoft", "warning"], negative: ["negativeSoft", "negative"], neutral: ["subtle", "ink2"],
};

export const Badge = ({ children, tone }: { children: string; tone: Tone }) => (
  <View style={[styles.badge, { backgroundColor: colors[BADGES[tone][0]] }]}><T size="caption" weight="medium" color={BADGES[tone][1]}>{children}</T></View>
);

export function Progress({ percent, color = "brand", label }: { percent: number; color?: Color; label: string }) {
  const value = Math.max(0, Math.min(100, percent));
  return (
    <View role="progressbar" aria-label={label} aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(value)} style={styles.track}>
      <View style={{ width: `${value}%`, height: 8, borderRadius: 4, backgroundColor: colors[color] }} />
    </View>
  );
}

export const Chips = <V extends string>({ options, value, onChange }: { options: readonly (readonly [V, string])[]; value: V; onChange: (value: V) => void }) => (
  <View role="radiogroup" style={styles.chips}>
    {options.map(([key, label]) => (
      <Pressable key={key} role="radio" aria-checked={key === value} aria-label={label} onPress={() => { tap(); onChange(key); }} style={[styles.chip, key === value && styles.chipOn]}>
        <T weight="medium" color={key === value ? "surface" : "ink2"}>{label}</T>
      </Pressable>
    ))}
  </View>
);

export const Choice = ({ Icon, title, text, checked, onPress }: { Icon: LucideIcon; title: string; text?: string; checked: boolean; onPress: () => void }) => (
  <Pressable role="radio" aria-checked={checked} aria-label={title} onPress={() => { tap(); onPress(); }} style={[styles.choice, checked && styles.choiceOn]}>
    <Tile Icon={Icon} />
    <View style={{ flex: 1 }}>
      <T weight="semibold">{title}</T>
      {text && <T size="caption" color="ink3">{text}</T>}
    </View>
    <View style={[styles.dot, checked && styles.dotOn]}>{checked && <View style={styles.dotCore} />}</View>
  </Pressable>
);

export const Loading = ({ rows = 3 }: { rows?: number }) => (
  <View aria-label="Đang tải" role="progressbar" style={{ gap: 12, paddingVertical: 8 }}>
    {Array.from({ length: rows }, (_, i) => <View key={i} style={{ height: 44, borderRadius: radius.md, backgroundColor: colors.subtle }} />)}
  </View>
);

type EmptyProps = { Icon: LucideIcon; tone?: TileTone; title: string; children?: string; action?: string; onAction?: () => void; busy?: boolean };

export const Empty = ({ Icon, tone = "brand", title, children, action, onAction, busy }: EmptyProps) => (
  <View style={{ alignItems: "center", gap: 6, paddingVertical: 24, paddingHorizontal: 12 }}>
    <View style={{ marginBottom: 10 }}><Tile Icon={Icon} tone={tone} size={64} round /></View>
    <T size="body" weight="semibold" center>{title}</T>
    {children && <T color="ink2" center>{children}</T>}
    {action && onAction && <View style={{ marginTop: 12 }}><Button small busy={busy} onPress={onAction}>{action}</Button></View>}
  </View>
);

/** What a list shows until its data is there. */
export function Pending({ error, retry, rows }: { error: unknown; retry: () => void; rows?: number }) {
  if (!error) return <Loading rows={rows} />;
  return <Empty Icon={TriangleAlert} tone="negative" title="Chưa tải được dữ liệu" action="Thử lại" onAction={retry}>{errorText(error)}</Empty>;
}

const styles = StyleSheet.create({
  card: { backgroundColor: colors.surface, borderRadius: radius.lg, padding: 16 },
  /** Rows and facts bring their own space above and below. */
  list: { paddingVertical: 6 },
  cardHead: { flexDirection: "row", alignItems: "center", gap: 12, marginBottom: 8 },
  centered: { alignItems: "center", justifyContent: "center" },
  row: { flexDirection: "row", alignItems: "center", gap: 12, minHeight: 44, paddingVertical: 10 },
  fact: { flexDirection: "row", gap: 16, paddingVertical: 13 },
  divided: { borderTopWidth: 1, borderTopColor: colors.subtle },
  notice: { flexDirection: "row", gap: 12, padding: 14, borderRadius: radius.md },
  badge: { borderRadius: radius.sm, paddingHorizontal: 8, paddingVertical: 3, alignSelf: "center" },
  track: { height: 8, borderRadius: 4, backgroundColor: colors.subtle, overflow: "hidden" },
  chips: { flexDirection: "row", flexWrap: "wrap", gap: 8 },
  chip: { minHeight: 40, paddingHorizontal: 16, justifyContent: "center", borderRadius: 20, backgroundColor: colors.surface, borderWidth: 1, borderColor: colors.line },
  chipOn: { backgroundColor: colors.brand, borderColor: colors.brand },
  choice: { flexDirection: "row", alignItems: "center", gap: 12, padding: 15, borderRadius: radius.lg, borderWidth: 1, borderColor: colors.line, backgroundColor: colors.surface },
  choiceOn: { borderColor: colors.brand, backgroundColor: colors.brandSoft },
  dot: { width: 22, height: 22, borderRadius: 11, borderWidth: 2, borderColor: colors.lineStrong, alignItems: "center", justifyContent: "center" },
  dotOn: { borderColor: colors.brand, backgroundColor: colors.brand },
  dotCore: { width: 8, height: 8, borderRadius: 4, backgroundColor: colors.surface },
});
