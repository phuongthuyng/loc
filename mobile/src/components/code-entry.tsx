import { useEffect, useState } from "react";
import { StyleSheet, View } from "react-native";
import { useAction } from "@/hooks/use-action";
import { clock, useSecondsLeft } from "@/hooks/use-seconds-left";
import { ApiError } from "@/lib/client";
import { errorText } from "@/lib/errors";
import { hiddenPhone, phone } from "@/lib/format";
import { client } from "@/lib/session";
import { colors, radius } from "@/theme";
import { Button, TextButton } from "./button";
import { Clock, ShieldCheck } from "./icons";
import { NumberPad } from "./number-pad";
import { Screen } from "./screen";
import { T } from "./text";
import { Card, Facts, Notice, Tile } from "./ui";

const LENGTH = 6;

type Purpose = "REGISTER" | "RESET_PIN";
type Sent = { id: string; until: number; resendAt: number };

/** Going back and forth between two screens must not send another message. */
const waiting = new Map<string, Sent>();

const waitOf = (error: unknown) => (error instanceof ApiError ? Number((error.details as { retryInSeconds?: number } | undefined)?.retryInSeconds ?? 0) : 0);

type Props = { number: string; purpose: Purpose; title?: string; onProof: (proof: string) => Promise<void>; onBack: () => void; onOtherNumber: () => void };

/** Sends a code to a phone number and asks for it. */
export function CodeEntry({ number, purpose, title, onProof, onBack, onOtherNumber }: Props) {
  const key = `${purpose} ${number}`;
  const [sent, setSent] = useState<Sent | undefined>(() => waiting.get(key));
  const [refused, setRefused] = useState<{ code: string; until: number } | null>(null);
  const [demoCode, setDemoCode] = useState("");
  const [typed, setTyped] = useState("");
  const sending = useAction();
  const checking = useAction();
  const resendIn = useSecondsLeft(sent?.resendAt ?? 0);
  const refusedFor = useSecondsLeft(refused?.until ?? 0);

  const send = () => sending.run(async () => {
    setTyped("");
    setRefused(null);
    try {
      const answer = await client.ask<{ id: string; expiresInSeconds: number; resendInSeconds: number }>("/auth/codes", { method: "POST", body: { phone: number, purpose } });
      const next = { id: answer.id, until: Date.now() + answer.expiresInSeconds * 1000, resendAt: Date.now() + answer.resendInSeconds * 1000 };
      waiting.set(key, next);
      setSent(next);
    } catch (error) {
      if (!waitOf(error)) throw error;
      setRefused({ code: (error as ApiError).code, until: Date.now() + waitOf(error) * 1000 });
    }
  });

  useEffect(() => {
    if (!sent || sent.until < Date.now()) void send();
  }, []);

  // Only a product that is being tried gives the code out. Everywhere else this address does not exist.
  useEffect(() => {
    setDemoCode("");
    if (sent) client.ask<{ code: string }>(`/auth/demo-codes/${sent.id}`).then((answer) => setDemoCode(answer.code), () => undefined);
  }, [sent]);

  const confirm = () => checking.run(async () => {
    try {
      const { proof } = await client.ask<{ proof: string }>(`/auth/codes/${sent!.id}/verification`, { method: "POST", body: { code: typed } });
      waiting.delete(key);
      await onProof(proof);
    } catch (error) {
      setTyped("");
      if (error instanceof ApiError && error.code === "code_locked") {
        waiting.delete(key);
        setSent(undefined);
        setRefused({ code: error.code, until: Date.now() + waitOf(error) * 1000 });
        return;
      }
      throw error;
    }
  });

  if (refused?.code === "too_many_codes") {
    return (
      <Screen onBack={onBack} footer={<Button onPress={refusedFor ? onOtherNumber : send}>{refusedFor ? "Đổi số điện thoại" : "Gửi mã mới"}</Button>}>
        <View style={{ alignItems: "center", gap: 8, paddingTop: 48, paddingBottom: 12 }}>
          <View style={{ marginBottom: 8 }}><Tile Icon={Clock} tone="warning" size={72} round /></View>
          <T size="h2" weight="semibold" role="heading" center>Bạn xin mã quá nhiều lần</T>
          <T color="ink2" center>Để tránh người lạ làm phiền bạn, Lộc tạm dừng gửi mã tới số này.</T>
        </View>
        <Card><Facts items={[["Số điện thoại", hiddenPhone(number)], ["Đã gửi", "5 mã trong 10 phút"], ["Xin lại sau", clock(refusedFor), "warning"]]} /></Card>
      </Screen>
    );
  }

  const triesLeft = checking.error instanceof ApiError && checking.error.code === "wrong_code" ? (checking.error.details as { triesLeft: number }).triesLeft : 0;
  const problem = refused && refusedFor ? `${refused.code === "code_locked" ? "Bạn nhập sai quá nhiều lần." : "Lộc vừa gửi mã tới số này."} Xin mã mới sau ${clock(refusedFor)}.`
    : triesLeft && !typed ? `Mã chưa đúng, bạn còn ${triesLeft} lần thử. Sai hết thì chờ 5 phút rồi xin mã mới.`
      : (checking.error && !typed) || sending.error ? errorText(checking.error ?? sending.error) : "";
  return (
    <Screen tone="surface" title={title} onBack={onBack} footer={
      <>
        <Button busy={checking.busy} disabled={typed.length < LENGTH || !sent} onPress={confirm}>Xác nhận</Button>
        <NumberPad onKey={(digit) => setTyped((now) => (now + digit).slice(0, LENGTH))} onDelete={() => setTyped((now) => now.slice(0, -1))} />
      </>
    }>
      <T size="h2" weight="semibold" role="heading">Nhập mã OTP</T>
      <T color="ink2">{`Mã 6 số vừa gửi tới ${phone(number)}.`}</T>
      <View role="progressbar" aria-label="Mã OTP" aria-valuemin={0} aria-valuemax={LENGTH} aria-valuenow={typed.length} style={styles.boxes}>
        {Array.from({ length: LENGTH }, (_, i) => (
          <View key={i} style={[styles.box, i === typed.length && { borderColor: colors.brand }, !!problem && { borderColor: colors.negative }]}><T size="h2" weight="semibold">{typed[i] ?? ""}</T></View>
        ))}
      </View>
      {resendIn > 0 && !refusedFor ? <T color="ink2">{`Gửi lại mã sau ${clock(resendIn)}`}</T>
        : <View style={{ alignItems: "flex-start" }}><TextButton disabled={sending.busy || refusedFor > 0} onPress={send}>Gửi lại mã</TextButton></View>}
      {problem ? <Notice tone="negative">{problem}</Notice> : <Notice Icon={ShieldCheck}>Nhân viên Lộc không bao giờ hỏi mã này. Đừng đọc mã cho bất kỳ ai.</Notice>}
      {!!demoCode && <T size="caption" color="ink3" center>{`Bản thử không gửi tin nhắn. Mã của bạn là ${demoCode}.`}</T>}
    </Screen>
  );
}

const styles = StyleSheet.create({
  boxes: { flexDirection: "row", gap: 8, marginVertical: 12 },
  box: { flex: 1, height: 56, borderRadius: radius.md, borderWidth: 1.5, borderColor: colors.line, alignItems: "center", justifyContent: "center" },
});
