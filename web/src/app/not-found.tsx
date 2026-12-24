import { Logo } from "@/components/brand";
import { ButtonLink } from "@/components/ui";

export default function NotFound() {
  return (
    <main className="mx-auto flex min-h-dvh max-w-md flex-col items-center justify-center gap-4 px-5 text-center">
      <Logo />
      <h1 className="text-h2 font-bold">Không có trang này</h1>
      <p className="text-sm text-ink-2">Đường link có thể đã cũ hoặc gõ thiếu.</p>
      <ButtonLink href="/">Về trang chủ</ButtonLink>
    </main>
  );
}
