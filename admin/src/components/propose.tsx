import { ReasonDialog, useToast } from "./ui";
import { post, reloadAll } from "@/lib/api";
import type { ReactNode } from "react";

/** Sends a request that another employee has to agree to. */
export function ProposeDialog({ title, text, path, body, done = "Đã gửi, chờ Quản trị duyệt", ...rest }: {
  title: string; text: ReactNode; path: string; body: (reason: string) => object; done?: string; action?: string; danger?: boolean; label?: string;
  children?: ReactNode; onClose: () => void;
}) {
  const toast = useToast();
  return (
    <ReasonDialog
      title={title} text={text} action="Gửi yêu cầu" {...rest}
      onSubmit={async (reason) => {
        await post(path, body(reason));
        toast(done);
        await reloadAll();
      }}
    />
  );
}
