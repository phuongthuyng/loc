import { useState } from "react";
import { Button, Field, PinField, Problem, Select, useAction } from "@/components/ui";
import { bank, reloadAll } from "@/lib/api";
import { BANKS } from "@/lib/labels";
import type { Shop } from "@/lib/types";

const OTHER_BANKS = Object.entries(BANKS).filter(([code]) => code !== "LOC");

export function PayoutForm({ shop, action, onSaved }: { shop: Shop; action: string; onSaved: () => void }) {
  const now = shop.payoutAccount;
  const [code, setCode] = useState(now?.bank ?? OTHER_BANKS[0]![0]);
  const [accountNo, setAccountNo] = useState(now?.accountNo ?? "");
  const [name, setName] = useState(now?.name ?? "");
  const [pin, setPin] = useState("");
  const { busy, error, run } = useAction();
  return (
    <form className="space-y-4" onSubmit={(e) => {
      e.preventDefault();
      void run(async () => {
        try {
          await bank(`/merchants/${shop.id}/payout-account`, { method: "PUT", body: { bank: code, accountNo, name: name.trim(), pin } });
        } catch (reason) {
          setPin("");
          throw reason;
        }
        await reloadAll();
        onSaved();
      });
    }}>
      <Select label="Ngân hàng" value={code} onChange={setCode} options={OTHER_BANKS} />
      <Field label="Số tài khoản" inputMode="numeric" autoComplete="off" maxLength={19} value={accountNo} onChange={(e) => setAccountNo(e.target.value.replace(/\D/g, ""))} />
      <Field
        label="Tên chủ tài khoản" autoComplete="off" maxLength={100} value={name} onChange={(e) => setName(e.target.value.toUpperCase())}
        hint={shop.representative ? `Phải trùng với người đại diện: ${shop.representative}` : undefined}
      />
      <PinField value={pin} onChange={setPin} hint="Mã PIN của tài khoản Lộc bạn đang dùng" />
      <Problem error={error} />
      <Button type="submit" busy={busy} disabled={accountNo.length < 6 || !name.trim() || pin.length !== 6}>{action}</Button>
    </form>
  );
}
