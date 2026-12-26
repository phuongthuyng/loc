import { CameraView, useCameraPermissions } from "expo-camera";
import { ImageManipulator, SaveFormat } from "expo-image-manipulator";
import { useIsFocused } from "expo-router";
import { useRef } from "react";
import { StyleSheet, View } from "react-native";
import Svg, { Path, Rect } from "react-native-svg";
import { useAction } from "@/hooks/use-action";
import { colors, radius } from "@/theme";
import { Button, TextButton } from "./button";
import { ScanFace, ScanLine } from "./icons";
import { Screen } from "./screen";
import { T } from "./text";
import { Problem } from "./ui";

type Props = {
  shape: "card" | "face";
  title: string;
  text: string;
  action: string;
  /** 1 or 2, of two steps. */
  step?: number;
  busy?: boolean;
  busyText?: string;
  error?: unknown;
  /** Reads the QR code of a card while the camera is open. */
  onCode?: (text: string) => void;
  /** Gets a small JPEG as Base64. */
  onPhoto: (photo: string) => void;
  sample: string;
  onSample: () => void;
  onBack: () => void;
};

const WIDTH = 900;

/** The camera with a frame of the shape of a card or a face. */
export function PhotoStep({ shape, title, text, action, step, busy, busyText, error, onCode, onPhoto, sample, onSample, onBack }: Props) {
  const camera = useRef<CameraView>(null);
  const isFocused = useIsFocused();
  const [permission, ask] = useCameraPermissions();
  const taking = useAction();
  const take = () => taking.run(async () => {
    const taken = await camera.current?.takePictureAsync({ quality: 0.8 });
    if (!taken) return;
    const small = await (await ImageManipulator.manipulate(taken.uri).resize({ width: Math.min(WIDTH, taken.width) }).renderAsync()).saveAsync({ base64: true, compress: 0.6, format: SaveFormat.JPEG });
    onPhoto(small.base64!);
  });
  const card = shape === "card";
  return (
    <Screen tone="brandStrong" title={step ? `Bước ${step} trên 2` : undefined} onBack={onBack} footer={
      <>
        {permission?.granted
          ? <Button variant={busy ? "soft" : "accent"} Icon={card ? ScanLine : ScanFace} busy={taking.busy || busy} onPress={take}>{action}</Button>
          : <Button variant="accent" disabled={permission?.canAskAgain === false} onPress={ask}>Cho phép dùng máy ảnh</Button>}
        <TextButton color="onBrandMuted" disabled={busy} onPress={onSample}>{sample}</TextButton>
      </>
    }>
      {step && <View style={styles.steps}>{[1, 2].map((n) => <View key={n} style={[styles.step, n <= step && { backgroundColor: colors.accent }]} />)}</View>}
      <T size="h2" weight="semibold" color="surface" role="heading" center>{title}</T>
      <T color="onBrandMuted" center>{text}</T>
      <View style={[styles.frame, card ? styles.card : styles.face]}>
        {permission?.granted && isFocused
          ? <CameraView ref={camera} style={StyleSheet.absoluteFill} facing={card ? "back" : "front"} barcodeScannerSettings={{ barcodeTypes: ["qr"] }} onBarcodeScanned={onCode && (({ data }) => onCode(data))} />
          : card ? <CardOutline /> : <ScanFace size={72} color={colors.onBrandMuted} strokeWidth={1.2} />}
      </View>
      {busy && busyText && <T weight="semibold" color="accent" center role="status">{busyText}</T>}
      {permission?.canAskAgain === false && !permission.granted && <T size="caption" color="onBrandMuted" center>Bật quyền máy ảnh cho Lộc trong phần cài đặt của điện thoại.</T>}
      <Problem error={error ?? taking.error} />
    </Screen>
  );
}

const CardOutline = () => (
  <Svg width="86%" height="80%" viewBox="0 0 280 170">
    <Path d="M18 8a18 18 0 1 0 0.1 0" fill={colors.onBrandMuted} />
    {[[54, 14, 120], [54, 30, 86], [92, 86, 130], [92, 106, 166], [92, 126, 96], [92, 146, 150]].map(([x, y, w]) => <Rect key={y} x={x} y={y} width={w} height={8} rx={4} fill={colors.onBrandMuted} />)}
    <Rect x={0} y={70} width={70} height={92} rx={8} fill={colors.onBrandMuted} />
  </Svg>
);

const styles = StyleSheet.create({
  steps: { flexDirection: "row", gap: 8, marginBottom: 16 },
  step: { flex: 1, height: 4, borderRadius: 2, backgroundColor: colors.brand },
  frame: { alignSelf: "center", marginVertical: 16, overflow: "hidden", borderWidth: 3, borderColor: colors.accent, backgroundColor: colors.brand, alignItems: "center", justifyContent: "center" },
  card: { width: "100%", aspectRatio: 1.586, borderRadius: radius.lg },
  face: { width: "78%", maxWidth: 300, aspectRatio: 0.8, borderRadius: 150 },
});
