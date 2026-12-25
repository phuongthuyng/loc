import { useRouter } from "expo-router";
import { useEffect, useState } from "react";
import { Button } from "@/components/button";
import { Clock, Lock, ShieldCheck, Smartphone } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Card, Notice, Row, Switch, Tile } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useBank } from "@/lib/api";
import { biometricName } from "@/lib/biometrics";
import { useSession } from "@/lib/session";
import type { OpenSession } from "@/lib/types";

export default function Security() {
  const router = useRouter();
  const { biometrics, setBiometrics, signOut } = useSession();
  const { data: sessions } = useBank<OpenSession[]>("/security/sessions");
  const [sensor, setSensor] = useState<string | null>(null);
  const { busy, run } = useAction();
  useEffect(() => { void biometricName().then(setSensor); }, []);
  return (
    <Screen title="Trung tâm bảo mật">
      <Card>
        <Row left={<Tile Icon={ShieldCheck} />} title={`Mở khoá bằng ${sensor ?? "sinh trắc học"}`} text={sensor ? "Chuyển tiền vẫn cần mã PIN" : "Máy này chưa cài vân tay hoặc khuôn mặt"}
          right={<Switch label="Mở khoá bằng sinh trắc học" value={biometrics} disabled={!sensor || busy} onChange={(on) => run(() => setBiometrics(on))} />} />
        <Row left={<Tile Icon={Lock} />} title="Đổi mã PIN" text="Thiết bị khác sẽ bị đăng xuất" onPress={() => router.push("/security/pin")} />
        <Row left={<Tile Icon={Smartphone} />} title="Thiết bị đăng nhập" text={sessions ? `${sessions.length} thiết bị` : undefined} onPress={() => router.push("/security/devices")} />
        <Row left={<Tile Icon={Clock} />} title="Tự khoá" text="Sau 5 phút không dùng" />
      </Card>
      <Notice>Lộc không bao giờ hỏi mã PIN qua điện thoại, tin nhắn hay email.</Notice>
      <Button variant="outline" onPress={() => void signOut()}>Đăng xuất khỏi máy này</Button>
    </Screen>
  );
}
