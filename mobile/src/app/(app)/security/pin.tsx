import { useState } from "react";
import { Button } from "@/components/button";
import { PinEntry } from "@/components/pin";
import { ResultHead } from "@/components/result";
import { Screen, useBack } from "@/components/screen";
import { Notice } from "@/components/ui";
import { ApiError, bank, reloadAll } from "@/lib/api";
import { errorText } from "@/lib/errors";

const TITLE = "Đổi mã PIN";

export default function ChangePin() {
  const back = useBack();
  const [step, setStep] = useState<"old" | "new" | "again" | "done">("old");
  const [pin, setPin] = useState("");
  const [newPin, setNewPin] = useState("");
  const [problem, setProblem] = useState("");
  const restart = (to: "old" | "new", why: string) => { setProblem(why); setStep(to); };
  if (step === "done") {
    return <Screen tone="surface" title={TITLE} onBack={null} footer={<Button onPress={back}>Xong</Button>}><ResultHead kind="success" title="Đã đổi mã PIN">Các thiết bị khác đã bị đăng xuất. Từ giờ dùng mã PIN mới để đăng nhập và chuyển tiền.</ResultHead></Screen>;
  }
  const notice = !!problem && <Notice tone="negative">{problem}</Notice>;
  if (step === "old") {
    return <Screen key="old" tone="surface" title={TITLE}><PinEntry title="Nhập mã PIN hiện tại" onPin={async (typed) => { setPin(typed); setProblem(""); setStep("new"); }}>{notice}</PinEntry></Screen>;
  }
  if (step === "new") {
    return <Screen key="new" tone="surface" title={TITLE} onBack={() => setStep("old")}><PinEntry title="Mã PIN mới" text="6 số, khác mã đang dùng" onPin={async (typed) => { setNewPin(typed); setProblem(""); setStep("again"); }}>{notice}</PinEntry></Screen>;
  }
  return (
    <Screen key="again" tone="surface" title={TITLE} onBack={() => setStep("new")}>
      <PinEntry title="Nhập lại mã PIN mới" onPin={async (typed) => {
        if (typed !== newPin) return restart("new", "Hai mã PIN chưa giống nhau. Đặt lại nhé.");
        try {
          await bank("/security/pin", { method: "PUT", body: { pin, newPin } });
        } catch (error) {
          if (error instanceof ApiError && error.code === "pin_unchanged") return restart("new", errorText(error));
          if (error instanceof ApiError && ["wrong_pin", "pin_locked"].includes(error.code)) return restart("old", errorText(error));
          throw error;
        }
        setStep("done");
        void reloadAll();
      }} />
    </Screen>
  );
}
