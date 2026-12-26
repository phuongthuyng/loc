import { useState } from "react";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Screen, useBack } from "@/components/screen";
import { Card, Pending, Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import type { Profile } from "@/lib/types";

const TITLE = "Sửa email và địa chỉ";

export default function EditContact() {
  const { data, error, mutate } = useBank<Profile>("/profile");
  if (!data) return <Screen title={TITLE}><Card><Pending error={error} retry={mutate} /></Card></Screen>;
  return <Form profile={data} />;
}

function Form({ profile }: { profile: Profile }) {
  const back = useBack();
  const [email, setEmail] = useState(profile.email ?? "");
  const [address, setAddress] = useState(profile.address ?? "");
  const { busy, error, run } = useAction();
  const wrong = !!email.trim() && !/^\S+@\S+\.\S+$/.test(email.trim());
  const save = () => run(async () => {
    await bank("/profile", { method: "PUT", body: { email: email.trim(), address: address.trim() } });
    await reloadAll();
    back();
  });
  return (
    <Screen title={TITLE} footer={<Button busy={busy} disabled={wrong} onPress={save}>Lưu</Button>}>
      <Card style={{ gap: 16 }}>
        <Field label="Email" inputMode="email" autoCapitalize="none" autoComplete="email" autoCorrect={false} maxLength={100} value={email} onChangeText={setEmail} problem={wrong && "Email chưa đúng, ví dụ thuha@mail.example"} hint="Nhận sao kê và giấy xác nhận" />
        <Field label="Địa chỉ" autoComplete="street-address" maxLength={200} value={address} onChangeText={setAddress} hint="Nơi nhận thẻ cứng" />
      </Card>
      <Problem error={error} />
    </Screen>
  );
}
