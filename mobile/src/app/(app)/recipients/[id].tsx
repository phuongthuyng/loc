import { useLocalSearchParams, useRouter } from "expo-router";
import { useState } from "react";
import { Button } from "@/components/button";
import { Confirm } from "@/components/confirm";
import { Field } from "@/components/field";
import { Pencil, Plus } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Card, Facts, Pending, Problem, Row, Switch, Tile } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { bank, reloadAll, useBank } from "@/lib/api";
import { shortTime } from "@/lib/format";
import { bankName } from "@/lib/labels";
import type { RecipientDetail } from "@/lib/types";

export default function RecipientPage() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data, error, mutate } = useBank<RecipientDetail>(`/recipients/${id}`);
  const [nickname, setNickname] = useState<string | null>(null);
  const [removing, setRemoving] = useState(false);
  const { busy, error: failure, run } = useAction();
  if (!data) return <Screen title="Người nhận"><Card><Pending error={error} retry={() => mutate()} /></Card></Screen>;

  const { recipient: r, changes } = data;
  const change = (body: { nickname: string | null; favourite: boolean }) => run(async () => {
    await bank(`/recipients/${id}`, { method: "PUT", body });
    setNickname(null);
    await reloadAll();
  });
  return (
    <Screen title="Người nhận" footer={
      <>
        <Button onPress={() => router.push({ pathname: "/transfer/send", params: { bank: r.bank, accountNo: r.accountNo, name: r.name } })}>Chuyển tiền</Button>
        <Button variant="outline" onPress={() => setRemoving(true)}>Xoá người nhận</Button>
      </>
    }>
      <Card><Facts items={[["Tên", r.name], ["Ngân hàng", bankName(r.bank)], ["Số tài khoản", r.accountNo], ["Tên gợi nhớ", r.nickname ?? "Không có"]]} /></Card>
      <Card>
        <Row title="Hay chuyển" text="Hiện ở đầu danh sách" right={<Switch label="Hay chuyển" value={r.favourite} disabled={busy} onChange={(favourite) => void change({ nickname: r.nickname, favourite })} />} />
        {nickname === null ? <Row title="Đổi tên gợi nhớ" onPress={() => setNickname(r.nickname ?? "")} /> : (
          <>
            <Field label="Tên gợi nhớ" autoFocus autoComplete="off" maxLength={50} value={nickname} onChangeText={setNickname} />
            <Button small busy={busy} onPress={() => void change({ nickname: nickname.trim() || null, favourite: r.favourite })}>Lưu</Button>
          </>
        )}
      </Card>
      <Problem error={!removing && failure} />
      <Card title="Lịch sử thay đổi">
        {changes.map((c, i) => (
          <Row key={i} left={<Tile Icon={c.action === "ADDED" ? Plus : Pencil} tone="brand" size={36} />} title={c.action === "ADDED" ? "Thêm người nhận" : "Sửa thông tin"}
            text={[shortTime(c.createdAt), c.device, c.action === "ADDED" && "đã xác thực PIN"].filter(Boolean).join(", ")} />
        ))}
      </Card>
      {removing && (
        <Confirm title={`Xoá ${r.nickname ?? r.name}?`} action="Xoá người nhận" busy={busy} error={failure} onClose={() => setRemoving(false)} onConfirm={() => run(async () => {
          await bank(`/recipients/${id}`, { method: "DELETE" });
          setRemoving(false);
          router.dismissTo("/recipients");
          void reloadAll();
        })}>Các lệnh chuyển trước đây không bị ảnh hưởng. Muốn chuyển lại, bạn nhập số tài khoản hoặc lưu lại lần nữa.</Confirm>
      )}
    </Screen>
  );
}
