import { useLocalSearchParams, useRouter } from "expo-router";
import { View } from "react-native";
import { Button } from "@/components/button";
import { ShieldCheck, TriangleAlert } from "@/components/icons";
import { Screen, useBack } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Facts, Notice, Pending, Problem, Tile } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { isStrange } from "@/lib/labels";
import type { SignIn } from "@/lib/types";
import { colors, radius } from "@/theme";

export default function SignInPage() {
  const router = useRouter();
  const back = useBack();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: signIn, error, mutate } = useBank<SignIn>(`/security/sign-ins/${id}`);
  const { busy, error: failure, run } = useAction();
  if (!signIn) return <Screen title="Lần đăng nhập"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;

  const device = signIn.deviceName ?? "Thiết bị không rõ tên";
  const answer = (path: "confirmation" | "lock") => run(async () => {
    await bank(`/security/sign-ins/${id}/${path}`, { method: "POST" });
    await reloadAll();
    if (path === "confirmation") back();
  });
  if (signIn.answer === "NOT_MINE") {
    return (
      <Screen title="Đã khoá để bảo vệ" footer={<Button onPress={() => router.push("/security/pin")}>Đổi mã PIN ngay</Button>}>
        <View style={{ alignItems: "center", gap: 12, paddingVertical: 24 }}>
          <Tile Icon={ShieldCheck} tone="positive" size={80} round />
          <T size="h2" weight="semibold" role="heading" center>Đã chặn thiết bị lạ</T>
        </View>
        <Card><Facts items={[[device, "Đã đăng xuất", "positive"], ["Chuyển tiền", "Tạm dừng", "warning"], ["Tiền của bạn", "Vẫn còn đủ", "positive"]]} /></Card>
        <Notice tone="warning">Người lạ đã biết mã PIN của bạn. Mã này không dùng được nữa, đổi mã mới để dùng tiếp.</Notice>
      </Screen>
    );
  }
  const strange = isStrange(signIn);
  return (
    <Screen title={strange ? "Đăng nhập lạ" : "Lần đăng nhập"} footer={
      <>
        <Button variant="danger" busy={busy} onPress={() => answer("lock")}>Không phải tôi, khoá ngay</Button>
        {!signIn.answer && <Button variant="outline" disabled={busy} onPress={() => answer("confirmation")}>Đúng là tôi</Button>}
      </>
    }>
      {strange && (
        <View style={{ gap: 6, padding: 20, borderRadius: radius.lg, backgroundColor: colors.warningSoft }}>
          <TriangleAlert size={28} color={colors.warning} />
          <T size="h2" weight="semibold" color="warning" role="heading">Có phải bạn vừa đăng nhập?</T>
          <T color="warning">Máy này chưa từng dùng tài khoản của bạn.</T>
        </View>
      )}
      <Card><Facts items={[["Thiết bị", device], !!signIn.ipAddress && ["Địa chỉ mạng", signIn.ipAddress], ["Thời gian", dateTime(signIn.createdAt)]]} /></Card>
      <Problem error={failure} />
    </Screen>
  );
}
