import { View } from "react-native";
import { isPhone, phone } from "@/lib/format";
import { T } from "./text";

export const PhoneDisplay = ({ number, text = "Đây cũng là số tài khoản Lộc" }: { number: string; text?: string }) => (
  <View style={{ alignItems: "center", gap: 8, paddingTop: 32 }}>
    <T size="h2" weight="semibold" role="heading" center>Số điện thoại của bạn</T>
    <T color="ink2" center>{text}</T>
    <T size="h1" weight="bold" color={number ? "ink" : "lineStrong"} aria-label="Số điện thoại" style={{ marginTop: 24 }}>{number ? phone(number) : "0912 345 678"}</T>
    {number.length === 10 && !isPhone(number) && <T color="negative" center>Số di động bắt đầu bằng 03, 05, 07, 08 hoặc 09.</T>}
  </View>
);
