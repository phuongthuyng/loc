"use client";

import { ArrowUpRight, Bell, ChartPie, CreditCard, House, LogOut, Menu, ReceiptText, ShieldCheck, Sprout, Store, Users, Wallet, X, type LucideIcon } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState, type ReactNode } from "react";
import { request, useBank } from "@/lib/api";
import { initials } from "@/lib/format";
import { useIdleLogOut } from "@/lib/use-idle-log-out";
import { useAccount } from "@/lib/use-statement";
import { Logo } from "./brand";
import { Avatar } from "./ui";

export type NavPage = readonly [href: string, name: string, icon: LucideIcon];

const PAGES: NavPage[] = [
  ["/overview", "Tổng quan", House],
  ["/account", "Tài khoản", Wallet],
  ["/transfer", "Chuyển tiền", ArrowUpRight],
  ["/transactions", "Giao dịch", ReceiptText],
  ["/cards", "Thẻ", CreditCard],
  ["/savings", "Tiết kiệm", Sprout],
  ["/spending", "Chi tiêu", ChartPie],
  ["/recipients", "Người nhận", Users],
  ["/security", "Bảo mật", ShieldCheck],
];

const itemClass = "flex min-h-11 w-full items-center gap-3 rounded-md px-3 text-sm font-semibold";

export const Shell = ({ children }: { children: ReactNode }) => (
  <Frame home="/overview" pages={PAGES} other={["/shop", "Cửa hàng của tôi", Store]}>{children}</Frame>
);

export async function logOut(to = "/login") {
  await request("/api/session", { method: "DELETE" }).catch(() => undefined);
  // A full page load also drops everything about this customer from memory.
  window.location.replace(to);
}

const leaveIdle = () => void logOut("/login?ended=1");

/** Sends people whose session has ended to the login and brings them back afterwards. */
export function useSignedIn() {
  const pathname = usePathname();
  const { error } = useAccount();
  const signedOut = error?.status === 401;

  useEffect(() => {
    if (signedOut) window.location.replace(`/login?ended=1&next=${encodeURIComponent(pathname)}`);
  }, [signedOut, pathname]);
}

const isCurrent = (href: string, home: string, pathname: string) =>
  pathname === href || (href !== home && pathname.startsWith(`${href}/`)) || (href === "/overview" && pathname === "/receive");

/** @param other the way to the other side of the product: a person's own money, or their shop */
export function Frame({ home, tag, pages, other, top, children }: {
  home: string; tag?: string; pages: NavPage[]; other: NavPage; top?: ReactNode; children: ReactNode;
}) {
  const pathname = usePathname();
  const [open, setOpen] = useState(false);
  const [otherHref, otherName, OtherIcon] = other;
  useSignedIn();
  // Whoever waits for an approval is looking at the phone.
  useIdleLogOut(leaveIdle, pathname.startsWith("/transfer/approve/"));

  return (
    <div className="min-h-dvh bg-page lg:pl-62">
      <a href="#content" className="sr-only focus:not-sr-only focus:absolute focus:z-50 focus:bg-white focus:p-3">Tới nội dung</a>
      <aside className="no-print z-20 border-line bg-white max-lg:sticky max-lg:top-0 max-lg:border-b lg:fixed lg:inset-y-0 lg:left-0 lg:w-62 lg:border-r">
        <div className="flex items-center justify-between px-4 py-3 lg:px-8 lg:pt-7 lg:pb-8">
          <Link href={home} aria-label="Lộc, về tổng quan" className="flex items-center gap-3"><Logo />{tag && <span className="rounded-sm bg-brand-soft px-2 py-0.5 text-caption font-semibold text-brand">{tag}</span>}</Link>
          <button type="button" aria-expanded={open} aria-controls="menu" aria-label={open ? "Đóng menu" : "Mở menu"} onClick={() => setOpen(!open)} className="-mr-2 p-2 lg:hidden">
            {open ? <X aria-hidden /> : <Menu aria-hidden />}
          </button>
        </div>
        <nav id="menu" aria-label="Chính" className={`px-4 pb-4 lg:flex lg:h-[calc(100%-100px)] lg:flex-col ${open ? "" : "max-lg:hidden"}`}>
          {top}
          <ul className="space-y-1 overflow-y-auto">
            {pages.map(([href, name, Icon]) => {
              const current = isCurrent(href, home, pathname);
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
          <Link href={otherHref} className={`${itemClass} mt-auto shrink-0 text-ink-2 hover:bg-page`}><OtherIcon size={20} aria-hidden /> {otherName}</Link>
          <button type="button" onClick={() => void logOut()} className={`${itemClass} shrink-0 text-ink-2 hover:bg-page`}>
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
  const shop = usePathname().startsWith("/shop");
  return (
    <header className="mb-6 flex min-h-11 flex-wrap items-center justify-between gap-3">
      <div className="flex min-w-0 flex-wrap items-center gap-3">
        <h1 className="min-w-0 text-h2 font-bold tracking-tight break-words lg:text-h1">{children}</h1>
        {badge}
      </div>
      <div className="flex flex-wrap items-center gap-3">
        {action}
        {!shop && <NewsLink />}
        {account && !(shop && action) && <Link href="/account" aria-label={`Tài khoản của ${account.ownerName}`} className="rounded-full max-lg:hidden"><Avatar text={initials(account.ownerName)} tone="accent" /></Link>}
      </div>
    </header>
  );
}

function NewsLink() {
  const { data } = useBank<{ count: number }>("/notifications/unread", { refreshInterval: 30_000 });
  const count = data?.count ?? 0;
  return (
    <Link href="/notifications" aria-label={count ? `Thông báo, ${count} tin mới` : "Thông báo"} className="no-print relative grid size-11 place-items-center rounded-md border border-line bg-white hover:bg-page">
      <Bell size={20} aria-hidden />
      {count > 0 && <span className="absolute top-2 right-2 size-2.5 rounded-full bg-negative" />}
    </Link>
  );
}

/** A wide column with a narrow one beside it. */
export const columns = "grid items-start gap-4 lg:gap-6 xl:grid-cols-[minmax(0,1fr)_minmax(0,400px)]";
export const stack = "grid min-w-0 gap-4 lg:gap-6";
