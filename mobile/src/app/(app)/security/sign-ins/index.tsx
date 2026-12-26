import { useRouter } from "expo-router";
import { Check, TriangleAlert } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Badge, Card, Empty, Notice, Pending, Row, Tile } from "@/components/ui";
import { useBank } from "@/lib/api";
import { dayOf, dayTitle, timeOf } from "@/lib/format";
import { isStrange, type Tone } from "@/lib/labels";
import type { SignIn } from "@/lib/types";

function status(s: SignIn): [string, Tone] {
  if (s.outcome === "WRONG_PIN") return ["Sai PIN", "neutral"];
  if (s.outcome === "REFUSED" || s.answer === "NOT_MINE") return ["Đã chặn", "negative"];
  return isStrange(s) ? ["Lạ", "warning"] : ["Thành công", "positive"];
}

export default function SignIns() {
  const router = useRouter();
  const { data: signIns, error, mutate } = useBank<SignIn[]>("/security/sign-ins");
  const days = [...new Set(signIns?.map((s) => dayOf(s.createdAt)))];
  return (
    <Screen title="Lịch sử đăng nhập" refreshable>
      {!signIns ? <Card><Pending error={error} retry={() => mutate()} /></Card> : !signIns.length ? <Card><Empty Icon={Check} title="Chưa có lần nào">Các lần đăng nhập từ giờ sẽ hiện ở đây.</Empty></Card> : days.map((day) => (
        <Card key={day} title={dayTitle(day)}>
          {signIns.filter((s) => dayOf(s.createdAt) === day).map((s) => {
            const [text, tone] = status(s);
            return (
              <Row key={s.id} left={<Tile Icon={isStrange(s) ? TriangleAlert : Check} />} title={s.deviceName ?? "Thiết bị không rõ tên"} text={[s.ipAddress && `Mạng ${s.ipAddress}`, timeOf(s.createdAt)].filter(Boolean).join(", ")}
                right={<Badge tone={tone}>{text}</Badge>} onPress={s.outcome === "OK" ? () => router.push(`/security/sign-ins/${s.id}`) : undefined} />
            );
          })}
        </Card>
      ))}
      <Notice>Thấy lần nào không phải bạn, bấm vào để khoá ngay.</Notice>
    </Screen>
  );
}
