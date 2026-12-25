import type { ReactNode } from "react";
import { Modal, Pressable, StyleSheet, View } from "react-native";
import { colors, radius } from "@/theme";
import { Button } from "./button";
import { T } from "./text";
import { Problem } from "./ui";

type Props = { title: string; children: ReactNode; action: string; busy: boolean; error: unknown; onConfirm: () => void; onClose: () => void };

/** For steps that cannot be undone but need no PIN. */
export const Confirm = ({ title, children, action, busy, error, onConfirm, onClose }: Props) => (
  <Modal transparent animationType="fade" onRequestClose={onClose}>
    <Pressable aria-label="Đóng" style={styles.behind} onPress={onClose} />
    <View role="dialog" aria-label={title} style={styles.sheet}>
      <T size="h3" weight="semibold" role="heading">{title}</T>
      <T color="ink2">{children}</T>
      <Problem error={error} />
      <Button variant="danger" busy={busy} onPress={onConfirm}>{action}</Button>
      <Button variant="outline" disabled={busy} onPress={onClose}>Để sau</Button>
    </View>
  </Modal>
);

const styles = StyleSheet.create({
  behind: { ...StyleSheet.absoluteFill, backgroundColor: "rgba(20, 24, 36, 0.5)" },
  sheet: { marginTop: "auto", padding: 24, paddingBottom: 40, gap: 12, backgroundColor: colors.surface, borderTopLeftRadius: radius.xl, borderTopRightRadius: radius.xl },
});
