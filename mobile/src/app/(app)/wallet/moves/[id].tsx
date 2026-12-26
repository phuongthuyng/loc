import { useLocalSearchParams, useRouter } from "expo-router";
import { useEffect } from "react";
import { Button } from "@/components/button";
import { ResultHead } from "@/components/result";
import { Screen, useBack } from "@/components/screen";
import { Card, Facts, Pending } from "@/components/ui";
import { useWallet } from "@/hooks/use-statement";
import { reloadAll, useBank } from "@/lib/api";
import { dateTime, maskAccount, timeOf } from "@/lib/format";
import { bankName, FAILURES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { WalletMove } from "@/lib/types";

const ARRIVES_AFTER_MS = 5 * 60_000;

const isWaiting = (move: WalletMove) => move.status === "PROCESSING" || move.status === "UNKNOWN";

export default function WalletMoveResult() {
  const router = useRouter();
  const goBack = useBack();
  const { id, back } = useLocalSearchParams<{ id: string; back?: string }>();
  const { data: move, error, mutate } = useBank<WalletMove>(`/wallet/moves/${encodeURIComponent(id)}`, { refreshInterval: (latest) => (latest && isWaiting(latest) ? 2000 : 0) });
  const { data: wallet } = useWallet();
  const finished = !!move && !isWaiting(move);
  useEffect(() => {
    if (finished) void reloadAll();
  }, [finished]);
  if (!move) return <Screen title="Ví Lộc"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;

  const incoming = move.kind === "FROM_ACCOUNT" || move.kind === "FROM_BANK";
  const place = move.bank ? `${bankName(move.bank)} · ${maskAccount(move.accountNo ?? "")}` : "Tài khoản Lộc";
  const toWallet = <Button key="wallet" variant={back || move.kind === "TO_WALLET" ? "outline" : "brand"} onPress={() => router.dismissTo("/wallet")}>{move.kind === "TO_WALLET" ? "Xem Ví Lộc" : "Về ví"}</Button>;
  const home = <Button key="home" variant={move.kind === "TO_WALLET" ? "brand" : "outline"} onPress={() => router.dismissTo("/")}>Về trang chủ</Button>;
  return (
    <Screen title="Ví Lộc" footer={back ? <><Button onPress={goBack}>Quay lại thanh toán</Button>{toWallet}</> : move.kind === "TO_WALLET" ? [home, toWallet] : [toWallet, home]}>
      <Head move={move} />
      <Card>
        <Facts items={[
          move.kind === "TO_WALLET" ? ["Tới ví", move.toName ?? ""] : [incoming ? "Từ" : "Về", place],
          !!move.note && ["Lời nhắn", move.note],
          move.kind === "TO_BANK" && move.status === "PROCESSING" ? ["Dự kiến nhận", `Trước ${timeOf(new Date(Date.parse(move.createdAt) + ARRIVES_AFTER_MS).toISOString())}`] : ["Phí", "Miễn phí"],
          !!wallet && ["Số dư ví", vnd(toNumber(wallet.balance))], ["Thời gian", dateTime(move.createdAt)], ["Mã giao dịch", move.reference],
        ]} />
      </Card>
    </Screen>
  );
}

function Head({ move }: { move: WalletMove }) {
  const amount = vnd(toNumber(move.money));
  const incoming = move.kind === "FROM_ACCOUNT" || move.kind === "FROM_BANK";
  if (move.status === "FAILED") {
    return <ResultHead kind="failed" title={incoming ? "Chưa nạp được" : "Chưa rút được"} amount={amount}>{`${FAILURES[move.failureCode ?? ""] ?? "Ngân hàng từ chối lệnh này."} ${incoming ? "Tiền chưa bị trừ." : "Tiền vẫn ở trong ví."}`}</ResultHead>;
  }
  if (move.status === "UNKNOWN") return <ResultHead kind="unclear" title="Chưa rõ kết quả" amount={amount}>Đừng làm lại lần nữa. Lộc đang tự hỏi lại ngân hàng.</ResultHead>;
  if (move.status === "PROCESSING") {
    return <ResultHead kind="waiting" title={incoming ? "Đang chờ ngân hàng" : "Đang chuyển về ngân hàng"} amount={amount}>Màn hình tự cập nhật, bạn có thể rời đi.</ResultHead>;
  }
  return <ResultHead kind="success" title={move.kind === "TO_WALLET" ? "Đã chuyển" : incoming ? "Đã nạp vào ví" : "Đã rút khỏi ví"} amount={amount} />;
}
