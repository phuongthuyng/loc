import { useRouter } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { CodeEntry } from "@/components/code-entry";
import { NumberPad } from "@/components/number-pad";
import { PhoneDisplay } from "@/components/phone-display";
import { PinEntry } from "@/components/pin";
import { Screen, useBack } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Facts, Notice } from "@/components/ui";
import { ApiError } from "@/lib/client";
import { errorText } from "@/lib/errors";
import { date, isPhone } from "@/lib/format";
import { CHECK_REASON } from "@/lib/labels";
import { client, useSession } from "@/lib/session";
import type { IdentityCheck } from "@/lib/types";
import { CardAndFace, Retake } from "@/screens/card-and-face";
import { CheckInReview } from "@/screens/check-in-review";
import { Opened } from "@/screens/opened";
import { Check } from "@/components/icons";
import { colors } from "@/theme";

const TITLE = "Mở tài khoản";

export default function Register() {
  const { register, enter } = useSession();
  const router = useRouter();
  const leave = useBack();
  const [step, setStep] = useState<"phone" | "code" | "photos" | "check" | "pin" | "again" | "opened">("phone");
  const [number, setNumber] = useState("");
  const [phoneProof, setPhoneProof] = useState("");
  const [check, setCheck] = useState<IdentityCheck | null>(null);
  const [pin, setPin] = useState("");
  const [problem, setProblem] = useState("");
  const restart = (why: string) => { setProblem(why); setStep("phone"); };

  const refresh = async (proof = phoneProof) => {
    const latest = (await client.ask<IdentityCheck | undefined>("/auth/identity-checks/latest", { method: "POST", body: { phoneProof: proof } })) ?? null;
    setCheck(latest);
    setStep(latest ? "check" : "photos");
  };

  if (step === "phone") {
    return (
      <Screen tone="surface" title={TITLE} onBack={leave} footer={
        <>
          <Button disabled={!isPhone(number)} onPress={() => { setProblem(""); setStep("code"); }}>Nhận mã OTP</Button>
          <NumberPad onKey={(key) => setNumber((now) => (now + key).slice(0, 10))} onDelete={() => setNumber((now) => now.slice(0, -1))} />
        </>
      }>
        <PhoneDisplay number={number} text="Lộc gửi mã OTP để xác nhận đây là máy của bạn." />
        {!!problem && <Notice tone="negative">{problem}</Notice>}
        <T size="caption" color="ink3" center>Khi tiếp tục, bạn đồng ý với Điều khoản sử dụng và Chính sách dữ liệu cá nhân.</T>
      </Screen>
    );
  }
  if (step === "code") {
    return <CodeEntry number={number} purpose="REGISTER" onBack={() => setStep("phone")} onOtherNumber={() => { setNumber(""); setStep("phone"); }} onProof={async (proof) => { setPhoneProof(proof); await refresh(proof); }} />;
  }
  if (step === "photos") {
    return (
      <CardAndFace title={TITLE} onBack={() => setStep("phone")} onPhotos={async (photos) => {
        try {
          setCheck(await client.ask<IdentityCheck>("/auth/identity-checks", { method: "POST", body: { phoneProof, photos } }));
          setStep("check");
        } catch (error) {
          if (!(error instanceof ApiError && error.code === "code_expired")) throw error;
          restart("Bước xác nhận số điện thoại đã hết hạn. Nhận mã mới nhé.");
        }
      }} />
    );
  }
  if (step === "check" && check?.status === "IN_REVIEW") {
    return <CheckInReview check={check} onClose={leave} onDemo={async () => {
      await client.ask("/auth/identity-checks/demo-approval", { method: "POST", body: { phoneProof } });
      await refresh();
    }} />;
  }
  if (step === "check" && check?.status === "RETAKE") {
    return check.note ? <Retake title={TITLE} head="Lộc cần ảnh khác" text={check.note} onBack={leave} onAgain={() => setStep("photos")} /> : <Retake title={TITLE} onBack={leave} onAgain={() => setStep("photos")} />;
  }
  if (step === "check" && check?.status === "REJECTED") {
    return (
      <Screen tone="surface" title={TITLE} onBack={leave} footer={<Button onPress={leave}>Đã hiểu</Button>}>
        <T size="h2" weight="semibold" role="heading">Lộc chưa mở được tài khoản cho bạn</T>
        <Notice tone="negative">{check.note ?? (check.reason ? CHECK_REASON[check.reason] : "Hồ sơ chưa đạt.")}</Notice>
        <Facts items={[["Mã hồ sơ", check.reference]]} />
      </Screen>
    );
  }
  if (step === "check" && check) {
    return (
      <Screen tone="surface" title="Kiểm tra thông tin" onBack={leave} footer={
        <>
          <Button onPress={() => setStep("pin")}>Thông tin đúng, mở tài khoản</Button>
          <Button variant="outline" onPress={() => setStep("photos")}>Chụp lại CCCD</Button>
        </>
      }>
        <T color="ink2">Lộc đọc được các thông tin này từ CCCD của bạn.</T>
        <Card style={{ borderWidth: 1, borderColor: colors.line, paddingVertical: 4 }}>
          <Facts items={[["Họ và tên", check.fullName!.toUpperCase()], ["Ngày sinh", date(check.birthDate!)], ["Số CCCD", check.cardNumber!], ["Địa chỉ", check.address!], ["Có giá trị đến", check.cardExpiresOn ? date(check.cardExpiresOn) : "Không thời hạn"]]} />
        </Card>
        <Card style={{ flexDirection: "row", alignItems: "center", gap: 12, backgroundColor: colors.positiveSoft }}>
          <Check size={20} color={colors.positive} /><T weight="semibold" color="positive" style={{ flex: 1 }}>Khuôn mặt khớp với ảnh trên CCCD</T>
        </Card>
      </Screen>
    );
  }
  if (step === "opened") return <Opened number={number} onEnter={enter} />;
  if (step === "pin") {
    return (
      <Screen key="pin" tone="surface" title={TITLE} onBack={() => { setProblem(""); setStep("check"); }}>
        <PinEntry title="Đặt mã PIN" text="6 số, không dùng ngày sinh hoặc số lặp lại" onPin={async (typed) => { setPin(typed); setProblem(""); setStep("again"); }}>
          <Notice tone={problem ? "negative" : "warning"}>{problem || "Đừng dùng mã PIN bạn đang dùng ở nơi khác. Đây không phải ngân hàng thật."}</Notice>
        </PinEntry>
      </Screen>
    );
  }
  return (
    <Screen key="again" tone="surface" title={TITLE} onBack={() => setStep("pin")}>
      <PinEntry title="Nhập lại mã PIN" text="Để chắc là bạn nhớ đúng" onPin={async (typed) => {
        const again = (why: string) => { setProblem(why); setStep("pin"); };
        if (typed !== pin) return again("Hai mã PIN chưa giống nhau. Đặt lại nhé.");
        try {
          await register({ phoneProof, identityCheckId: check!.id, pin });
          setStep("opened");
        } catch (error) {
          const code = error instanceof ApiError ? error.code : "";
          if (code === "pin_too_easy") again(errorText(error));
          else if (code === "code_expired") restart("Bước xác nhận số điện thoại đã hết hạn. Nhận mã mới nhé.");
          else if (code === "phone_taken") router.replace("/login");
          else throw error;
        }
      }} />
    </Screen>
  );
}
