"use client";

import {
  ArrowUpRight, ChartPie, CreditCard, House, LogOut, Menu, ReceiptText, Sprout, Wallet, X, type LucideIcon,
} from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState, type ReactNode } from "react";
import { request } from "@/lib/api";
import { initials } from "@/lib/format";
import { useAccount } from "@/lib/use-statement";
import { Logo } from "./brand";
import { Avatar } from "./ui";

const PAGES: [string, string, LucideIcon][] = [
  ["/overview", "Tổng quan", House],
  ["/account", "Tài khoản", Wallet],
  ["/transfer", "Chuyển tiền", ArrowUpRight],
  ["/transactions", "Giao dịch", ReceiptText],
  ["/cards", "Thẻ", CreditCard],
  ["/savings", "Tiết kiệm", Sprout],
  ["/spending", "Chi tiêu", ChartPie],
];

const itemClass = "flex min-h-11 w-full items-center gap-3 rounded-md px-3 text-sm font-semibold";

export function Shell({ children }: { children: ReactNode }) {
  const pathname = usePathname();
  const [open, setOpen] = useState(false);
  const { error } = useAccount();
  const signedOut = error?.status === 401;

  useEffect(() => {
    if (signedOut) window.location.replace(`/login?ended=1&next=${encodeURIComponent(pathname)}`);
  }, [signedOut, pathname]);

  const logOut = async () => {
    await request("/api/session", { method: "DELETE" }).catch(() => undefined);
    // A full page load also drops everything about this customer from memory.
    window.location.replace("/login");
  };

  return (
    <div className="min-h-dvh bg-page lg:pl-62">
      <a href="#content" className="sr-only focus:not-sr-only focus:absolute focus:z-50 focus:bg-white focus:p-3">Tới nội dung</a>
      <aside className="no-print z-20 border-line bg-white max-lg:sticky max-lg:top-0 max-lg:border-b lg:fixed lg:inset-y-0 lg:left-0 lg:w-62 lg:border-r">
        <div className="flex items-center justify-between px-4 py-3 lg:px-8 lg:pt-7 lg:pb-8">
          <Link href="/overview" aria-label="Lộc, về tổng quan"><Logo /></Link>
          <button type="button" aria-expanded={open} aria-controls="menu" aria-label={open ? "Đóng menu" : "Mở menu"} onClick={() => setOpen(!open)} className="-mr-2 p-2 lg:hidden">
            {open ? <X aria-hidden /> : <Menu aria-hidden />}
          </button>
        </div>
        <nav id="menu" aria-label="Chính" className={`px-4 pb-4 lg:flex lg:h-[calc(100%-100px)] lg:flex-col ${open ? "" : "max-lg:hidden"}`}>
          <ul className="space-y-1 overflow-y-auto">
            {PAGES.map(([href, name, Icon]) => {
              const current = pathname === href || pathname.startsWith(`${href}/`) || (href === "/overview" && pathname === "/receive");
              return (
                <li key={href}>
                  <Link
                    href={href} aria-current={current ? "page" : undefined} onClick={() => setOpen(false)}
                    className={`${itemClass} ${current ? "bg-brand-soft text-brand" : "text-ink-2 hover:bg-page"}`}
                  >
                    <Icon size={20} aria-hidden /> {name}
                  </Link>
                </li>
              );
            })}
          </ul>
          <button type="button" onClick={logOut} className={`${itemClass} mt-auto shrink-0 text-ink-2 hover:bg-page`}>
            <LogOut size={20} aria-hidden /> Đăng xuất
          </button>
        </nav>
      </aside>
      <main id="content" className="mx-auto max-w-[1240px] px-4 py-6 sm:px-6 lg:px-10 lg:py-8">{children}</main>
    </div>
  );
}

export function PageTitle({ children, badge, action }: { children: ReactNode; badge?: ReactNode; action?: ReactNode }) {
  const { data: account } = useAccount();
  return (
    <header className="mb-6 flex min-h-11 flex-wrap items-center justify-between gap-3">
      <div className="flex min-w-0 flex-wrap items-center gap-3">
        <h1 className="min-w-0 text-h2 font-bold tracking-tight break-words lg:text-h1">{children}</h1>
        {badge}
      </div>
      {action ?? (account && <Link href="/account" aria-label={`Tài khoản của ${account.ownerName}`} className="rounded-full max-lg:hidden"><Avatar text={initials(account.ownerName)} tone="accent" /></Link>)}
    </header>
  );
}

/** A wide column with a narrow one beside it. */
export const columns = "grid items-start gap-4 lg:gap-6 xl:grid-cols-[minmax(0,1fr)_minmax(0,400px)]";
export const stack = "grid min-w-0 gap-4 lg:gap-6";
