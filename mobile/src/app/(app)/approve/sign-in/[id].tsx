import { useLocalSearchParams } from "expo-router";
import { useState } from "react";
import { Approval } from "@/components/approval";
import { Button } from "@/components/button";
import { ResultHead } from "@/components/result";
import { Screen, useBack } from "@/components/screen";
import { Card, Pending } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { ApiError, bank, useBank } from "@/lib/api";
import { dateTime } from "@/lib/format";
import type { WebSignIn } from "@/lib/types";

export default function ApproveSignIn() {
  const back = useBack();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: request, error, mutate } = useBank<WebSignIn>(`/security/web-sign-ins/${id}`, { revalidateOnFocus: false, shouldRetryOnError: false });
  const [done, setDone] = useState<"yes" | "no" | null>(null);
  const { busy, error: failure, run } = useAction();
  const answer = (yes: boolean) => run(async () => {
    await bank(`/security/web-sign-ins/${id}/${yes ? "approval" : "rejection"}`, { method: "POST" });
    setDone(yes ? "yes" : "no");
  });
  const close = <Button onPress={back}>Xong</Button>;
  if (done === "yes") return <Screen onBack={null} footer={close}><ResultHead kind="success" title="Đã đăng nhập trên web">Trình duyệt tự đăng xuất sau 5 phút không dùng.</ResultHead></Screen>;
  if (done === "no") return <Screen onBack={null} footer={close}><ResultHead kind="failed" title="Đã chặn lần đăng nhập này">Trình duyệt đó không vào được tài khoản của bạn.</ResultHead></Screen>;
  if (error instanceof ApiError && error.status === 404) return <Screen onBack={null} footer={close}><ResultHead kind="failed" title="Yêu cầu đã hết hạn">Bấm gửi lại trên web nếu bạn vẫn muốn đăng nhập.</ResultHead></Screen>;
  if (!request) return <Screen><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  return (
    <Approval title="Đăng nhập trên web?" text="Có máy tính vừa xin đăng nhập bằng tài khoản của bạn." yes="Đúng là tôi, đăng nhập" no="Không phải tôi" busy={busy} error={failure}
      warning="Chỉ đồng ý khi chính bạn đang mở trang này." onYes={() => answer(true)} onNo={() => answer(false)}
      facts={[["Trình duyệt", request.browser ?? "Không rõ"], !!request.ipAddress && ["Địa chỉ mạng", request.ipAddress], ["Thời gian", dateTime(request.createdAt)]]} />
  );
}
