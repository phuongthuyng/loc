import { useRouter } from "expo-router";
import { StatusBar } from "expo-status-bar";
import { View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Leaves, Mark } from "@/components/brand";
import { Button } from "@/components/button";
import { T } from "@/components/text";
import { colors } from "@/theme";

export function Welcome() {
  const router = useRouter();
  const insets = useSafeAreaInsets();
  return (
    <View style={{ flex: 1, backgroundColor: colors.brand, overflow: "hidden", paddingTop: insets.top + 24, paddingBottom: Math.max(insets.bottom, 24), paddingHorizontal: 24, justifyContent: "space-between" }}>
      <StatusBar style="light" />
      <Leaves height={430} accent style={{ top: "12%", right: -70 }} />
      <View style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
        <Mark size={36} onBrand /><T size="h2" weight="bold" color="surface">Lộc</T>
      </View>
      <View style={{ gap: 12 }}>
        <T size="h1" weight="bold" color="surface" role="heading">{"Tiền vào nhẹ,\ntiền ra rõ."}</T>
        <T size="body" color="onBrandMuted" style={{ marginBottom: 12 }}>Chuyển tiền, để dành và theo dõi chi tiêu trong một app.</T>
        <Button variant="accent" onPress={() => router.push("/register")}>Mở tài khoản</Button>
        <Button variant="soft" onPress={() => router.push("/login")}>Đăng nhập</Button>
        <T size="caption" color="onBrandMuted" center>Sản phẩm portfolio, không phải ngân hàng thật.</T>
      </View>
    </View>
  );
}
