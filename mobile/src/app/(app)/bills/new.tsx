import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { View } from "react-native";
import { BILL_ICONS } from "@/components/bill-icons";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Card, Chips, Choice, Pending, Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { BILL_CATEGORIES } from "@/lib/labels";
import type { Bill, BillCategory, BillProvider } from "@/lib/types";

const CATEGORIES = Object.entries(BILL_CATEGORIES) as [BillCategory, string][];

export default function AddBill() {
  const router = useRouter();
  const params = useLocalSearchParams<{ category?: string }>();
  const { data: providers, error: loading, mutate } = useBank<BillProvider[]>("/bill-providers");
  const { busy, error, run } = useAction();
  const [category, setCategory] = useState<BillCategory>(params.category && params.category in BILL_CATEGORIES ? params.category as BillCategory : "ELECTRICITY");
  const [picked, setPicked] = useState("");
  const [code, setCode] = useState("");
  if (!providers) return <Screen title="Thêm hoá đơn"><Card><Pending error={loading} retry={() => mutate()} /></Card></Screen>;
  const offered = providers.filter((p) => p.category === category);
  const provider = offered.find((p) => p.code === picked) ?? offered[0];
  const add = () => run(async () => {
    const bill = await bank<Bill>("/bills", { method: "POST", body: { provider: provider?.code, customerCode: code } });
    await reloadAll();
    router.replace(`/bills/${bill.id}`);
  });
  return (
    <Screen title="Thêm hoá đơn" footer={<><Problem error={error} /><Button busy={busy} disabled={!provider || code.length < 4} onPress={add}>Tìm hoá đơn</Button></>}>
      <Chips options={CATEGORIES} value={category} onChange={setCategory} />
      <T weight="semibold" role="heading">Nhà cung cấp</T>
      <View role="radiogroup" aria-label="Nhà cung cấp" style={{ gap: 12 }}>
        {offered.map((p) => <Choice key={p.code} Icon={BILL_ICONS[category]} title={p.name} checked={p === provider} onPress={() => setPicked(p.code)} />)}
      </View>
      <Field label={category === "TICKET" ? "Mã đặt chỗ" : "Mã khách hàng"} autoCapitalize="characters" autoComplete="off" autoCorrect={false} maxLength={19} value={code}
        onChangeText={(text) => setCode(text.toUpperCase().replace(/[^A-Z0-9]/g, ""))} hint={category === "TICKET" ? "Có trong tin nhắn đặt vé" : "Có trên hoá đơn giấy hoặc tin nhắn của nhà cung cấp"} />
    </Screen>
  );
}
