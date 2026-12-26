import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { Confirm } from "@/components/confirm";
import { Landmark } from "@/components/icons";
import { Screen, useBack } from "@/components/screen";
import { Card, Empty, Facts, Pending } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useWallet } from "@/hooks/use-statement";
import { bank, reloadAll } from "@/lib/api";
import { hiddenAccount } from "@/lib/format";
import { bankName } from "@/lib/labels";

export default function LinkedBankDetails() {
  const router = useRouter();
  const back = useBack();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data: wallet, error: loading, mutate } = useWallet();
  const { busy, error, run } = useAction();
  const [asking, setAsking] = useState(false);
  const linked = wallet?.banks.find((b) => b.id === id);
  if (!linked) return <Screen title="Ngân hàng liên kết"><Card>{wallet ? <Empty Icon={Landmark} title="Tài khoản này không còn liên kết" /> : <Pending error={loading} retry={() => mutate()} />}</Card></Screen>;
  const name = bankName(linked.bank);
  return (
    <Screen title={name} footer={
      <>
        <Button onPress={() => router.push({ pathname: "/wallet/top-up", params: { bankId: id } })}>Nạp ví từ ngân hàng này</Button>
        <Button variant="outline" onPress={() => router.push({ pathname: "/wallet/withdraw", params: { bankId: id } })}>Rút ví về ngân hàng này</Button>
        <Button variant="outline" onPress={() => setAsking(true)}>Bỏ liên kết</Button>
      </>
    }>
      <Card><Facts items={[["Ngân hàng", name], ["Số tài khoản", hiddenAccount(linked.accountNo)], ["Chủ tài khoản", "Đứng tên bạn"], ["Phí nạp và rút", "Miễn phí"]]} /></Card>
      {asking && (
        <Confirm title={`Bỏ liên kết ${name}?`} action="Bỏ liên kết" busy={busy} error={error} onClose={() => setAsking(false)}
          onConfirm={() => run(async () => { await bank(`/wallet/banks/${id}`, { method: "DELETE" }); setAsking(false); back(); await reloadAll(); })}>
          Lệnh đang chạy vẫn được làm xong. Muốn nạp hay rút lại, bạn liên kết từ đầu.
        </Confirm>
      )}
    </Screen>
  );
}
