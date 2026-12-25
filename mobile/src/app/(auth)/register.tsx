import { useState } from "react";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { NumberPad } from "@/components/number-pad";
import { PhoneDisplay } from "@/components/phone-display";
import { PinEntry } from "@/components/pin";
import { Screen, useBack } from "@/components/screen";
import { T } from "@/components/text";
import { Notice } from "@/components/ui";
import { ApiError } from "@/lib/client";
import { isPhone } from "@/lib/format";
import { useSession } from "@/lib/session";

type Step = "phone" | "name" | "pin" | "again";
const BEFORE: Record<Step, Step | null> = { phone: null, name: "phone", pin: "name", again: "pin" };

export default function Register() {
  const { register } = useSession();
  const leave = useBack();
  const [step, setStep] = useState<Step>("phone");
  const [number, setNumber] = useState("");
  const [name, setName] = useState("");
  const [pin, setPin] = useState("");
  const [problem, setProblem] = useState("");
  const before = BEFORE[step];
  const back = () => { setProblem(""); if (before) setStep(before); else leave(); };

  if (step === "phone") {
    return (
      <Screen tone="surface" title="Mở tài khoản" onBack={back} footer={
        <>
          <Button disabled={!isPhone(number)} onPress={() => { setProblem(""); setStep("name"); }}>Tiếp tục</Button>
          <NumberPad onKey={(key) => setNumber((now) => (now + key).slice(0, 10))} onDelete={() => setNumber((now) => now.slice(0, -1))} />
        </>
      }>
        <PhoneDisplay number={number} />
        {!!problem && <Notice tone="negative">{problem}</Notice>}
      </Screen>
    );
  }
  if (step === "name") {
    return (
      <Screen tone="surface" title="Mở tài khoản" onBack={back} footer={<Button disabled={name.trim().split(/\s+/).length < 2} onPress={() => setStep("pin")}>Tiếp tục</Button>}>
        <T size="h2" weight="semibold" role="heading">Họ và tên của bạn</T>
        <Field label="Họ và tên" autoFocus autoCapitalize="words" autoComplete="name" autoCorrect={false} maxLength={100} value={name} onChangeText={setName} placeholder="Trần Thu Hà" hint="Người chuyển tiền cho bạn sẽ thấy tên này." />
      </Screen>
    );
  }
  if (step === "pin") {
    return (
      <Screen key="pin" tone="surface" title="Mở tài khoản" onBack={back}>
        <PinEntry title="Đặt mã PIN" text="6 số, dùng để đăng nhập và chuyển tiền" onPin={async (typed) => { setPin(typed); setProblem(""); setStep("again"); }}>
          <Notice tone={problem ? "negative" : "warning"}>{problem || "Đừng dùng mã PIN bạn đang dùng ở nơi khác. Đây không phải ngân hàng thật."}</Notice>
        </PinEntry>
      </Screen>
    );
  }
  return (
    <Screen key="again" tone="surface" title="Mở tài khoản" onBack={back}>
      <PinEntry title="Nhập lại mã PIN" text="Để chắc là bạn nhớ đúng" onPin={async (typed) => {
        if (typed !== pin) {
          setProblem("Hai mã PIN chưa giống nhau. Đặt lại nhé.");
          setStep("pin");
          return;
        }
        try {
          await register(number, name.trim().replace(/\s+/g, " "), pin);
        } catch (error) {
          if (!(error instanceof ApiError && error.code === "phone_taken")) throw error;
          setProblem("Số điện thoại này đã có tài khoản.");
          setStep("phone");
        }
      }} />
    </Screen>
  );
}
