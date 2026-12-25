import { useState, type ReactNode } from "react";
import { ActivityIndicator, Modal, ScrollView, StyleSheet, View } from "react-native";
import { SafeAreaProvider, useSafeAreaInsets } from "react-native-safe-area-context";
import { useAction } from "@/hooks/use-action";
import { ApiError } from "@/lib/client";
import { errorText } from "@/lib/errors";
import { colors } from "@/theme";
import { X } from "./icons";
import { NumberPad } from "./number-pad";
import { IconButton } from "./screen";
import { T } from "./text";

const LENGTH = 6;

type EntryProps = {
  title?: string;
  text?: string;
  /** Runs as soon as all digits are there. When it fails, the digits are cleared and the reason is shown. */
  onPin: (pin: string) => Promise<unknown>;
  children?: ReactNode;
};

export function PinEntry({ title, text, onPin, children }: EntryProps) {
  const [pin, setPin] = useState("");
  const { busy, error, run } = useAction();
  const wrong = !!error && !pin;
  const press = (digit: string) => {
    if (busy || pin.length >= LENGTH) return;
    const next = pin + digit;
    setPin(next);
    if (next.length < LENGTH) return;
    void run(async () => {
      try {
        await onPin(next);
      } finally {
        setPin("");
      }
    });
  };
  return (
    <View style={{ flex: 1, justifyContent: "space-between", gap: 24 }}>
      <View style={{ alignItems: "center", gap: 8 }}>
        {title && <T size="h2" weight="semibold" role="heading" center>{title}</T>}
        {text && <T color="ink2" center>{text}</T>}
        <View role="progressbar" aria-label="Mã PIN" aria-valuemin={0} aria-valuemax={LENGTH} aria-valuenow={pin.length} style={styles.dots}>
          {Array.from({ length: LENGTH }, (_, i) => (
            <View key={i} style={[styles.dot, i < pin.length && { backgroundColor: colors.brand }, wrong && { backgroundColor: colors.negative }]} />
          ))}
        </View>
        <View aria-live="polite" style={{ minHeight: 24, justifyContent: "center" }}>
          {busy ? <ActivityIndicator color={colors.brand} /> : wrong && <T color="negative" center role="alert">{errorText(error)}</T>}
        </View>
        {children}
      </View>
      <NumberPad onKey={press} onDelete={() => setPin((now) => (busy ? now : now.slice(0, -1)))} />
    </View>
  );
}

type SheetProps = { title?: string; text?: string; children?: ReactNode; onPin: (pin: string) => Promise<unknown>; onFail: (error: unknown) => void; onClose: () => void };

/** Asks for the PIN over the screen that needs it. The caller closes it after the PIN was accepted. */
export function PinSheet({ title = "Nhập mã PIN", onClose, onPin, onFail, ...props }: SheetProps) {
  return (
    <Modal animationType="slide" presentationStyle="fullScreen" onRequestClose={onClose}>
      <SafeAreaProvider>
        <Sheet onClose={onClose}>
          <PinEntry title={title} {...props} onPin={async (pin) => {
            try {
              await onPin(pin);
            } catch (error) {
              // Only a PIN can be corrected here. The screen below explains everything else.
              if (error instanceof ApiError && ["wrong_pin", "pin_locked"].includes(error.code)) throw error;
              onClose();
              onFail(error);
            }
          }} />
        </Sheet>
      </SafeAreaProvider>
    </Modal>
  );
}

function Sheet({ onClose, children }: { onClose: () => void; children: ReactNode }) {
  const insets = useSafeAreaInsets();
  return (
    <View role="dialog" style={{ flex: 1, backgroundColor: colors.surface, paddingTop: insets.top + 8, paddingBottom: Math.max(insets.bottom, 16) }}>
      <View style={{ alignItems: "flex-start", paddingHorizontal: 16 }}><IconButton Icon={X} label="Đóng" onPress={onClose} /></View>
      <ScrollView contentContainerStyle={{ flexGrow: 1, paddingHorizontal: 24, paddingTop: 24 }}>{children}</ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  dots: { flexDirection: "row", gap: 16, marginTop: 16, marginBottom: 8 },
  dot: { width: 14, height: 14, borderRadius: 7, backgroundColor: colors.line },
});
