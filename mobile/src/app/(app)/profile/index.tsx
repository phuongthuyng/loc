import { useRouter } from "expo-router";
import { Button } from "@/components/button";
import { ShieldCheck } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Card, Facts, Notice, Pending } from "@/components/ui";
import { useBank } from "@/lib/api";
import { date, phone } from "@/lib/format";
import { CHECK_REASON, identityStatus } from "@/lib/labels";
import type { Profile } from "@/lib/types";

export default function PersonalInfo() {
  const router = useRouter();
  const { data: profile, error, mutate } = useBank<Profile>("/profile");
  const title = "Thông tin cá nhân";
  if (!profile) return <Screen title={title}><Card><Pending error={error} retry={mutate} rows={7} /></Card></Screen>;
  const status = identityStatus(profile);
  const { check, verified } = profile;
  const why = check && !verified ? check.note ?? (check.reason && check.status !== "APPROVED" ? CHECK_REASON[check.reason] : null) : null;
  return (
    <Screen title={title} refreshable footer={
      <>
        {!verified && check?.status !== "IN_REVIEW" && <Button onPress={() => router.push("/profile/identity")}>{check ? "Chụp lại CCCD" : "Định danh bằng CCCD"}</Button>}
        {check?.status === "IN_REVIEW" && !verified && <Button onPress={() => router.push("/profile/identity")}>Xem hồ sơ đang chờ</Button>}
        <Button variant={verified ? "brand" : "outline"} onPress={() => router.push("/profile/edit")}>Sửa email và địa chỉ</Button>
      </>
    }>
      <Card>
        <Facts items={[
          ["Họ và tên", profile.fullName], ["Số điện thoại", phone(profile.phone)], ["Ngày sinh", profile.birthDate ? date(profile.birthDate) : "Chưa có"], ["Số CCCD", profile.cardNumber ?? "Chưa có"],
          ["Email", profile.email ?? "Chưa có"], ["Địa chỉ", profile.address ?? "Chưa có"], ["Định danh", status.text, status.tone === "neutral" ? "ink2" : status.tone],
        ]} />
      </Card>
      {why && <Notice tone="warning">{why}</Notice>}
      <Notice Icon={ShieldCheck}>Họ tên và số CCCD chỉ đổi được khi chụp lại CCCD.</Notice>
    </Screen>
  );
}
