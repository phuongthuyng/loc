import { LockKeyhole } from "lucide-react";
import { useState } from "react";
import { useNavigate, useSearchParams } from "react-router";
import { mutate } from "swr";
import { Door } from "@/components/door";
import { Button, Field, Notice, Problem, useAction } from "@/components/ui";
import { api, post, useApi } from "@/lib/api";
import { ROLES } from "@/lib/labels";
import type { Role } from "@/lib/types";

type Person = { email: string; fullName: string; role: Role };

export function SignInPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [code, setCode] = useState("");
  const { busy, error, run } = useAction();
  const ended = params.has("ended");

  return (
    <Door
      title={ended ? "Phiên làm việc đã hết" : "Đăng nhập nhân viên"}
      text={ended && "Bạn không thao tác trong 15 phút nên Lộc đã đăng xuất. Đăng nhập lại để làm tiếp."}
    >
      <form
        className="space-y-4"
        onSubmit={(e) => {
          e.preventDefault();
          void run(async () => {
            await post("/auth/browser-sign-in", { email: email.trim(), password, code }).catch((reason) => {
              setCode("");
              throw reason;
            });
            await mutate("/me", undefined, { revalidate: false });
            const next = params.get("next") ?? "/";
            await navigate(/^\/(?![/\\])/.test(next) ? next : "/", { replace: true });
          });
        }}
      >
        <Field label="Email công việc" type="email" autoComplete="username" required value={email} onChange={(e) => setEmail(e.target.value)} />
        <Field label="Mật khẩu" type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
        <Field
          label="Mã xác thực 6 số" hint="Lấy trong ứng dụng xác thực" inputMode="numeric" autoComplete="one-time-code" maxLength={6} required
          value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
        />
        <Problem error={error} />
        <Button type="submit" className="w-full" busy={busy} disabled={!email || !password || code.length !== 6}>Đăng nhập</Button>
      </form>
      <Notice icon={<LockKeyhole size={18} aria-hidden />}>Mỗi lần đăng nhập và xem dữ liệu khách đều được ghi nhật ký.</Notice>
      <DemoStaff
        onChoose={async (person) => {
          setEmail(person.email);
          setCode((await api<{ code: string }>(`/auth/demo-code?email=${encodeURIComponent(person.email)}`)).code);
        }}
      />
    </Door>
  );
}

/** Only the trial version has these people. Nobody carries their phones, so the API shows their codes. */
function DemoStaff({ onChoose }: { onChoose: (person: Person) => Promise<void> }) {
  const { data } = useApi<Person[]>("/auth/demo-staff", { shouldRetryOnError: false, revalidateOnFocus: false });
  const { error, run } = useAction();
  if (!data) return null;
  return (
    <details className="text-sm">
      <summary className="cursor-pointer font-semibold text-brand">Bản dùng thử: chọn một nhân viên</summary>
      <p className="mt-2 text-caption text-ink-2">Email và mã xác thực được điền sẵn. Mật khẩu chung là LOC_DEMO_STAFF_PASSWORD trong tệp .env.</p>
      <ul className="mt-2 grid gap-1">
        {data.map((person) => (
          <li key={person.email}>
            <button type="button" onClick={() => void run(() => onChoose(person))} className="flex min-h-11 w-full items-center justify-between gap-3 rounded-sm px-3 text-left hover:bg-page">
              <span className="font-semibold">{person.fullName}</span><span className="text-ink-2">{ROLES[person.role]}</span>
            </button>
          </li>
        ))}
      </ul>
      <Problem error={error} />
    </details>
  );
}
