import { useState } from "react";
import { View } from "react-native";
import { Button } from "@/components/button";
import { CircleHelp, ShieldCheck } from "@/components/icons";
import { Screen, useBack } from "@/components/screen";
import { SOURCE_ICONS, useBalances } from "@/components/source-picker";
import { Card, Choice, Notice, Pending, Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useWallet } from "@/hooks/use-statement";
import { bank, reloadAll } from "@/lib/api";
import { SOURCES } from "@/lib/labels";
import { vnd } from "@/lib/money";
import type { Wallet } from "@/lib/types";

export default function DefaultSource() {
  const { data: wallet, error, mutate } = useWallet();
  return wallet ? <Form saved={wallet.defaultSource} /> : <Screen title="Khi quét QR, trừ tiền từ"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;
}

function Form({ saved }: { saved: Wallet["defaultSource"] }) {
  const back = useBack();
  const balances = useBalances();
  const { busy, error, run } = useAction();
  const [source, setSource] = useState(saved);
  const save = () => run(async () => {
    await bank("/wallet/settings", { method: "PUT", body: { defaultSource: source } });
    await reloadAll();
    back();
  });
  return (
    <Screen title="Khi quét QR, trừ tiền từ" footer={<><Problem error={error} /><Button busy={busy} onPress={save}>Lưu lựa chọn</Button></>}>
      <View role="radiogroup" aria-label="Khi quét QR, trừ tiền từ" style={{ gap: 12 }}>
        {(["WALLET", "ACCOUNT"] as const).map((one) => <Choice key={one} Icon={SOURCE_ICONS[one]} title={SOURCES[one]} text={balances && `Còn ${vnd(balances[one])}`} checked={source === one} onPress={() => setSource(one)} />)}
        <Choice Icon={CircleHelp} title="Hỏi tôi mỗi lần" text="Chọn trước khi trả" checked={source === "ASK"} onPress={() => setSource("ASK")} />
      </View>
      <Notice Icon={ShieldCheck}>Nếu nguồn này không đủ, Lộc sẽ hỏi bạn. Lộc không tự gộp hai nguồn.</Notice>
    </Screen>
  );
}
