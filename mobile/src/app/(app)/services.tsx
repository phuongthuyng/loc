import { useRouter, type Href } from "expo-router";
import { Pressable, View } from "react-native";
import { ArrowDownLeft, ArrowUpRight, Calendar, ChartPie, CreditCard, Landmark, QrCode, ReceiptText, Smartphone, Sprout, Ticket, Users, Wallet, type LucideIcon } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Tile } from "@/components/ui";

const GROUPS: [title: string, services: [LucideIcon, label: string, to: Href][]][] = [
  ["Chuyển và nhận", [[ArrowUpRight, "Chuyển tiền", "/transfer"], [ArrowDownLeft, "Nhận tiền", "/receive"]]],
  ["Thanh toán", [[QrCode, "Quét QR", "/scan"], [ReceiptText, "Hoá đơn", "/bills"], [Smartphone, "Nạp ĐT", "/phone-top-up"], [Ticket, "Ưu đãi", "/offers"], [Calendar, "Trả sau", "/pay-later"]]],
  ["Tài khoản và tiết kiệm", [[CreditCard, "Thẻ", "/cards"], [Landmark, "Tiết kiệm", "/savings"], [Sprout, "Hũ Lộc", "/jars"], [Wallet, "Ví Lộc", "/wallet"]]],
  ["Quản lý tiền", [[ChartPie, "Chi tiêu", "/spending"], [Users, "Chia tiền", "/groups"]]],
];

export default function Services() {
  const router = useRouter();
  return (
    <Screen title="Tất cả dịch vụ">
      {GROUPS.map(([title, services]) => (
        <Card key={title} title={title}>
          <View style={{ flexDirection: "row", flexWrap: "wrap", rowGap: 16 }}>
            {services.map(([Icon, label, to]) => (
              <Pressable key={label} role="button" aria-label={label} onPress={() => router.navigate(to)} style={({ pressed }) => [{ width: "25%", alignItems: "center", gap: 6 }, pressed && { opacity: 0.6 }]}>
                <Tile Icon={Icon} tone="brand" /><T size="caption" weight="medium" center>{label}</T>
              </Pressable>
            ))}
          </View>
        </Card>
      ))}
    </Screen>
  );
}
