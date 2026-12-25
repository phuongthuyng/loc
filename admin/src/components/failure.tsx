import { CloudOff, LockKeyhole } from "lucide-react";
import { reloadAll, type ApiError } from "@/lib/api";
import { errorText } from "@/lib/errors";
import { Button, ButtonLink } from "./ui";

export function LoadFailure({ error }: { error: ApiError }) {
  if (error.status === 403) return <NoPermission what="phần này" />;
  return (
    <div role="alert" className="mx-auto max-w-md py-10 text-center">
      <CloudOff className="mx-auto mb-4 text-ink-3" size={32} aria-hidden />
      <h2 className="font-semibold">Chưa tải được dữ liệu</h2>
      <p className="mt-2 mb-5 text-sm text-ink-2">{error.status === 0 || error.status >= 500 ? "Máy chủ chưa trả lời. Đừng duyệt hay hoàn tiền lúc này." : errorText(error)}</p>
      <Button variant="outline" onClick={() => void reloadAll()}>Thử lại</Button>
    </div>
  );
}

export const NoPermission = ({ what }: { what: string }) => (
  <div className="mx-auto max-w-md py-16 text-center">
    <LockKeyhole className="mx-auto mb-4 text-brand" size={32} aria-hidden />
    <h2 className="text-h3 font-semibold">Bạn không có quyền xem {what}</h2>
    <p className="mt-2 mb-6 text-sm text-ink-2">Vai trò của bạn không gồm phần này. Cần dùng cho công việc thì nhờ Quản trị đổi vai trò.</p>
    <ButtonLink to="/">Về tổng quan</ButtonLink>
    <p className="mt-6 text-caption text-ink-3">Mã lỗi 403</p>
  </div>
);
