import { useRouter } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Plus, Search, Users } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Avatar, Card, Empty, Pending, Row } from "@/components/ui";
import { useBank } from "@/lib/api";
import { maskAccount } from "@/lib/format";
import { bankName } from "@/lib/labels";
import { plain } from "@/lib/statement";
import type { Recipient } from "@/lib/types";
import { colors } from "@/theme";

export default function Recipients() {
  const router = useRouter();
  const { data: recipients, error, mutate } = useBank<Recipient[]>("/recipients");
  const [query, setQuery] = useState("");
  const found = recipients?.filter((r) => plain(`${r.name} ${r.nickname ?? ""} ${r.accountNo} ${bankName(r.bank)}`).includes(plain(query.trim()))) ?? [];
  const row = (r: Recipient) => (
    <Row key={r.id} left={<Avatar name={r.name} tone={r.favourite ? "brand" : "neutral"} />} title={r.name} onPress={() => router.push(`/recipients/${r.id}`)}
      text={r.nickname ? `Tên gợi nhớ: ${r.nickname}` : `${bankName(r.bank)} · ${maskAccount(r.accountNo)}`} />
  );
  const often = found.filter((r) => r.favourite);
  const others = found.filter((r) => !r.favourite);
  return (
    <Screen title="Người nhận đã lưu" refreshable footer={<Button Icon={Plus} onPress={() => router.push("/recipients/new")}>Thêm người nhận</Button>}>
      {!recipients ? <Card><Pending error={error} retry={() => mutate()} /></Card> : !recipients.length ? (
        <Card><Empty Icon={Users} title="Chưa lưu ai">Lưu người bạn hay chuyển để lần sau chỉ cần chọn tên.</Empty></Card>
      ) : (
        <>
          <Field label="Tìm người nhận" placeholder="Tên, số tài khoản hoặc ngân hàng" autoComplete="off" value={query} onChangeText={setQuery} right={<Search size={20} color={colors.ink3} />} />
          {!!often.length && <Card title="Hay chuyển">{often.map(row)}</Card>}
          {!!others.length && <Card title={often.length ? "Tất cả" : "Đã lưu"}>{others.map(row)}</Card>}
          {!found.length && <Card><Empty Icon={Search} title="Không tìm thấy ai">Thử tên hoặc số tài khoản khác.</Empty></Card>}
        </>
      )}
    </Screen>
  );
}
