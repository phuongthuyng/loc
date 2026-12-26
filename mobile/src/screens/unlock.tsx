import { useRouter } from "expo-router";
import { useCallback, useEffect } from "react";
import { View } from "react-native";
import { Notice, Avatar, Problem } from "@/components/ui";
import { TextButton } from "@/components/button";
import { PinEntry } from "@/components/pin";
import { Screen } from "@/components/screen";
import { useAction } from "@/hooks/use-action";
import { givenName, phone } from "@/lib/format";
import { useSession, type Customer } from "@/lib/session";

const REASONS = {
  idle: "Bạn không dùng app trong 5 phút nên Lộc tự khoá. Lệnh đang nhập dở chưa được gửi đi.",
  ended: "Phiên đăng nhập đã hết. Đăng nhập lại để tiếp tục.",
};

export function Unlock({ customer, reason }: { customer: Customer; reason?: keyof typeof REASONS }) {
  const { login, unlock, signOut, biometrics } = useSession();
  const router = useRouter();
  const { error, run } = useAction();
  const useSensor = useCallback(() => run(unlock), [run, unlock]);
  // Asks once when the screen opens. After a refusal the customer decides between the button and the PIN.
  useEffect(() => {
    if (biometrics) void useSensor();
  }, []);
  return (
    <Screen tone="surface" onBack={null}>
      {reason && <Notice tone={reason === "ended" ? "warning" : "info"}>{REASONS[reason]}</Notice>}
      <View style={{ alignItems: "center", marginBottom: 4 }}><Avatar name={customer.name} tone="accent" size={72} /></View>
      <PinEntry title={`Chào ${givenName(customer.name)}`} text={`Nhập mã PIN của ${phone(customer.phone)}`} onPin={(pin) => login(customer.phone, pin)}>
        <View style={{ gap: 12, alignItems: "center" }}>
          <Problem error={error} />
          {biometrics && <TextButton onPress={useSensor}>Dùng khuôn mặt hoặc vân tay</TextButton>}
          <TextButton onPress={() => router.push("/forgot-pin")}>Quên mã PIN?</TextButton>
          <TextButton color="ink2" onPress={signOut}>Dùng tài khoản khác</TextButton>
        </View>
      </PinEntry>
    </Screen>
  );
}
