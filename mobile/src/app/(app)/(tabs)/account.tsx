import { useRouter } from "expo-router";
import { View } from "react-native";
import { Button } from "@/components/button";
import { Calendar, CreditCard, IdCard, Landmark, MessageSquare, ShieldCheck, Sprout, Users, Wallet } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Avatar, Card, Row, Tile } from "@/components/ui";
import { useWallet } from "@/hooks/use-statement";
import { useBank } from "@/lib/api";
import { date, phone } from "@/lib/format";
import { toNumber, vnd } from "@/lib/money";
import { identityStatus } from "@/lib/labels";
import { useSession } from "@/lib/session";
import type { Card as BankCard, Deposit, Dispute, Jar, PayLater, Profile, Recipient } from "@/lib/types";
import { colors } from "@/theme";

const payLaterText = (view: PayLater) =>
  view.status !== "ACTIVE" ? "Mua trước, trả thành 3 hoặc 6 kỳ" : view.due ? `Kỳ tới ${vnd(toNumber(view.due.total))}, hạn ${date(view.due.on)}` : `Còn dùng được ${vnd(toNumber(view.available))}`;

export default function Account() {
  const router = useRouter();
  const { state, lock } = useSession();
  const { data: profile } = useBank<Profile>("/profile");
  const { data: cards } = useBank<BankCard[]>("/cards");
  const { data: deposits } = useBank<Deposit[]>("/savings");
  const { data: jars } = useBank<Jar[]>("/jars");
  const { data: recipients } = useBank<Recipient[]>("/recipients");
  const { data: disputes } = useBank<Dispute[]>("/disputes");
  const { data: wallet } = useWallet();
  const { data: payLater } = useBank<PayLater>("/pay-later");
  if (state.status !== "in") return null;
  const { customer } = state;
  const usable = cards?.filter((c) => c.status !== "CANCELLED").length ?? 0;
  const open = deposits?.filter((d) => d.status === "OPEN") ?? [];
  const saved = jars?.filter((j) => j.status === "OPEN") ?? [];
  const total = (amounts: number[]) => vnd(amounts.reduce((sum, amount) => sum + amount, 0));
  return (
    <Screen tab title="Tài khoản" refreshable>
      <View style={{ flexDirection: "row", alignItems: "center", gap: 12, paddingHorizontal: 8, paddingBottom: 8 }}>
        <Avatar name={customer.name} tone="accent" />
        <View style={{ flex: 1 }}><T size="body" weight="semibold">{customer.name}</T><T color="ink2">{phone(customer.phone)}</T></View>
      </View>
      <Card style={{ paddingBottom: 6 }}>
        <T size="caption" weight="medium" color="ink2">Hồ sơ và bảo mật</T>
        <Row left={<Tile Icon={IdCard} />} title="Thông tin cá nhân" text={profile && `${identityStatus(profile).tone === "positive" ? "Đã định danh" : "Định danh: " + identityStatus(profile).text.toLowerCase()}`} onPress={() => router.push("/profile")} />
        <Row left={<Tile Icon={ShieldCheck} />} title="Trung tâm bảo mật" text="Thiết bị, mã PIN, mở khoá nhanh" onPress={() => router.push("/security")} />
      </Card>
      <Card style={{ paddingBottom: 6 }}>
        <T size="caption" weight="medium" color="ink2">Tiện ích</T>
        <Row left={<Tile Icon={Landmark} />} title="Tài khoản Lộc" text={phone(customer.phone)} onPress={() => router.push("/account-details")} />
        <Row left={<Tile Icon={Wallet} />} title="Ví Lộc" text={wallet ? `${vnd(toNumber(wallet.balance))}, nạp rút miễn phí` : "Nạp rút miễn phí"} onPress={() => router.push("/wallet")} />
        <Row left={<Tile Icon={Users} />} title="Người nhận đã lưu" text={recipients?.length ? `${recipients.length} người` : "Chuyển nhanh, không gõ lại số"} onPress={() => router.push("/recipients")} />
        <Row left={<Tile Icon={CreditCard} />} title="Thẻ" text={usable ? `${usable} thẻ đang dùng` : "Mở thẻ ảo miễn phí"} onPress={() => router.push("/cards")} />
        <Row left={<Tile Icon={Calendar} />} title="Trả sau" text={payLater && payLaterText(payLater)} onPress={() => router.push("/pay-later")} />
        <Row left={<Tile Icon={Landmark} />} title="Tiết kiệm" text={open.length ? `${open.length} sổ, ${total(open.map((d) => toNumber(d.principal)))}` : "Gửi có kỳ hạn"} onPress={() => router.push("/savings")} />
        <Row left={<Tile Icon={Sprout} />} title="Hũ Lộc" text={saved.length ? `${saved.length} hũ, ${total(saved.map((j) => toNumber(j.balance)))}` : "Để dành cho việc sắp tới"} onPress={() => router.push("/jars")} />
        <Row left={<Tile Icon={MessageSquare} />} title="Yêu cầu tra soát" text={disputes?.length ? `${disputes.length} yêu cầu` : "Khi giao dịch có vấn đề"} onPress={() => router.push("/disputes")} />
      </Card>
      <Button variant="outline" onPress={() => void lock()}>Khoá app</Button>
      <T size="caption" center style={{ color: colors.ink3 }}>Sản phẩm portfolio, không phải ngân hàng thật.</T>
    </Screen>
  );
}
