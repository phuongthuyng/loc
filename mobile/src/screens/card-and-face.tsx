import * as Crypto from "expo-crypto";
import { useState } from "react";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Check, TriangleAlert } from "@/components/icons";
import { PhotoStep } from "@/components/photo-step";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Chips, Notice, Row } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { ApiError } from "@/lib/client";
import { SAMPLE_PHOTOS } from "@/lib/sample-photos";
import { colors } from "@/theme";
import { View } from "react-native";

export type Photos = { card: string; front: string; back: string; face: string };

const SAMPLES = [["14", "Rõ nét"], ["82", "Khuôn mặt khớp 82%"], ["00", "Ảnh bị loá"]] as const;

/** The text of the QR code on a citizen card. */
const isCard = (text: string) => /^\d{12}\|/.test(text);

type Props = {
  title: string;
  name?: string;
  /** Throws when the photos could not be checked. */
  onPhotos: (photos: Photos) => Promise<unknown>;
  onBack: () => void;
};

/** Takes both sides of the citizen card and the face. What the card says is read from its QR code, not guessed from the picture. */
export function CardAndFace({ title, name: given = "", onPhotos, onBack }: Props) {
  const [step, setStep] = useState<"front" | "back" | "face" | "sample" | "unread">("front");
  const [taken, setTaken] = useState<Partial<Photos>>({});
  const [name, setName] = useState(given);
  const [ending, setEnding] = useState<(typeof SAMPLES)[number][0]>("14");
  const { busy, error, run } = useAction();
  const onCode = (text: string) => { if (isCard(text)) setTaken((now) => (now.card === text ? now : { ...now, card: text })); };
  const cardProblem = error instanceof ApiError && ["card_unreadable", "card_expired", "too_young"].includes(error.code);
  const send = (face: string) => run(() => onPhotos({ ...(taken as Photos), face }));
  const sample = "Bản thử: dùng thẻ mẫu, đừng đưa CCCD thật";

  if (step === "unread") {
    return (
      <Retake title={title} head="Chưa đọc được mã QR trên thẻ" text="Lộc lấy thông tin từ mã QR in trên CCCD gắn chip." onBack={onBack} onAgain={() => { setTaken({}); setStep("front"); }} />
    );
  }
  if (step === "sample") {
    return (
      <Screen tone="surface" title="Thẻ mẫu" onBack={() => setStep("front")} footer={
        <Button disabled={name.trim().split(/\s+/).length < 2} onPress={() => {
          const number = `079198${String(Crypto.getRandomValues(new Uint32Array(1))[0]! % 10_000).padStart(4, "0")}${ending}`;
          setTaken({ card: `${number}||${name.trim().replace(/\s+/g, " ")}|14031998|Nữ|Hội An, Đà Nẵng|15042021`, front: SAMPLE_PHOTOS.front, back: SAMPLE_PHOTOS.back });
          setStep("face");
        }}>Dùng thẻ này</Button>
      }>
        <Notice>Lộc là sản phẩm portfolio. Thẻ mẫu cho bạn đi hết các bước mà không phải đưa giấy tờ thật.</Notice>
        <Field label="Họ và tên trên thẻ" autoCapitalize="words" autoCorrect={false} maxLength={100} value={name} onChangeText={setName} placeholder="Trần Thu Hà" />
        <T weight="semibold">Ảnh chụp ra sao</T>
        <Chips options={SAMPLES} value={ending} onChange={setEnding} />
      </Screen>
    );
  }
  if (step === "face") {
    return (
      <PhotoStep
        shape="face" step={2} title="Đưa khuôn mặt vào khung" text="Bỏ khẩu trang và kính râm, nhìn thẳng vào màn hình." action="Bắt đầu quét" busy={busy} busyText="Đang đối chiếu…" error={error}
        onPhoto={send} sample={cardProblem ? "Chụp lại CCCD" : "Bản thử: dùng ảnh mẫu"} onSample={() => { if (cardProblem) { setTaken({}); setStep("front"); } else void send(SAMPLE_PHOTOS.face); }} onBack={() => setStep("front")}
      />
    );
  }
  const front = step === "front";
  return (
    <PhotoStep
      key={step} shape="card" step={1} title={front ? "Chụp mặt trước CCCD" : "Chụp mặt sau CCCD"} text="Đặt thẻ vừa khung, tránh ánh đèn phản chiếu." action="Chụp ảnh" onCode={onCode}
      onPhoto={(photo) => {
        setTaken((now) => ({ ...now, [step]: photo }));
        setStep(front ? "back" : taken.card ? "face" : "unread");
      }}
      sample={sample} onSample={() => setStep("sample")} onBack={front ? onBack : () => setStep("front")}
    />
  );
}

export const Retake = ({ title, head = "Ảnh CCCD bị loá", text = "Lộc không đọc được số ở mặt trước.", onAgain, onBack }: { title: string; head?: string; text?: string; onAgain: () => void; onBack: () => void }) => (
  <Screen tone="surface" title={title} onBack={onBack} footer={<Button onPress={onAgain}>Chụp lại CCCD</Button>}>
    <Card style={{ backgroundColor: colors.warningSoft, gap: 4 }}>
      <TriangleAlert size={28} color={colors.warning} />
      <T size="h2" weight="semibold" color="warning" role="heading">{head}</T>
      <T color="warning">{text}</T>
    </Card>
    <T weight="semibold" style={{ marginTop: 8 }}>Để chụp rõ hơn</T>
    <View>{["Đặt thẻ trên nền tối, phẳng", "Tắt đèn flash, tránh đèn chiếu thẳng", "Thấy đủ bốn góc thẻ"].map((tip) => <Row key={tip} left={<Check size={20} color={colors.brand} />} title={tip} />)}</View>
  </Screen>
);
