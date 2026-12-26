import { useRouter } from "expo-router";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { Button } from "@/components/button";
import { Bell, Calendar, Check, QrCode, ShieldCheck, ShoppingBag, SlidersHorizontal, Store, TriangleAlert } from "@/components/icons";
import { PinSheet } from "@/components/pin";
import { ResultHead } from "@/components/result";
import { IconButton, Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Badge, Card, Empty, Facts, Notice, Pending, Problem, Progress, Row, Switch, Tile, type Fact } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useMoneyRequest } from "@/hooks/use-money-request";
import { bank, reloadAll, useBank } from "@/lib/api";
import { date, dayOf, daysUntil, shortDate } from "@/lib/format";
import { toNumber, vnd } from "@/lib/money";
import { dueName, isLate, openPart } from "@/lib/pay-later";
import type { PayLater, PayLaterDue, PayLaterPayment, PayLaterPurchase } from "@/lib/types";
import { colors, radius } from "@/theme";

const upperFirst = (text: string) => text[0]!.toUpperCase() + text.slice(1);

const fees = (lateFee: string): Fact[] => [["Trả hết ở kỳ đầu", "0đ"], ["Chia 3 hoặc 6 kỳ", "1% giá trị đơn mỗi kỳ"], ["Trễ hạn", `${lateFee} mỗi kỳ`]];

const change = (body: object) => bank<PayLater>("/pay-later", { method: "PATCH", body }).then(() => reloadAll());

export default function PayLaterHome() {
  const { data: view, error, mutate } = useBank<PayLater>("/pay-later");
  if (!view) return <Screen title="Trả sau"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
  if (view.status === "NONE" || view.status === "CLOSED") return <Intro view={view} />;
  if (view.status === "REFUSED") return view.review!.againOn! <= dayOf(new Date()) ? <Intro view={view} /> : <Refused view={view} />;
  if (view.status === "OFFERED") return <Offer view={view} />;
  return isLate(view.due) ? <Overdue view={view} due={view.due} /> : <Active view={view} />;
}

function Intro({ view }: { view: PayLater }) {
  const router = useRouter();
  return (
    <Screen title="Trả sau" footer={<Button onPress={() => router.push(view.identified ? "/pay-later/apply" : "/profile/identity")}>{view.identified ? "Xem hạn mức của tôi" : "Định danh để mở Trả sau"}</Button>}>
      <View style={styles.accent}>
        <T size="h2" weight="bold" color="onAccent">Mua hôm nay, chia tiền thành 3 hoặc 6 kỳ</T>
        <T color="onAccent">Trả hết ở kỳ đầu thì không mất phí.</T>
      </View>
      <View style={{ paddingHorizontal: 4 }}>
        <Row left={<Tile Icon={QrCode} tone="brand" />} title="Quét QR hoặc mua trên mạng" text="Chọn Trả sau ở bước thanh toán" />
        <Row left={<Tile Icon={Bell} tone="brand" />} title="Nhắc trước hạn 3 ngày" text="Bật tự động trả nếu bạn hay quên" />
      </View>
      <Card><Facts items={fees(vnd(toNumber(view.lateFee)))} /></Card>
      <Notice tone="warning">Trả sau là khoản vay. Trễ hạn sẽ được ghi vào lịch sử tín dụng của bạn.</Notice>
    </Screen>
  );
}

function Refused({ view }: { view: PayLater }) {
  const router = useRouter();
  const { busy, error, run } = useAction();
  const review = view.review!;
  const day = shortDate(review.againOn!);
  const enough = review.monthsUsed >= review.monthsNeeded;
  const verdict = (ok: boolean): [string, "positive" | "negative"] => (ok ? ["Đạt", "positive"] : ["Chưa đạt", "negative"]);
  return (
    <Screen title="Trả sau" footer={
      <>
        <Problem error={error} />
        <Button busy={busy} disabled={review.reminds} Icon={review.reminds ? Check : undefined} onPress={() => run(() => change({ remindReview: true }))}>{review.reminds ? `Sẽ nhắc bạn ngày ${day}` : `Nhắc tôi ngày ${day}`}</Button>
        <Button variant="outline" onPress={() => router.dismissTo("/")}>Về trang chủ</Button>
      </>
    }>
      <Empty Icon={Calendar} title="Bạn chưa đủ điều kiện mở Trả sau" />
      <Card><Facts items={[
        ["Tài khoản đã dùng", enough ? "Đạt" : `${review.monthsUsed} tháng, cần ${review.monthsNeeded} tháng`, enough ? "positive" : undefined],
        ["Thu nhập vào đều", ...verdict(review.incomeOk)],
        !review.recordOk && ["Lịch sử tín dụng", "Đang có nợ quá hạn", "negative"],
        ["Xét lại từ ngày", date(review.againOn!)],
      ]} /></Card>
      <Notice Icon={ShieldCheck}>Kết quả này không ảnh hưởng tài khoản và ví của bạn.</Notice>
    </Screen>
  );
}

function Offer({ view }: { view: PayLater }) {
  const router = useRouter();
  const { busy, error, run } = useAction();
  return (
    <Screen title="Trả sau" footer={
      <>
        <Problem error={error} />
        <Button busy={busy} onPress={() => run(async () => { await bank("/pay-later/activation", { method: "POST" }); await reloadAll(); })}>Kích hoạt Trả sau</Button>
        <Button variant="outline" onPress={() => router.dismissTo("/")}>Để sau</Button>
      </>
    }>
      <ResultHead kind="success" title="Hạn mức của bạn" amount={vnd(toNumber(view.limit))} />
      <Card><Facts items={[["Ngày trả hằng tháng", `Ngày ${view.billingDay}`], ...fees(vnd(toNumber(view.lateFee))), ["Phí duy trì", "0đ"]]} /></Card>
      <T color="ink2" center>Bạn có thể giảm hạn mức hoặc tắt Trả sau bất cứ lúc nào khi không còn nợ.</T>
    </Screen>
  );
}

function Limit({ view }: { view: PayLater }) {
  const limit = toNumber(view.limit);
  return (
    <View style={styles.limit}>
      <T color="onBrandMuted">Còn dùng được</T>
      <T aria-label="Còn dùng được" size="amount" weight="bold" color="surface" adjustsFontSizeToFit numberOfLines={1}>{vnd(toNumber(view.available))}</T>
      <Progress label="Hạn mức còn lại" color="accent" percent={limit ? (toNumber(view.available) / limit) * 100 : 0} />
      <T color="surface">Hạn mức {vnd(limit)}</T>
    </View>
  );
}

/** Asks for the PIN and pays what is due now. */
function usePayDue(due: PayLaterDue | null) {
  const router = useRouter();
  const send = useMoneyRequest();
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<unknown>(null);
  return {
    error, ask: () => { setError(null); setAsking(true); },
    sheet: asking && due && (
      <PinSheet text={`Trả ${vnd(toNumber(due.total))} từ Tài khoản Lộc`} onClose={() => setAsking(false)} onFail={(reason) => { setError(reason); void reloadAll(); }}
        onPin={async (pin) => {
          const payment = await send<PayLaterPayment>("/pay-later/payments", { amount: toNumber(due.total), pin });
          setAsking(false);
          router.push(`/pay-later/payments/${payment.id}`);
        }} />
    ),
  };
}

function Active({ view }: { view: PayLater }) {
  const router = useRouter();
  const { busy, error, run } = useAction();
  const { due } = view;
  const pay = usePayDue(due);
  const open = view.purchases.filter((p) => openPart(p).length);
  const over = view.purchases.filter((p) => !openPart(p).length);
  const days = due ? daysUntil(due.on) : 0;
  const settings = <IconButton Icon={SlidersHorizontal} label="Cài đặt Trả sau" onPress={() => router.push("/pay-later/settings")} />;
  return (
    <Screen title="Trả sau" refreshable right={settings} footer={
      <><Problem error={pay.error ?? error} />{due ? <Button onPress={pay.ask}>{`Trả ${dueName(due.lines)} ngay`}</Button> : <Button Icon={QrCode} onPress={() => router.push("/scan")}>Quét QR để mua</Button>}</>
    }>
      <Limit view={view} />
      {due ? (
        <Card title="Kỳ tới" action={<Badge tone={days <= 31 ? "warning" : "neutral"}>{days === 0 ? "Hạn hôm nay" : `Còn ${days} ngày`}</Badge>}>
          <T aria-label="Kỳ tới" size="h1" weight="bold">{vnd(toNumber(due.total))}</T>
          <Row title={`Tự động trả ngày ${date(due.on)}`} text="Trừ từ tài khoản Lộc" right={<Switch label="Tự động trả" value={view.autopay} disabled={busy} onChange={(autopay) => void run(() => change({ autopay }))} />} />
        </Card>
      ) : (
        <>
          <Card><Empty Icon={Calendar} tone="accent" title="Chưa có khoản nào cần trả">Các kỳ trả sẽ hiện ở đây sau khi bạn mua món đầu tiên.</Empty></Card>
          <Card>
            <Row left={<Tile Icon={Store} />} title="Tại cửa hàng" text={`Đơn từ ${vnd(toNumber(view.smallestOrder))}, quét mã VietQR`} onPress={() => router.push("/scan")} />
            <Row left={<Tile Icon={ShoppingBag} />} title="Mua trên mạng" text="Chọn Trả sau ở trang thanh toán Lộc" />
          </Card>
        </>
      )}
      {open.map((p) => <Purchase key={p.id} purchase={p} next={due?.on} />)}
      {!!due && <Card><Row left={<Tile Icon={Bell} />} title="Nhắc lịch trả" text="Trước 3 ngày và đúng ngày trả" right={<Switch label="Nhắc lịch trả" value={view.reminds} disabled={busy} onChange={(reminds) => void run(() => change({ reminds }))} />} /></Card>}
      {!!over.length && <Card title="Đã trả xong">{over.map((p) => <Row key={p.id} left={<Tile Icon={ShoppingBag} />} title={p.title} text={`${p.shopName}, mua ${date(dayOf(p.createdAt))}`} right={vnd(toNumber(p.price))} />)}</Card>}
      {pay.sheet}
    </Screen>
  );
}

const STATES = { DUE: "", LATE: "Trễ hạn", PAID: "Đã trả", CANCELLED: "Đã hoàn hàng" };

function Purchase({ purchase, next }: { purchase: PayLaterPurchase; next?: string }) {
  return (
    <Card title={purchase.title} action={<T weight="semibold">{vnd(toNumber(purchase.total))}</T>}>
      {purchase.installments.map((i, index) => {
        const paid = i.status === "PAID";
        const now = i.status === "LATE" || i.status === "DUE" && i.dueOn === next;
        return (
          <View key={i.number} style={{ flexDirection: "row", gap: 14 }}>
            <View style={{ alignItems: "center" }}>
              <View style={[styles.step, (now || paid) && { backgroundColor: colors.accent }]}>
                {paid ? <Check size={14} color={colors.onAccent} strokeWidth={3} /> : now && <View style={styles.now} />}
              </View>
              {index < purchase.installments.length - 1 && <View style={styles.line} />}
            </View>
            <View style={{ flex: 1, paddingBottom: 14 }}>
              <T weight="semibold" color={now ? "ink" : "ink2"}>{`Kỳ ${i.number}, ${vnd(toNumber(i.money))}`}</T>
              <T size="caption" color="ink3">{[date(i.dueOn), STATES[i.status]].filter(Boolean).join(", ")}</T>
            </View>
          </View>
        );
      })}
    </Card>
  );
}

function Overdue({ view, due }: { view: PayLater; due: PayLaterDue }) {
  const pay = usePayDue(due);
  const total = vnd(toNumber(due.total));
  return (
    <Screen title="Trả sau" refreshable footer={<><Problem error={pay.error} /><Button onPress={pay.ask}>{`Trả ${total}`}</Button></>}>
      <View role="alert" style={styles.late}>
        <View style={{ flexDirection: "row", gap: 8, alignItems: "center" }}><TriangleAlert size={20} color={colors.negative} /><T weight="semibold" color="negative">{`${upperFirst(dueName(due.lines))} trễ ${due.daysLate} ngày`}</T></View>
        <T size="amount" weight="bold">{total}</T>
        <T>{`Hạn trả là ${date(due.on)}. ${due.daysLate < 10 ? "Trả hôm nay để không bị ghi trễ hạn." : "Khoản trễ này đã được ghi vào lịch sử tín dụng."}`}</T>
      </View>
      <Card><Facts items={[[`Tiền ${dueName(due.lines)}`, vnd(toNumber(due.money))], ["Phí trễ hạn", vnd(toNumber(due.lateFee))], ["Tổng cần trả", total]]} /></Card>
      <Card><Facts items={[["Hạn mức trả sau", "Tạm khoá đến khi trả"], ["Phí trễ hạn", "Chỉ thu một lần mỗi kỳ"], ["Lịch sử tín dụng", due.daysLate < 10 ? "Ghi nhận sau 10 ngày trễ" : "Đã ghi nhận"]]} /></Card>
      {view.purchases.filter((p) => openPart(p).length).map((p) => <Purchase key={p.id} purchase={p} />)}
      {pay.sheet}
    </Screen>
  );
}

const styles = StyleSheet.create({
  accent: { backgroundColor: colors.accent, borderRadius: radius.lg, padding: 20, gap: 8 },
  limit: { backgroundColor: colors.brand, borderRadius: radius.lg, padding: 20, gap: 10 },
  late: { backgroundColor: colors.negativeSoft, borderRadius: radius.lg, padding: 20, gap: 8 },
  step: { width: 24, height: 24, borderRadius: 12, backgroundColor: colors.subtle, alignItems: "center", justifyContent: "center" },
  now: { width: 8, height: 8, borderRadius: 4, backgroundColor: colors.onAccent },
  line: { width: 2, flex: 1, minHeight: 12, backgroundColor: colors.subtle },
});
