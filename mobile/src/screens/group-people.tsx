import { useState } from "react";
import { Button } from "@/components/button";
import { Field } from "@/components/field";
import { Problem } from "@/components/ui";
import { useAction } from "@/hooks/use-action";
import { useBank } from "@/lib/api";
import { isPhone, phone as withSpaces } from "@/lib/format";

export type Person = { phone?: string; name: string };

/** Finds a customer by phone number. Whoever does not use Lộc is added by name alone. */
export function PersonForm({ onAdd }: { onAdd: (person: Person) => Promise<unknown> | void }) {
  const [text, setText] = useState("");
  const { busy, error, run } = useAction();
  const digits = text.replace(/\D/g, "");
  const byPhone = /^[\d\s]+$/.test(text) && !!digits;
  const { data: found, error: unknown } = useBank<{ name: string }>(byPhone && isPhone(digits) ? `/wallet/receivers/${digits}` : null, { shouldRetryOnError: false });
  const ready = byPhone ? !!found : text.trim().length > 1;
  return (
    <>
      <Field label="Số điện thoại hoặc tên" autoComplete="off" maxLength={60} value={byPhone ? withSpaces(digits.slice(0, 10)) : text} onChangeText={setText}
        hint={found && byPhone ? `${found.name}, đang dùng Lộc` : "Người chưa có Lộc thì chỉ cần gõ tên"} problem={byPhone && !!unknown && "Số này chưa dùng Lộc. Gõ tên để thêm vào nhóm."} />
      <Problem error={error} />
      <Button variant="outline" disabled={!ready} busy={busy} onPress={() => void run(async () => {
        await onAdd(byPhone ? { phone: digits, name: found!.name } : { name: text.trim() });
        setText("");
      })}>Thêm người này</Button>
    </>
  );
}
