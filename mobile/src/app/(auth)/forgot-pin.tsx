import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { Button } from "@/components/button";
import { CodeEntry } from "@/components/code-entry";
import { ShieldCheck } from "@/components/icons";
import { NumberPad } from "@/components/number-pad";
import { PhoneDisplay } from "@/components/phone-display";
import { PhotoStep } from "@/components/photo-step";
import { PinEntry } from "@/components/pin";
import { ResultHead } from "@/components/result";
import { Screen, useBack } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Facts, Notice } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { ApiError } from "@/lib/client";
import { errorText } from "@/lib/errors";
import { dateTime, hiddenPhone, isPhone } from "@/lib/format";
import { SAMPLE_PHOTOS } from "@/lib/sample-photos";
import { client, useSession } from "@/lib/session";
import { colors } from "@/theme";

const TITLE = "Quên mã PIN";

export default function ForgotPin() {
  const { state } = useSession();
  const leave = useBack();
  const known = state.status === "out" ? state.customer?.phone ?? "" : "";
  const [number, setNumber] = useState(known);
  const [step, setStep] = useState<"intro" | "phone" | "code" | "face" | "pin" | "again" | "done">("intro");
  const [phoneProof, setPhoneProof] = useState("");
  const [pin, setPin] = useState("");
  const [problem, setProblem] = useState("");
  const [doneAt, setDoneAt] = useState("");
  const face = useAction();
  const compare = (photo: string) => face.run(async () => {
    await client.ask("/auth/pin-resets/face", { method: "POST", body: { phoneProof, face: photo } });
    setStep("pin");
  });

  if (step === "intro") {
    return (
      <Screen tone="surface" title={TITLE} onBack={leave} footer={<Button onPress={() => setStep(known ? "code" : "phone")}>Bắt đầu xác minh</Button>}>
        <T size="h2" weight="semibold" role="heading">Xác minh rồi đặt mã mới</T>
        <View style={{ marginVertical: 8 }}>
          {[["Nhập OTP", known ? `Gửi tới ${hiddenPhone(known)}` : "Gửi tới số điện thoại của bạn"], ["Quét khuôn mặt", "So với ảnh lúc mở tài khoản"], ["Đặt mã PIN mới", "Dùng được ngay"]].map(([title, text], i, all) => (
            <View key={title} style={{ flexDirection: "row", gap: 16 }}>
              <View style={{ alignItems: "center" }}><View style={[styles.dot, i === 0 && { backgroundColor: colors.accent }]}>{i === 0 && <View style={styles.core} />}</View>{i < all.length - 1 && <View style={styles.line} />}</View>
              <View style={{ flex: 1, paddingBottom: 20 }}><T weight="semibold">{title}</T><T size="caption" color="ink3">{text}</T></View>
            </View>
          ))}
        </View>
        <Notice Icon={ShieldCheck}>Lộc không bao giờ gọi điện hỏi mã PIN hoặc OTP.</Notice>
      </Screen>
    );
  }
  if (step === "phone") {
    return (
      <Screen tone="surface" title={TITLE} onBack={() => setStep("intro")} footer={
        <>
          <Button disabled={!isPhone(number)} onPress={() => setStep("code")}>Nhận mã OTP</Button>
          <NumberPad onKey={(key) => setNumber((now) => (now + key).slice(0, 10))} onDelete={() => setNumber((now) => now.slice(0, -1))} />
        </>
      }><PhoneDisplay number={number} text="Số bạn dùng để đăng nhập Lộc" /></Screen>
    );
  }
  if (step === "code") {
    return <CodeEntry number={number} purpose="RESET_PIN" onBack={() => setStep("intro")} onOtherNumber={() => { setNumber(""); setStep("phone"); }} onProof={async (proof) => { setPhoneProof(proof); setStep("face"); }} />;
  }
  if (step === "face") {
    return (
      <PhotoStep shape="face" title="Xác minh khuôn mặt" text="Lộc so với ảnh lúc bạn mở tài khoản." action="Bắt đầu quét" busy={face.busy} busyText="Đang đối chiếu…" error={face.error}
        onPhoto={compare} sample="Bản thử: dùng ảnh mẫu" onSample={() => void compare(SAMPLE_PHOTOS.face)} onBack={leave} />
    );
  }
  if (step === "done") {
    return (
      <Screen onBack={null} footer={<Button onPress={leave}>Đăng nhập</Button>}>
        <ResultHead kind="success" title="Đã đổi mã PIN">Đăng nhập lại bằng mã mới.</ResultHead>
        <Card><Facts items={[["Các máy khác", "Đã đăng xuất"], ["Thời gian", dateTime(doneAt)]]} /></Card>
      </Screen>
    );
  }
  if (step === "pin") {
    return (
      <Screen key="pin" tone="surface" title={TITLE} onBack={leave}>
        <PinEntry title="Đặt mã PIN mới" text="6 số, không dùng ngày sinh hoặc số lặp lại" onPin={async (typed) => { setPin(typed); setProblem(""); setStep("again"); }}>{!!problem && <Notice tone="negative">{problem}</Notice>}</PinEntry>
      </Screen>
    );
  }
  return (
    <Screen key="again" tone="surface" title={TITLE} onBack={() => setStep("pin")}>
      <PinEntry title="Nhập lại mã PIN mới" text="Phải giống mã bạn vừa nhập" onPin={async (typed) => {
        const again = (why: string) => { setProblem(why); setStep("pin"); };
        if (typed !== pin) return again("Hai mã PIN chưa giống nhau. Đặt lại nhé.");
        try {
          await client.ask("/auth/pin-resets", { method: "POST", body: { phoneProof, newPin: pin } });
        } catch (error) {
          if (error instanceof ApiError && error.code === "pin_too_easy") return again(errorText(error));
          throw error;
        }
        setDoneAt(new Date().toISOString());
        setStep("done");
      }} />
    </Screen>
  );
}

const styles = StyleSheet.create({
  dot: { width: 24, height: 24, borderRadius: 12, backgroundColor: colors.subtle, alignItems: "center", justifyContent: "center" },
  core: { width: 8, height: 8, borderRadius: 4, backgroundColor: colors.onAccent },
  line: { flex: 1, width: 2, backgroundColor: colors.line, marginVertical: 2 },
});
