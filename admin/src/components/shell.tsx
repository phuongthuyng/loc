import {
  BookOpenText, CircleHelp, History, LayoutGrid, LockKeyhole, LogOut, Menu, ReceiptText, RefreshCw, ShieldCheck, Store, UserRoundCheck, Users, X,
  type LucideIcon,
} from "lucide-react";
import { useEffect, useState, type ReactNode } from "react";
import { Link, NavLink } from "react-router";
import { initials } from "@/lib/format";
import { ROLES } from "@/lib/labels";
import { signOut, useMe } from "@/lib/session";
import type { Permission } from "@/lib/types";
import { Logo } from "./brand";
import { NoPermission } from "./failure";
import { Avatar } from "./ui";

/** Whoever may ask for something risky also has to see what became of it. */
const PROPOSERS: Permission[] = ["APPROVE", "HANDLE_DISPUTES", "RECONCILE", "SUSPEND_MERCHANTS"];

const PAGES: { href: string; name: string; icon: LucideIcon; needs?: Permission[] }[] = [
  { href: "/", name: "Tổng quan", icon: LayoutGrid },
  { href: "/reviews", name: "Duyệt hồ sơ", icon: UserRoundCheck, needs: ["REVIEW_CUSTOMERS", "REVIEW_MERCHANTS"] },
  { href: "/customers", name: "Khách hàng", icon: Users, needs: ["VIEW_TRANSACTIONS"] },
  { href: "/merchants", name: "Cửa hàng", icon: Store, needs: ["VIEW_MERCHANTS"] },
  { href: "/transfers", name: "Giao dịch", icon: ReceiptText, needs: ["VIEW_TRANSACTIONS"] },
  { href: "/journal", name: "Sổ cái", icon: BookOpenText, needs: ["VIEW_LEDGER"] },
  { href: "/disputes", name: "Tra soát", icon: CircleHelp, needs: ["HANDLE_DISPUTES"] },
  { href: "/approvals", name: "Chờ duyệt", icon: ShieldCheck, needs: PROPOSERS },
  { href: "/reconciliation", name: "Đối soát", icon: RefreshCw, needs: ["VIEW_RECONCILIATION"] },
  { href: "/audit", name: "Nhật ký", icon: History, needs: ["VIEW_AUDIT"] },
  { href: "/members", name: "Phân quyền", icon: LockKeyhole, needs: ["VIEW_STAFF"] },
];

const itemClass = "flex min-h-11 w-full items-center gap-3 rounded-md px-3 text-sm font-semibold";

export const Brand = () => (
  <span className="flex items-center gap-3"><Logo /><span className="rounded-sm bg-brand-soft px-2 py-0.5 text-caption font-semibold text-brand">Vận hành</span></span>
);

export function Shell({ children }: { children: ReactNode }) {
  const me = useMe();
  const [open, setOpen] = useState(false);
  return (
    <div className="min-h-dvh lg:pl-62">
      <a href="#content" className="sr-only focus:not-sr-only focus:absolute focus:z-50 focus:bg-white focus:p-3">Tới nội dung</a>
      <aside className="z-20 border-line bg-white max-lg:sticky max-lg:top-0 max-lg:border-b lg:fixed lg:inset-y-0 lg:left-0 lg:w-62 lg:border-r">
        <div className="flex items-center justify-between px-4 py-3 lg:px-8 lg:pt-7 lg:pb-6">
          <Link to="/" aria-label="Lộc Vận hành, về tổng quan"><Brand /></Link>
          <button type="button" aria-expanded={open} aria-controls="menu" aria-label={open ? "Đóng menu" : "Mở menu"} onClick={() => setOpen(!open)} className="-mr-2 p-2 lg:hidden">
            {open ? <X aria-hidden /> : <Menu aria-hidden />}
          </button>
        </div>
        <nav id="menu" aria-label="Chính" className={`px-4 pb-4 lg:flex lg:h-[calc(100%-92px)] lg:flex-col ${open ? "" : "max-lg:hidden"}`}>
          <ul className="space-y-1 overflow-y-auto">
            {PAGES.filter((page) => !page.needs || page.needs.some((p) => me.permissions.includes(p))).map(({ href, name, icon: Icon }) => (
              <li key={href}>
                <NavLink
                  to={href} end={href === "/"} onClick={() => setOpen(false)}
                  className={({ isActive }) => `${itemClass} ${isActive ? "bg-brand-soft text-brand" : "text-ink-2 hover:bg-page"}`}
                >
                  <Icon size={20} aria-hidden /> {name}
                </NavLink>
              </li>
            ))}
          </ul>
          <button type="button" onClick={() => void signOut()} className={`${itemClass} mt-auto shrink-0 text-ink-2 hover:bg-page`}>
            <LogOut size={20} aria-hidden /> Đăng xuất
          </button>
        </nav>
      </aside>
      <main id="content" className="mx-auto max-w-[1240px] px-4 py-6 sm:px-6 lg:px-10 lg:py-8">{children}</main>
    </div>
  );
}

/** @param needs a role with none of these permissions sees why the page is closed instead */
export function Page({ title, badge, action, needs, children }: {
  title: string; badge?: ReactNode; action?: ReactNode; needs?: Permission | "PROPOSER"; children: ReactNode;
}) {
  const me = useMe();
  const allowed = !needs || (needs === "PROPOSER" ? PROPOSERS : [needs]).some((p) => me.permissions.includes(p));
  useEffect(() => {
    document.title = `${title} · Lộc Vận hành`;
  }, [title]);
  return (
    <>
      <header className="mb-6 flex min-h-11 flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 flex-wrap items-center gap-3">
          <h1 className="min-w-0 text-h2 font-bold tracking-tight break-words lg:text-h1">{title}</h1>
          {allowed && badge}
        </div>
        <div className="flex flex-wrap items-center gap-4">
          {allowed && action}
          <div className="flex items-center gap-3 max-lg:hidden">
            <div className="text-right text-sm"><p className="font-semibold">{me.fullName}</p><p className="text-caption text-ink-2">{ROLES[me.role]}</p></div>
            <Avatar text={initials(me.fullName)} />
          </div>
        </div>
      </header>
      {allowed ? children : <NoPermission what={title.toLowerCase()} />}
    </>
  );
}

/** A wide column with a narrow one beside it. */
export const columns = "grid items-start gap-4 lg:gap-6 xl:grid-cols-[minmax(0,1fr)_minmax(0,380px)]";
export const stack = "grid min-w-0 gap-4 lg:gap-6";
export const tiles = "grid gap-4 sm:grid-cols-2 lg:gap-6";
