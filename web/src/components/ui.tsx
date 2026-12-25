"use client";

import { Info, X } from "lucide-react";
import Link from "next/link";
import {
  useEffect, useId, useRef, useState, type ButtonHTMLAttributes, type ComponentProps, type InputHTMLAttributes, type ReactNode,
} from "react";
import { errorText } from "@/lib/errors";
import type { Tone } from "@/lib/labels";
import { inWords, parseAmount } from "@/lib/money";

const cx = (...names: (string | false | undefined)[]) => names.filter(Boolean).join(" ");

const VARIANTS = {
  primary: "bg-brand text-white hover:bg-brand-hover",
  accent: "bg-accent text-on-accent hover:bg-accent-hover",
  soft: "bg-brand-soft text-brand hover:bg-white",
  outline: "border border-line-strong bg-white text-ink hover:bg-page",
  danger: "bg-negative text-white hover:bg-negative-hover",
};

type Look = { variant?: keyof typeof VARIANTS; size?: "md" | "lg" };

const buttonClass = ({ variant = "primary", size = "md" }: Look, className?: string) =>
  cx(
    "inline-flex items-center justify-center gap-2 rounded-md font-semibold whitespace-nowrap transition-colors disabled:cursor-not-allowed disabled:opacity-50",
    size === "lg" ? "min-h-13 px-6 text-base" : "min-h-11 px-4 text-sm",
    VARIANTS[variant],
    className,
  );

export function Button({ variant, size, busy, className, children, ...rest }: ButtonHTMLAttributes<HTMLButtonElement> & Look & { busy?: boolean }) {
  return (
    <button type="button" {...rest} disabled={rest.disabled || busy} aria-busy={busy} className={buttonClass({ variant, size }, className)}>
      {busy ? "Đang xử lý…" : children}
    </button>
  );
}

export function ButtonLink({ variant, size, className, ...rest }: ComponentProps<typeof Link> & Look & { className?: string }) {
  return <Link {...rest} className={buttonClass({ variant, size }, className)} />;
}

export function Panel({ title, action, className, children }: { title?: ReactNode; action?: ReactNode; className?: string; children: ReactNode }) {
  return (
    <section className={cx("min-w-0 rounded-lg border border-line bg-white p-4 sm:p-6", className)}>
      {title && (
        <div className="mb-4 flex min-h-6 items-center justify-between gap-4">
          <h2 className="font-semibold">{title}</h2>
          {action}
        </div>
      )}
      {children}
    </section>
  );
}

export const linkClass = "text-sm font-semibold text-brand hover:underline";

export function Facts({ items }: { items: (readonly [ReactNode, ReactNode] | false | null | undefined)[] }) {
  return (
    <dl>
      {items.filter((item) => !!item).map(([name, value], i) => (
        <div key={i} className="flex items-baseline justify-between gap-6 border-b border-subtle py-3 text-sm last:border-0">
          <dt className="shrink-0 text-ink-2">{name}</dt>
          <dd className="min-w-0 text-right font-semibold break-words">{value}</dd>
        </div>
      ))}
    </dl>
  );
}

const TONES: Record<Tone, string> = {
  positive: "bg-positive-soft text-positive",
  warning: "bg-warning-soft text-warning",
  negative: "bg-negative-soft text-negative",
  neutral: "bg-subtle text-ink-2",
};

export function Badge({ tone, children }: { tone: Tone; children: ReactNode }) {
  return <span className={cx("inline-block rounded-sm px-2 py-0.5 text-caption font-semibold whitespace-nowrap", TONES[tone])}>{children}</span>;
}

export function Notice({ tone = "brand", icon, children }: { tone?: "brand" | "negative" | "warning"; icon?: ReactNode; children: ReactNode }) {
  const color = { brand: "bg-brand-soft text-brand", negative: "bg-negative-soft text-negative", warning: "bg-warning-soft text-warning" }[tone];
  return (
    <div role={tone === "negative" ? "alert" : undefined} className={cx("flex gap-3 rounded-md px-4 py-3 text-sm", color)}>
      <span className="mt-0.5 shrink-0">{icon ?? <Info size={18} aria-hidden />}</span>
      <div className="min-w-0">{children}</div>
    </div>
  );
}

export const Problem = ({ error }: { error: unknown }) => (error ? <Notice tone="negative">{errorText(error)}</Notice> : null);

const fieldClass =
  "w-full min-h-12 rounded-md border border-line-strong bg-white px-4 text-base outline-none placeholder:text-ink-3 focus:border-brand focus:ring-1 focus:ring-brand disabled:bg-page";

export function Field({ label, hint, className, ...rest }: InputHTMLAttributes<HTMLInputElement> & { label: string; hint?: ReactNode }) {
  const id = useId();
  return (
    <div className={className}>
      <label htmlFor={id} className="mb-1.5 block text-sm font-semibold">{label}</label>
      <input id={id} aria-describedby={hint ? `${id}-hint` : undefined} {...rest} className={fieldClass} />
      {hint && <p id={`${id}-hint`} className="mt-1.5 text-caption text-ink-3">{hint}</p>}
    </div>
  );
}

export function Select({ label, value, onChange, options }: { label: string; value: string; onChange: (value: string) => void; options: [string, string][] }) {
  const id = useId();
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-semibold">{label}</label>
      <select id={id} value={value} onChange={(e) => onChange(e.target.value)} className={fieldClass}>
        {options.map(([code, name]) => <option key={code} value={code}>{name}</option>)}
      </select>
    </div>
  );
}

export function AmountField({ label = "Số tiền", value, onChange, hint }: { label?: string; value: number; onChange: (value: number) => void; hint?: string }) {
  return (
    <Field
      label={label} inputMode="numeric" autoComplete="off" placeholder="0" hint={inWords(value) || hint || " "}
      value={value ? value.toLocaleString("vi-VN") : ""} onChange={(e) => onChange(parseAmount(e.target.value))}
    />
  );
}

export function PinField({ label = "Mã PIN 6 số", value, onChange, ...rest }: Omit<InputHTMLAttributes<HTMLInputElement>, "value" | "onChange"> & { label?: string; value: string; onChange: (pin: string) => void; hint?: string }) {
  return (
    <Field
      {...rest} label={label} type="password" inputMode="numeric" maxLength={6} value={value}
      autoComplete={rest.autoComplete ?? "off"} onChange={(e) => onChange(e.target.value.replace(/\D/g, ""))}
    />
  );
}

export function Checkbox({ label, checked, onChange }: { label: string; checked: boolean; onChange: (checked: boolean) => void }) {
  return (
    <label className="flex min-h-11 cursor-pointer items-center gap-3 text-sm">
      <input type="checkbox" checked={checked} onChange={(e) => onChange(e.target.checked)} className="size-5 accent-brand" />
      {label}
    </label>
  );
}

export function Dialog({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null);
  const id = useId();
  useEffect(() => ref.current?.showModal(), []);
  return (
    <dialog
      ref={ref} aria-labelledby={id} onClose={onClose}
      className="m-auto w-[min(440px,calc(100vw-32px))] rounded-xl bg-white p-6 text-ink shadow-overlay backdrop:bg-on-accent/50"
    >
      <div className="mb-4 flex items-start justify-between gap-4">
        <h2 id={id} className="text-h3 font-semibold">{title}</h2>
        <button type="button" aria-label="Đóng" onClick={() => ref.current?.close()} className="-m-2 p-2 text-ink-2 hover:text-ink">
          <X size={20} aria-hidden />
        </button>
      </div>
      {children}
    </dialog>
  );
}

/** Asks for the PIN and stays open with the reason when it was refused. */
export function PinDialog({ title, text, action, danger, onSubmit, onClose }: {
  title: string; text?: ReactNode; action: string; danger?: boolean; onSubmit: (pin: string) => Promise<unknown>; onClose: () => void;
}) {
  const [pin, setPin] = useState("");
  const { busy, error, run } = useAction();
  return (
    <Dialog title={title} onClose={onClose}>
      <form
        className="space-y-4"
        onSubmit={(e) => {
          e.preventDefault();
          void run(() => onSubmit(pin).catch((reason) => {
            setPin("");
            throw reason;
          }));
        }}
      >
        {text && <div className="text-sm text-ink-2">{text}</div>}
        <PinField value={pin} onChange={setPin} autoFocus />
        <Problem error={error} />
        <Button type="submit" className="w-full" variant={danger ? "danger" : "primary"} busy={busy} disabled={pin.length !== 6}>{action}</Button>
      </form>
    </Dialog>
  );
}

/** Runs one thing at a time and keeps the reason when it fails. */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const running = useRef(false);
  const run = async (work: () => Promise<unknown>) => {
    if (running.current) return;
    running.current = true;
    setBusy(true);
    setError(null);
    try {
      await work();
    } catch (reason) {
      setError(reason);
    } finally {
      running.current = false;
      setBusy(false);
    }
  };
  return { busy, error, run };
}

export const Loading = ({ rows = 3 }: { rows?: number }) => (
  <div role="status" aria-label="Đang tải" className="space-y-3">
    {Array.from({ length: rows }, (_, i) => <div key={i} className="h-10 animate-pulse rounded-md bg-subtle" />)}
  </div>
);

export const Empty = ({ children }: { children: ReactNode }) => <p className="py-6 text-center text-sm text-ink-2">{children}</p>;

export function Avatar({ text, tone = "brand" }: { text: string; tone?: "brand" | "accent" | "neutral" | "solid" }) {
  const color = { brand: "bg-brand-soft text-brand", accent: "bg-accent text-on-accent", neutral: "bg-subtle text-ink-2", solid: "bg-brand text-white" }[tone];
  return <span aria-hidden className={cx("grid size-11 shrink-0 place-items-center rounded-full text-sm font-semibold", color)}>{text}</span>;
}

export function Chips<T extends string>({ value, options, onChange, label }: { value: T; options: (readonly [T, string])[]; onChange: (value: T) => void; label: string }) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-2">
      {options.map(([code, name]) => (
        <button
          key={code} type="button" aria-pressed={code === value} onClick={() => onChange(code)}
          className={cx("min-h-9 rounded-full border px-4 text-sm font-semibold", code === value ? "border-brand bg-brand text-white" : "border-line text-ink-2 hover:bg-page")}
        >
          {name}
        </button>
      ))}
    </div>
  );
}

export function Progress({ percent, tone = "brand", label }: { percent: number; tone?: "brand" | "warning" | "negative"; label: string }) {
  const width = Math.min(100, Math.max(0, percent));
  const color = { brand: "bg-brand", warning: "bg-warning-strong", negative: "bg-negative" }[tone];
  return (
    <div role="progressbar" aria-label={label} aria-valuenow={Math.round(width)} aria-valuemin={0} aria-valuemax={100} className="h-1.5 rounded-full bg-subtle">
      <div className={cx("h-full rounded-full", color)} style={{ width: `${width}%` }} />
    </div>
  );
}
