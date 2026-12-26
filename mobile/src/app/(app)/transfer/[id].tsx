import { useLocalSearchParams, useRouter } from "expo-router";
import { useEffect } from "react";
import { Share } from "react-native";
import { Button } from "@/components/button";
import { MessageSquare, Star } from "@/components/icons";
import { ResultHead } from "@/components/result";
import { Screen } from "@/components/screen";
import { Card, Facts, Pending, Row, Tile } from "@/components/ui";
import { useAccount } from "@/hooks/use-statement";
import { reloadAll, useBank } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { bankName, DISPUTE_STATUS, FAILURES, isOpen } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { Dispute, Recipient, Transfer } from "@/lib/types";

export default function TransferResult() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: transfer, error, mutate } = useBank<Transfer>(`/transfers/${encodeURIComponent(id)}`, {
    refreshInterval: (latest) => (latest && isOpen(latest) ? 2000 : 0),
  });
  const { data: account } = useAccount();
  const finished = !!transfer && !isOpen(transfer);
  // The bank can answer before this screen has seen the transfer waiting, but after the balance was read.
  useEffect(() => {
    if (finished) void reloadAll();
  }, [finished]);
  if (!transfer) return <Screen title="Chuyển tiền"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;

  const amount = vnd(toNumber(transfer.money));
  const failed = transfer.status === "FAILED";
  const home = () => router.dismissTo("/");
  return (
    <Screen title="Chuyển tiền" footer={
      <>
        {failed
          ? <Button onPress={() => router.push({ pathname: "/transfer/send", params: { bank: transfer.toBank, accountNo: transfer.toAccountNo, name: transfer.toName, amount: String(toNumber(transfer.money)), note: transfer.note ?? "" } })}>Chuyển lại</Button>
          : <Button onPress={home}>Về trang chủ</Button>}
        {failed ? <Button variant="outline" onPress={home}>Về trang chủ</Button>
          : transfer.status === "SUCCEEDED" && <Button variant="outline" onPress={() => void Share.share({ message: receipt(transfer) }).catch(() => undefined)}>Chia sẻ biên lai</Button>}
      </>
    }>
      <Head transfer={transfer} amount={amount} />
      <Card>
        <Facts items={[
          ["Người nhận", transfer.toName], ["Ngân hàng", bankName(transfer.toBank)], ["Số tài khoản", transfer.toAccountNo], !!transfer.note && ["Nội dung", transfer.note],
          failed && ["Tiền của bạn", "Đã trả lại đủ", "positive"], ["Thời gian", dateTime(transfer.createdAt)], ["Mã giao dịch", transfer.reference],
          !!account && ["Còn dùng được", vnd(toNumber(account.availableBalance))],
        ]} />
      </Card>
      {transfer.status === "SUCCEEDED" && <SaveRow transfer={transfer} />}
      {["SUCCEEDED", "UNKNOWN", "REVERSED"].includes(transfer.status) && <DisputeRow transfer={transfer} />}
    </Screen>
  );
}

const receipt = (t: Transfer) =>
  [`Lộc: đã chuyển ${vnd(toNumber(t.money))}`, `Tới: ${t.toName}, ${bankName(t.toBank)} ${t.toAccountNo}`, t.note && `Nội dung: ${t.note}`, `Lúc: ${dateTime(t.createdAt)}`, `Mã giao dịch: ${t.reference}`].filter(Boolean).join("\n");

function Head({ transfer, amount }: { transfer: Transfer; amount: string }) {
  const bank = bankName(transfer.toBank);
  switch (transfer.status) {
    case "SUCCEEDED":
      return <ResultHead kind="success" title="Đã chuyển tiền" amount={amount}>{transfer.toName} đã nhận được tiền.</ResultHead>;
    case "FAILED":
      return <ResultHead kind="failed" title="Chưa chuyển được" amount={amount}>{FAILURES[transfer.failureCode ?? ""] ?? "Ngân hàng nhận từ chối lệnh này."}</ResultHead>;
    case "REVERSED":
      return <ResultHead kind="returned" title="Đã hoàn tiền" amount={amount}>Lộc đã chuyển lại số tiền này vào tài khoản của bạn.</ResultHead>;
    case "UNKNOWN":
      return <ResultHead kind="unclear" title="Chưa rõ kết quả" amount={amount}>Đừng chuyển lại lần nữa. Lộc đang tự hỏi lại {bank}. Nếu thất bại, tiền được trả lại đủ.</ResultHead>;
    default:
      return <ResultHead kind="waiting" title="Đang chuyển tiền" amount={amount}>Đang chờ {bank} xác nhận. Màn hình tự cập nhật, bạn có thể rời đi.</ResultHead>;
  }
}

function SaveRow({ transfer }: { transfer: Transfer }) {
  const router = useRouter();
  const { data: saved } = useBank<Recipient[]>("/recipients");
  if (!saved || saved.some((r) => r.bank === transfer.toBank && r.accountNo === transfer.toAccountNo)) return null;
  return (
    <Card>
      <Row left={<Tile Icon={Star} />} title="Lưu người nhận" text="Lần sau chỉ cần chọn tên"
        onPress={() => router.push({ pathname: "/recipients/new", params: { bank: transfer.toBank, accountNo: transfer.toAccountNo } })} />
    </Card>
  );
}

function DisputeRow({ transfer }: { transfer: Transfer }) {
  const router = useRouter();
  const { data: disputes } = useBank<Dispute[]>("/disputes");
  const existing = disputes?.find((d) => d.transferId === transfer.id);
  if (!disputes || (!existing && transfer.status === "REVERSED")) return null;
  return (
    <Card>
      <Row left={<Tile Icon={MessageSquare} />} title={existing ? "Tra soát" : "Giao dịch này có vấn đề?"} text={existing ? DISPUTE_STATUS[existing.status] : "Gửi tra soát, không mất phí"}
        onPress={() => router.push(existing ? `/disputes/${existing.id}` : { pathname: "/disputes/new", params: { transferId: transfer.id } })} />
    </Card>
  );
}
