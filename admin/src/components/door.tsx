import { useEffect, type ReactNode } from "react";
import { Brand } from "./shell";

/** The card on the pages in front of the sign-in. */
export function Door({ title, text, children }: { title: string; text?: ReactNode; children: ReactNode }) {
  useEffect(() => {
    document.title = `${title} · Lộc Vận hành`;
  }, [title]);
  return (
    <main className="grid min-h-dvh place-items-center p-4">
      <div className="w-full max-w-[440px] rounded-xl border border-line bg-white p-6 sm:p-8">
        <Brand />
        <h1 className="mt-6 text-h2 font-bold tracking-tight">{title}</h1>
        {text && <p className="mt-1 text-sm text-ink-2">{text}</p>}
        <div className="mt-5 space-y-4">{children}</div>
      </div>
    </main>
  );
}
