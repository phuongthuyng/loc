import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { BankPicker } from "@/components/bank-picker";
import { Button, TextButton } from "@/components/button";
import { Field } from "@/components/field";
import { Lock, QrCode } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Avatar, Card, Loading, Notice, Row, Tile } from "@/components/ui";
import { useAccount, useTransfers } from "@/hooks/use-statement";
import { useBank } from "@/lib/api";
import { errorText } from "@/lib/errors";
import { maskAccount } from "@/lib/format";
import { BANKS, bankName } from "@/lib/labels";
import { recentRecipients } from "@/lib/statement";
import type { Recipient as SavedRecipient } from "@/lib/types";

type Params = { bank?: string; accountNo?: string; amount?: string; note?: string };

export default function Recipient() {
  const router = useRouter();
  const scanned = useLocalSearchParams<Params>();
  const { data: account } = useAccount();
  const { data: transfers } = useTransfers();
  const { data: saved } = useBank<SavedRecipient[]>("/recipients");
  const [bank, setBank] = useState(scanned.bank && scanned.bank in BANKS ? scanned.bank : "LOC");
  const [accountNo, setAccountNo] = useState((scanned.accountNo ?? "").replace(/\D/g, ""));

  const inside = bank === "LOC";
  const complete = inside ? /^0\d{9}$/.test(accountNo) : /^\d{6,19}$/.test(accountNo);
  const own = inside && accountNo === account?.accountNo;
  const { data: owner, error, isLoading } = useBank<{ ownerName: string }>(
    complete && !own ? `/banks/${bank}/accounts/${accountNo}` : null, { shouldRetryOnError: false });
  const name = owner?.ownerName ?? "";
  const next = (to: { bank: string; accountNo: string; name: string }) =>
    router.push({ pathname: "/transfer/send", params: { bank: to.bank, accountNo: to.accountNo, name: to.name, amount: scanned.amount ?? "", note: scanned.note ?? "" } });
  const others = recentRecipients(transfers ?? [], 5);

  return (
    <Screen title="Chuyển tiền" footer={<Button disabled={!complete || !name || own} onPress={() => next({ bank, accountNo, name })}>Tiếp tục</Button>}>
      <Card style={{ gap: 16 }}>
        <BankPicker value={bank} onChange={setBank} />
        <Field label="Số tài khoản" inputMode="numeric" autoComplete="off" maxLength={19} value={accountNo} placeholder={inside ? "Số điện thoại người nhận" : ""} onChangeText={(text) => setAccountNo(text.replace(/\D/g, ""))} />
        {complete && (own ? <Notice tone="warning">Đây là tài khoản của chính bạn.</Notice>
          : error ? <Notice tone="negative">{errorText(error)}</Notice>
          : isLoading ? <Loading rows={1} />
          : !!name && <Row left={<Avatar name={name} tone="accent" />} title={name} text={`${bankName(bank)} · ${accountNo}`} />)}
      </Card>
      <Card><Row left={<Tile Icon={QrCode} tone="accent" />} title="Quét mã QR" text="Điền sẵn ngân hàng và số tài khoản" onPress={() => router.push("/scan")} /></Card>
      <Card title="Người nhận đã lưu" action={<TextButton onPress={() => router.push("/recipients")}>{saved?.length ? "Xem tất cả" : "Thêm"}</TextButton>}>
        {saved?.filter((r) => r.favourite).slice(0, 5).map((r) => <Row key={r.id} left={<Avatar name={r.name} />} title={r.nickname ?? r.name} text={`${bankName(r.bank)} · ${maskAccount(r.accountNo)}`} onPress={() => next(r)} />)}
      </Card>
      {!!others.length && (
        <Card title="Gần đây">
          {others.map((t) => <Row key={t.id} left={<Avatar name={t.toName} />} title={t.toName} text={`${bankName(t.toBank)} · ${maskAccount(t.toAccountNo)}`} onPress={() => next({ bank: t.toBank, accountNo: t.toAccountNo, name: t.toName })} />)}
        </Card>
      )}
      <Notice Icon={Lock}>Lệnh chỉ chạy khi bạn nhập mã PIN. Lộc không bao giờ hỏi PIN qua điện thoại hay tin nhắn.</Notice>
    </Screen>
  );
}
