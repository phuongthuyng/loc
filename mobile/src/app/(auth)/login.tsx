import { useRouter } from "expo-router";
import { useState } from "react";
import { Button, TextButton } from "@/components/button";
import { NumberPad } from "@/components/number-pad";
import { PinEntry } from "@/components/pin";
import { Screen } from "@/components/screen";
import { PhoneDisplay } from "@/components/phone-display";
import { isPhone, phone } from "@/lib/format";
import { useSession } from "@/lib/session";

export default function Login() {
  const { login } = useSession();
  const router = useRouter();
  const [number, setNumber] = useState("");
  const [ready, setReady] = useState(false);
  if (ready) {
    return (
      <Screen tone="surface" title="Đăng nhập" onBack={() => setReady(false)}>
        <PinEntry title="Nhập mã PIN" text={`Tài khoản ${phone(number)}`} onPin={(pin) => login(number, pin)}>
          <TextButton onPress={() => router.push("/forgot-pin")}>Quên mã PIN?</TextButton>
        </PinEntry>
      </Screen>
    );
  }
  return (
    <Screen tone="surface" title="Đăng nhập" footer={
      <>
        <Button disabled={!isPhone(number)} onPress={() => setReady(true)}>Tiếp tục</Button>
        <NumberPad onKey={(key) => setNumber((now) => (now + key).slice(0, 10))} onDelete={() => setNumber((now) => now.slice(0, -1))} />
      </>
    }>
      <PhoneDisplay number={number} />
    </Screen>
  );
}
