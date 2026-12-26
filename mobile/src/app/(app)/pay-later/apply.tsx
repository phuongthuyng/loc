import { useRouter } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { AmountField, Field } from "@/components/field";
import { ShieldCheck } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Notice, Problem, Row, Switch } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll } from "@/lib/api";

export default function ApplyForPayLater() {
  const router = useRouter();
  const { busy, error, run } = useAction();
  const [job, setJob] = useState("");
  const [income, setIncome] = useState(0);
  const [otherPayments, setOtherPayments] = useState(0);
  const [consent, setConsent] = useState(false);
  const send = () => run(async () => {
    await bank("/pay-later/applications", { method: "POST", body: { job: job.trim(), income, otherPayments, consent } });
    await reloadAll();
    router.dismissTo("/pay-later");
  });
  return (
    <Screen title="Xét hạn mức" footer={<><Problem error={error} /><Button busy={busy} disabled={!job.trim() || !income || !consent} onPress={() => void send()}>Gửi xét duyệt</Button></>}>
      <Field label="Nghề nghiệp" value={job} onChangeText={setJob} maxLength={60} placeholder="Nhân viên văn phòng" />
      <AmountField label="Thu nhập mỗi tháng" value={income} onChange={setIncome} />
      <AmountField label="Đang trả góp nơi khác" value={otherPayments} onChange={setOtherPayments} />
      <Row title="Cho Lộc xem lịch sử tín dụng" text="Tra tại CIC, chỉ dùng cho lần này" right={<Switch label="Cho Lộc xem lịch sử tín dụng" value={consent} onChange={setConsent} />} />
      <Notice Icon={ShieldCheck}>Họ tên và số CCCD lấy từ hồ sơ bạn đã định danh, không cần nhập lại.</Notice>
    </Screen>
  );
}
