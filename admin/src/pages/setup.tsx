import QRCode from "qrcode";
import { useEffect, useState } from "react";
import { useSearchParams } from "react-router";
import { Door } from "@/components/door";
import { Button, ButtonLink, Field, Problem, useAction } from "@/components/ui";
import { post } from "@/lib/api";

type Authenticator = { secret: string; uri: string };

const SHORTEST = 12;

/** Where an invited employee chooses a password and connects their phone. */
export function SetupPage() {
  const [params] = useSearchParams();
  const [email, setEmail] = useState(params.get("email") ?? "");
  const [code, setCode] = useState("");
  const [password, setPassword] = useState("");
  const [authenticator, setAuthenticator] = useState<Authenticator>();
  const { busy, error, run } = useAction();

  if (authenticator) return <Connect {...authenticator} />;
  return (
    <Door title="Bắt đầu dùng Lộc Vận hành" text="Nhập mã mời mà Quản trị gửi cho bạn, rồi đặt mật khẩu.">
      <form
        className="space-y-4"
        onSubmit={(e) => {
          e.preventDefault();
          void run(async () => setAuthenticator(await post<Authenticator>("/auth/setup", { email: email.trim(), code: code.trim(), password })));
        }}
      >
        <Field label="Email công việc" type="email" autoComplete="username" required value={email} onChange={(e) => setEmail(e.target.value)} />
        <Field label="Mã mời" autoComplete="off" required value={code} onChange={(e) => setCode(e.target.value)} />
        <Field
          label="Mật khẩu mới" type="password" autoComplete="new-password" minLength={SHORTEST} hint={`Ít nhất ${SHORTEST} ký tự`} required
          value={password} onChange={(e) => setPassword(e.target.value)}
        />
        <Problem error={error} />
        <Button type="submit" className="w-full" busy={busy} disabled={!email || !code || password.length < SHORTEST}>Tiếp tục</Button>
      </form>
    </Door>
  );
}

function Connect({ secret, uri }: Authenticator) {
  const [image, setImage] = useState("");
  useEffect(() => {
    void QRCode.toDataURL(uri, { width: 440, margin: 1 }).then(setImage);
  }, [uri]);
  return (
    <Door title="Nối ứng dụng xác thực" text="Quét mã này bằng Google Authenticator hoặc ứng dụng tương tự. Mã chỉ hiện một lần.">
      {image && <img src={image} alt="Mã QR để nối ứng dụng xác thực" className="mx-auto size-55" />}
      <p className="text-sm text-ink-2">Không quét được thì nhập khoá này: <span className="font-semibold break-all text-ink">{secret}</span></p>
      <ButtonLink to="/sign-in" className="w-full">Đã nối, đăng nhập</ButtonLink>
    </Door>
  );
}
