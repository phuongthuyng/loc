import { useState } from "react";
import { PinEntry } from "@/components/pin";
import { Screen, useBack } from "@/components/screen";
import { Card, Notice, Pending } from "@/components/ui";
import { useCard } from "@/hooks/use-card";
import { bank, reloadAll } from "@/lib/api";

export default function CardPin() {
  const back = useBack();
  const { card, error, retry } = useCard();
  const [step, setStep] = useState<"new" | "again" | "account">("new");
  const [cardPin, setCardPin] = useState("");
  const [differs, setDiffers] = useState(false);
  if (!card) return <Screen title="PIN thẻ"><Card><Pending error={error} retry={retry} /></Card></Screen>;
  const title = card.hasPin ? "Đổi PIN thẻ" : "Đặt PIN thẻ";
  if (step === "new") {
    return (
      <Screen key="new" tone="surface" title={title}>
        <PinEntry title="PIN thẻ mới" text="6 số, nên khác mã PIN của tài khoản" onPin={async (pin) => { setCardPin(pin); setDiffers(false); setStep("again"); }}>
          {differs && <Notice tone="negative">Hai mã PIN chưa giống nhau. Đặt lại nhé.</Notice>}
        </PinEntry>
      </Screen>
    );
  }
  if (step === "again") {
    return (
      <Screen key="again" tone="surface" title={title} onBack={() => setStep("new")}>
        <PinEntry title="Nhập lại PIN thẻ" onPin={async (pin) => { setDiffers(pin !== cardPin); setStep(pin === cardPin ? "account" : "new"); }} />
      </Screen>
    );
  }
  return (
    <Screen key="account" tone="surface" title={title} onBack={() => setStep("new")}>
      <PinEntry title="Mã PIN tài khoản" text="Để xác nhận đúng là bạn" onPin={async (pin) => {
        await bank(`/cards/${card.id}/pin`, { method: "PUT", body: { pin, cardPin } });
        await reloadAll();
        back();
      }} />
    </Screen>
  );
}
