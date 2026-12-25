import { useState } from "react";
import { stack } from "@/components/shell";
import { Table } from "@/components/table";
import { Button, Dialog, Field, Loading, Panel, Problem, Select, useAction } from "@/components/ui";
import { bank, reloadAll } from "@/lib/api";
import { phone as formatPhone } from "@/lib/format";
import { may, ROLES, type Permission } from "@/lib/orders";
import type { ShopMember, ShopRole } from "@/lib/types";
import { useShop, useShopData } from "@/lib/use-shop";

const INVITED: ShopRole[] = ["STAFF", "ACCOUNTANT", "MANAGER"];
const TASKS: [string, Permission | null][] = [
  ["Xem giao dịch", null],
  ["Tạo link thanh toán", "CREATE_PAYMENT"],
  ["Hoàn tiền", "REFUND"],
  ["Xem tiền về", "VIEW_SETTLEMENTS"],
  ["Khoá API, nhân viên, tài khoản nhận tiền", "MANAGE"],
];

export function Members() {
  const { shop } = useShop();
  const { data: members, error } = useShopData<ShopMember[]>(`/merchants/${shop.id}/members`);
  const [removing, setRemoving] = useState<ShopMember | null>(null);
  const { busy, error: failure, run } = useAction();
  return (
    <div className={stack}>
      <Panel title="Nhân viên cửa hàng">
        <Problem error={error} />
        {!members ? !error && <Loading /> : (
          <Table rows={members} id={({ id }) => id} columns={[
            { name: "Họ tên", cell: (member) => member.name },
            { name: "Số điện thoại", hide: "sm", cell: (member) => formatPhone(member.phone) },
            { name: "Vai trò", cell: (member) => ROLES[member.role] },
            { name: "Quyền vào", right: true, cell: (member) => member.role === "OWNER" ? "Luôn có" : <button type="button" aria-label={`Bỏ quyền của ${member.name}`} onClick={() => setRemoving(member)} className="min-h-9 font-semibold text-negative hover:underline">Bỏ quyền</button> },
          ]} />
        )}
      </Panel>
      <Invite />
      <Panel title="Vai trò được làm gì">
        <Table rows={TASKS} id={([name]) => name} columns={[
          { name: "Quyền", cell: ([name]) => name },
          ...INVITED.toReversed().map((role) => ({ name: ROLES[role], cell: ([, permission]: (typeof TASKS)[number]) => (!permission || may(role, permission) ? "Có" : "Không") })),
        ]} />
      </Panel>
      {removing && (
        <Dialog title={`Bỏ quyền của ${removing.name}?`} onClose={() => setRemoving(null)}>
          <p className="mb-4 text-sm text-ink-2">Người này không vào được cửa hàng nữa. Tài khoản cá nhân của họ không đổi, và bạn thêm lại được.</p>
          <Problem error={failure} />
          <Button className="mt-4 w-full" variant="danger" busy={busy} onClick={() => run(async () => {
            await bank(`/merchants/${shop.id}/members/${removing.id}`, { method: "DELETE" });
            await reloadAll();
            setRemoving(null);
          })}>Bỏ quyền</Button>
        </Dialog>
      )}
    </div>
  );
}

function Invite() {
  const { shop } = useShop();
  const [phone, setPhone] = useState("");
  const [role, setRole] = useState<ShopRole>("STAFF");
  const { busy, error, run } = useAction();
  return (
    <Panel title="Thêm nhân viên">
      <form className="space-y-4" onSubmit={(e) => {
        e.preventDefault();
        void run(async () => {
          await bank(`/merchants/${shop.id}/members`, { method: "POST", body: { phone, role } });
          await reloadAll();
          setPhone("");
        });
      }}>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Số điện thoại" type="tel" inputMode="tel" autoComplete="off" maxLength={14} value={phone} onChange={(e) => setPhone(e.target.value.replace(/\D/g, ""))} hint="Người này cần có tài khoản Lộc" />
          <Select label="Vai trò" value={role} onChange={(value) => setRole(value as ShopRole)} options={INVITED.map((code) => [code, ROLES[code]])} />
        </div>
        <Problem error={error} />
        <Button type="submit" busy={busy} disabled={!/^0\d{9}$/.test(phone)}>Thêm vào cửa hàng</Button>
      </form>
    </Panel>
  );
}
