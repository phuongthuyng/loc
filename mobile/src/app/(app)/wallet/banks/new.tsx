import { useRouter } from "expo-router";
import { useState } from "react";
import { BankPicker } from "@/components/bank-picker";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { ShieldCheck } from "@/components/icons";
import { Screen, useBack } from "@/components/screen";
import { Notice, Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank as ask, reloadAll, useBank } from "@/lib/api";
import { bankName } from "@/lib/labels";
import type { LinkedBank } from "@/lib/types";

export default function LinkBank() {
  const router = useRouter();
  const back = useBack();
  const { busy, error, run } = useAction();
  const [bank, setBank] = useState("VCB");
  const [accountNo, setAccountNo] = useState("");
  const [code, setCode] = useState("");
  const [link, setLink] = useState<LinkedBank>();
  // No other bank sends a message here, so the simulated one shows its code. It does not exist outside the demo.
  const { data: demo } = useBank<{ code: string }>(link ? `/wallet/banks/${link.id}/demo-code` : null, { shouldRetryOnError: false });
  const start = () => run(async () => {
    setCode("");
    setLink(await ask<LinkedBank>("/wallet/banks", { method: "POST", body: { bank, accountNo } }));
  });
  const confirm = () => run(async () => {
    await ask(`/wallet/banks/${link!.id}/confirmation`, { method: "POST", body: { code } });
    await reloadAll();
    if (router.canGoBack()) back();
    else router.replace("/wallet");
  });
  const change = (what: () => void) => { what(); setLink(undefined); };
  return (
    <Screen title="Liên kết ngân hàng" footer={
      <>
        <Problem error={error} />
        {link ? <Button busy={busy} disabled={code.length !== 6} onPress={confirm}>Liên kết</Button> : <Button busy={busy} disabled={accountNo.length < 6} onPress={start}>Nhận mã OTP</Button>}
      </>
    }>
      <BankPicker value={bank} without="LOC" onChange={(value) => change(() => setBank(value))} />
      <Field label="Số tài khoản" inputMode="numeric" autoComplete="off" maxLength={19} value={accountNo} onChangeText={(text) => change(() => setAccountNo(text.replace(/\D/g, "")))} hint={link && "Trùng tên với tài khoản Lộc"} />
      {link && <Field label={`Mã OTP do ${bankName(bank)} gửi`} inputMode="numeric" autoComplete="one-time-code" maxLength={6} value={code} onChangeText={(text) => setCode(text.replace(/\D/g, ""))} hint={demo && `Bản dùng thử không gửi tin nhắn. Mã của bạn là ${demo.code}`} />}
      <Notice Icon={ShieldCheck}>Chỉ liên kết được tài khoản đứng tên bạn. Lộc không lưu mật khẩu ngân hàng.</Notice>
    </Screen>
  );
}
