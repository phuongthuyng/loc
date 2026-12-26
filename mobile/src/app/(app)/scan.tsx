import { Camera, CameraView, useCameraPermissions } from "expo-camera";
import * as Clipboard from "expo-clipboard";
import * as ImagePicker from "expo-image-picker";
import { useIsFocused, useRouter } from "expo-router";
import { useCallback, useRef, useState } from "react";
import { StyleSheet, View } from "react-native";
import { Button } from "@/components/button";
import { Camera as CameraIcon, Copy, Image, QrCode } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Notice } from "@/components/ui";
import { readCode } from "@/lib/vietqr";
import { colors, radius } from "@/theme";

const PROBLEMS = { unreadable: "Đây không phải mã chuyển tiền hoặc thanh toán.", "unknown-bank": "Lộc chưa chuyển được tới ngân hàng này." };

export default function Scan() {
  const router = useRouter();
  const isFocused = useIsFocused();
  const [permission, ask] = useCameraPermissions();
  const [problem, setProblem] = useState("");
  /** The camera reports the same code many times a second. */
  const last = useRef("");

  const open = useCallback((text: string) => {
    if (last.current === text) return;
    last.current = text;
    const code = readCode(text);
    if (code.kind === "payment") router.replace(`/pay/${code.id}`);
    else if (code.kind === "group") router.replace(`/groups/join/${code.code}`);
    else if (code.kind === "sign-in") router.replace(`/approve/sign-in/${code.id}`);
    else if (code.kind === "transfer") router.replace({ pathname: "/transfer", params: { bank: code.bank, accountNo: code.accountNo, amount: code.amount ? String(code.amount) : "", note: code.note } });
    else setProblem(PROBLEMS[code.kind]);
  }, [router]);

  const pickImage = async () => {
    const picked = await ImagePicker.launchImageLibraryAsync({ mediaTypes: ["images"] });
    const uri = picked.assets?.[0]?.uri;
    if (!uri) return;
    last.current = "";
    const [found] = await Camera.scanFromURLAsync(uri, ["qr"]).catch(() => []);
    if (found) open(found.data);
    else setProblem("Không thấy mã QR trong ảnh này.");
  };

  return (
    <Screen tone="brand" title="Quét mã QR" footer={
      <>
        <Button variant="soft" Icon={Image} onPress={pickImage}>Chọn ảnh có mã QR</Button>
        <Button variant="soft" Icon={Copy} onPress={async () => { last.current = ""; open(await Clipboard.getStringAsync()); }}>Dán link thanh toán</Button>
        <Button variant="accent" Icon={QrCode} onPress={() => router.replace("/receive")}>Mã nhận tiền của tôi</Button>
      </>
    }>
      <View style={styles.frame}>
        {permission?.granted ? isFocused && (
          <CameraView style={StyleSheet.absoluteFill} facing="back" barcodeScannerSettings={{ barcodeTypes: ["qr"] }} onBarcodeScanned={({ data }) => open(data)} />
        ) : (
          <View style={{ alignItems: "center", gap: 16, padding: 24 }}>
            <CameraIcon size={40} color={colors.onBrandMuted} strokeWidth={1.6} />
            <T color="surface" center>Lộc cần máy ảnh để đọc mã. Ảnh không được lưu lại hay gửi đi.</T>
            {permission?.canAskAgain !== false ? <Button small variant="accent" onPress={ask}>Cho phép dùng máy ảnh</Button> : <T size="caption" color="onBrandMuted" center>Bật quyền máy ảnh cho Lộc trong phần cài đặt của điện thoại.</T>}
          </View>
        )}
        {CORNERS.map((corner, i) => <View key={i} pointerEvents="none" style={[styles.corner, corner]} />)}
      </View>
      {problem ? <Notice tone="negative">{problem}</Notice> : <T color="onBrandMuted" center>Mã VietQR hoặc mã thanh toán ở cửa hàng dùng Lộc</T>}
    </Screen>
  );
}

const WIDTH = 4;
const CORNERS = [
  { top: 0, left: 0, borderTopWidth: WIDTH, borderLeftWidth: WIDTH, borderTopLeftRadius: radius.xl }, { top: 0, right: 0, borderTopWidth: WIDTH, borderRightWidth: WIDTH, borderTopRightRadius: radius.xl },
  { bottom: 0, left: 0, borderBottomWidth: WIDTH, borderLeftWidth: WIDTH, borderBottomLeftRadius: radius.xl }, { bottom: 0, right: 0, borderBottomWidth: WIDTH, borderRightWidth: WIDTH, borderBottomRightRadius: radius.xl },
];

const styles = StyleSheet.create({
  frame: { width: "100%", maxWidth: 320, aspectRatio: 1, alignSelf: "center", marginVertical: 12, borderRadius: radius.xl, overflow: "hidden", backgroundColor: colors.brandStrong, justifyContent: "center" },
  corner: { position: "absolute", width: 48, height: 48, borderColor: colors.accent },
});
