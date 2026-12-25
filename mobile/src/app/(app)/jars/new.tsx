import { useRouter } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { AmountField, Field } from "@/components/field";
import { Screen } from "@/components/screen";
import { Card, Problem, Row, Switch } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { dayOf, parseDate } from "@/lib/format";
import type { Jar } from "@/lib/types";

export default function NewJar() {
  const router = useRouter();
  const send = useMoneyRequest();
  const { busy, error, run } = useAction();
  const [name, setName] = useState("");
  const [target, setTarget] = useState(0);
  const [until, setUntil] = useState("");
  const [monthlyAmount, setMonthlyAmount] = useState(0);
  const [monthlyDay, setMonthlyDay] = useState("25");
  const [roundUp, setRoundUp] = useState(false);
  const targetDate = until.trim() ? parseDate(until) : null;
  const wrongDate = !!until.trim() && (!targetDate || targetDate <= dayOf(new Date()));
  const day = Number(monthlyDay);
  const wrongDay = monthlyAmount > 0 && !(day >= 1 && day <= 31);
  return (
    <Screen title="Tạo hũ mới" footer={
      <>
        <Problem error={error} />
        <Button busy={busy} disabled={!name.trim() || target < 10_000 || wrongDate || wrongDay} onPress={() => run(async () => {
          const jar = await send<Jar>("/jars", { name: name.trim(), target, targetDate, roundUp, monthlyAmount: monthlyAmount || null, monthlyDay: monthlyAmount ? day : null });
          router.replace(`/jars/${jar.id}`);
        })}>Tạo hũ</Button>
      </>
    }>
      <Card style={{ gap: 16 }}>
        <Field label="Để dành cho việc gì?" value={name} onChangeText={setName} maxLength={50} placeholder="Mua xe đạp" />
        <AmountField label="Số tiền cần có" value={target} onChange={setTarget} hint="Từ 10.000đ" />
        <Field label="Muốn có trước ngày" value={until} onChangeText={setUntil} inputMode="numeric" keyboardType="numbers-and-punctuation" placeholder="30/06/2027, không bắt buộc" problem={wrongDate && until.trim().length >= 8 && "Nhập một ngày sắp tới, ví dụ 30/06/2027."} />
      </Card>
      <Card style={{ gap: 16 }}>
        <AmountField label="Tự bỏ vào mỗi tháng" value={monthlyAmount} onChange={setMonthlyAmount} hint="Không bắt buộc" />
        {monthlyAmount > 0 && <Field label="Vào ngày" value={monthlyDay} onChangeText={(text) => setMonthlyDay(text.replace(/\D/g, ""))} inputMode="numeric" maxLength={2} hint="Tháng thiếu ngày này thì lấy ngày cuối tháng." problem={wrongDay && "Nhập ngày từ 1 đến 31."} />}
        <Row title="Gom tiền lẻ" text="Làm tròn mỗi lần chi lên 10.000đ" right={<Switch label="Gom tiền lẻ" value={roundUp} onChange={setRoundUp} />} />
      </Card>
    </Screen>
  );
}
