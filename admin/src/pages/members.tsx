import { useState } from "react";
import { LoadFailure } from "@/components/failure";
import { ProposeDialog } from "@/components/propose";
import { Page } from "@/components/shell";
import { Table } from "@/components/table";
import { Badge, Button, Chips, Choices, Facts, Field, Loading, Panel } from "@/components/ui";
import { useApi } from "@/lib/api";
import { shortTime } from "@/lib/format";
import { ROLES, type Label } from "@/lib/labels";
import { useMay, useMe } from "@/lib/session";
import type { Member, Permission, Role } from "@/lib/types";

/** @param second another employee has to agree before it happens */
const RIGHTS: { permission: Permission; name: string; second?: boolean }[] = [
  { permission: "VIEW_TRANSACTIONS", name: "Xem giao dịch và khách hàng" },
  { permission: "VIEW_MERCHANTS", name: "Xem cửa hàng" },
  { permission: "REVIEW_CUSTOMERS", name: "Duyệt hồ sơ khách hàng" },
  { permission: "ASK_IDENTITY", name: "Yêu cầu định danh lại" },
  { permission: "REVIEW_MERCHANTS", name: "Duyệt hồ sơ cửa hàng" },
  { permission: "SUSPEND_MERCHANTS", name: "Tạm khoá cửa hàng", second: true },
  { permission: "VIEW_LEDGER", name: "Xem sổ cái" },
  { permission: "VIEW_RECONCILIATION", name: "Xem đối soát" },
  { permission: "RECONCILE", name: "Xử lý dòng lệch", second: true },
  { permission: "VIEW_SETTLEMENTS", name: "Xem tiền về cửa hàng" },
  { permission: "HOLD_SETTLEMENTS", name: "Giữ tiền về" },
  { permission: "MANAGE_SETTLEMENTS", name: "Trả và điều chỉnh tiền", second: true },
  { permission: "HANDLE_DISPUTES", name: "Tra soát và hoàn tác", second: true },
  { permission: "APPROVE", name: "Duyệt lần hai" },
  { permission: "VIEW_STAFF", name: "Xem nhân viên" },
  { permission: "MANAGE_STAFF", name: "Mời và đổi vai trò", second: true },
  { permission: "VIEW_AUDIT", name: "Xem nhật ký" },
];

type Roles = Record<Role, Permission[]>;

const STATUS: Record<Member["status"], Label> = {
  ACTIVE: { text: "Đang làm việc", tone: "positive" },
  INVITED: { text: "Đã mời", tone: "warning" },
  LOCKED: { text: "Đã khoá", tone: "negative" },
};

const roleOptions = (Object.keys(ROLES) as Role[]).map((value) => ({ value, name: ROLES[value] }));

export function MembersPage() {
  const manage = useMay()("MANAGE_STAFF");
  const me = useMe();
  const [tab, setTab] = useState<"ROLES" | "PEOPLE">("PEOPLE");
  const [inviting, setInviting] = useState(false);
  const [changing, setChanging] = useState<Member>();
  const [locking, setLocking] = useState<Member>();
  const members = useApi<Member[]>("/members");
  const roles = useApi<Roles>("/roles");
  return (
    <Page title="Phân quyền" needs="VIEW_STAFF" action={manage && <Button onClick={() => setInviting(true)}>Mời nhân viên</Button>}>
      <Panel>
        <Chips label="Xem theo" value={tab} onChange={setTab} options={[["ROLES", "Vai trò"], ["PEOPLE", members.data ? `Nhân viên, ${members.data.length}` : "Nhân viên"]]} />
        {tab === "ROLES" ? roles.data ? <Matrix roles={roles.data} /> : roles.error ? <LoadFailure error={roles.error} /> : <Loading /> : (
          <Table
            rows={members.data} error={members.error} id={(member) => member.id} empty="Chưa có nhân viên nào."
            columns={[
              { name: "Nhân viên", cell: (member) => <>{member.fullName}<span className="block text-caption font-normal text-ink-2">{member.email}</span></> },
              { name: "Vai trò", cell: (member) => ROLES[member.role] },
              { name: "Lần cuối đăng nhập", hide: "md", cell: (member) => (member.lastSignInAt ? shortTime(member.lastSignInAt) : "Chưa lần nào") },
              { name: "Trạng thái", hide: "sm", cell: (member) => <Badge label={STATUS[member.status]} /> },
              ...(manage ? [{
                name: "Thao tác", right: true,
                cell: (member: Member) => member.status === "ACTIVE" && member.id !== me.id && (
                  <span className="inline-flex gap-1 max-sm:flex-col">
                    <button type="button" aria-label={`Đổi vai trò của ${member.fullName}`} onClick={() => setChanging(member)} className="min-h-9 rounded-sm px-2 font-semibold text-brand hover:bg-brand-soft">Đổi vai trò</button>
                    <button type="button" aria-label={`Khoá ${member.fullName}`} onClick={() => setLocking(member)} className="min-h-9 rounded-sm px-2 font-semibold text-negative hover:bg-negative-soft">Khoá</button>
                  </span>
                ),
              }] : []),
            ]}
          />
        )}
      </Panel>
      {inviting && <Invite onClose={() => setInviting(false)} />}
      {changing && <ChangeRole member={changing} roles={roles.data} onClose={() => setChanging(undefined)} />}
      {locking && (
        <ProposeDialog
          title={`Khoá ${locking.fullName}`} text="Có hiệu lực ngay và người này bị đăng xuất. Trang này chưa có nút mở khoá lại." danger action="Khoá ngay" done="Đã khoá"
          path={`/members/${locking.id}/lock`} body={(reason) => ({ reason })} onClose={() => setLocking(undefined)}
        />
      )}
    </Page>
  );
}

function Matrix({ roles }: { roles: Roles }) {
  return (
    <div className="overflow-x-auto" tabIndex={0} role="region" aria-label="Bảng quyền theo vai trò">
      <table className="w-full min-w-[860px] border-separate border-spacing-0 text-sm">
        <thead>
          <tr className="text-caption text-ink-2">
            <th scope="col" className="rounded-l-sm bg-page px-4 py-2.5 text-left font-medium">Quyền</th>
            {roleOptions.map(({ value, name }) => <th key={value} scope="col" className="bg-page px-3 py-2.5 text-center font-medium last:rounded-r-sm">{name}</th>)}
          </tr>
        </thead>
        <tbody>
          {RIGHTS.map(({ permission, name, second }) => (
            <tr key={permission} className="group">
              <th scope="row" className="border-b border-subtle px-4 py-3 text-left font-semibold group-last:border-0">{name}</th>
              {roleOptions.map(({ value }) => (
                <td key={value} className="border-b border-subtle px-3 py-3 text-center text-ink-2 group-last:border-0">
                  {!roles[value].includes(permission) ? <span className="text-ink-3">Không</span> : second ? "Cần người duyệt" : <span className="font-semibold text-positive">Có</span>}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function ChangeRole({ member, roles, onClose }: { member: Member; roles?: Roles; onClose: () => void }) {
  const others = roleOptions.filter(({ value }) => value !== member.role);
  const [role, setRole] = useState<Role>(others.at(-1)!.value);
  const names = (list: typeof RIGHTS) => list.map((right) => right.name).join(", ") || "Không có";
  const has = (of: Role, permission: Permission) => roles?.[of].includes(permission);
  return (
    <ProposeDialog
      title={`Đổi vai trò ${member.fullName}`} text={`Đang là ${ROLES[member.role]}. Một Quản trị khác phải duyệt, rồi người này đăng nhập lại.`}
      path={`/members/${member.id}/role-change`} body={(reason) => ({ role, reason })} onClose={onClose}
    >
      <Choices label="Vai trò mới" value={role} onChange={setRole} options={others} />
      {roles && (
        <div>
          <p className="text-sm font-semibold">Quyền sẽ đổi</p>
          <Facts
            items={[
              ["Có thêm", names(RIGHTS.filter(({ permission }) => has(role, permission) && !has(member.role, permission)))],
              ["Mất đi", names(RIGHTS.filter(({ permission }) => !has(role, permission) && has(member.role, permission)))],
            ]}
          />
        </div>
      )}
    </ProposeDialog>
  );
}

function Invite({ onClose }: { onClose: () => void }) {
  const [email, setEmail] = useState("");
  const [fullName, setFullName] = useState("");
  const [role, setRole] = useState<Role>("SUPPORT");
  return (
    <ProposeDialog
      title="Mời nhân viên" text="Quản trị khác duyệt xong thì mã mời mới hiện ra." path="/members"
      body={(reason) => ({ email: email.trim(), fullName: fullName.trim(), role, reason })} onClose={onClose}
    >
      <Field label="Họ và tên" required maxLength={100} value={fullName} onChange={(e) => setFullName(e.target.value)} />
      <Field label="Email công việc" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
      <Choices label="Vai trò" value={role} onChange={setRole} options={roleOptions} />
    </ProposeDialog>
  );
}
