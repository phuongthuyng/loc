import { Info, X } from "lucide-react";
import {
  createContext, useCallback, useContext, useEffect, useId, useRef, useState, type ButtonHTMLAttributes, type InputHTMLAttributes, type ReactNode,
  type TextareaHTMLAttributes,
} from "react";
import { Link, type LinkProps } from "react-router";
import { errorText } from "@/lib/errors";
import type { Label, Tone } from "@/lib/labels";

const cx = (...names: (string | false | undefined)[]) => names.filter(Boolean).join(" ");

const VARIANTS = {
  primary: "bg-brand text-white hover:bg-brand-hover",
  outline: "border border-line-strong bg-white text-ink hover:bg-page",
  danger: "bg-negative text-white hover:bg-negative-hover",
};
type Variant = keyof typeof VARIANTS;

const buttonClass = (variant: Variant = "primary", className?: string) =>
  cx(
    "inline-flex min-h-11 items-center justify-center gap-2 rounded-md px-4 text-sm font-semibold transition-colors disabled:cursor-not-allowed disabled:opacity-50",
    VARIANTS[variant],
    className,
  );

export function Button({ variant, busy, className, children, ...rest }: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: Variant; busy?: boolean }) {
  return (
    <button type="button" {...rest} disabled={rest.disabled || busy} aria-busy={busy} className={buttonClass(variant, className)}>
      {busy ? "Đang xử lý…" : children}
    </button>
  );
}

export const ButtonLink = ({ variant, className, ...rest }: LinkProps & { variant?: Variant; className?: string }) => (
  <Link {...rest} className={buttonClass(variant, className)} />
);

export const linkClass = "font-semibold text-brand hover:underline";

export function Panel({ title, action, className, children }: { title?: ReactNode; action?: ReactNode; className?: string; children: ReactNode }) {
  return (
    <section className={cx("min-w-0 rounded-lg border border-line bg-white p-4 sm:p-6", className)}>
      {title && (
        <div className="mb-3 flex min-h-6 flex-wrap items-center justify-between gap-x-4 gap-y-2">
          <h2 className="min-w-0 font-semibold break-words">{title}</h2>
          {action}
        </div>
      )}
      {children}
    </section>
  );
}

export const Stat = ({ name, value, text }: { name: string; value: string; text?: string }) => (
  <Panel>
    <p className="text-sm text-ink-2">{name}</p>
    <p className="my-1 text-h2 font-bold tracking-tight tabular-nums">{value}</p>
    <p className="text-caption text-ink-2">{text}</p>
  </Panel>
);

export function Facts({ items }: { items: (readonly [ReactNode, ReactNode] | false | null | undefined)[] }) {
  return (
    <dl>
      {items.filter((item) => !!item).map(([name, value], i) => (
        <div key={i} className="flex items-baseline justify-between gap-6 border-b border-subtle py-3 text-sm last:border-0">
          <dt className="shrink-0 text-ink-2">{name}</dt>
          <dd className="min-w-0 text-right font-semibold [overflow-wrap:anywhere]">{value}</dd>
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

export const Badge = ({ label: { text, tone } }: { label: Label }) => (
  <span className={cx("inline-block rounded-sm px-2 py-0.5 text-caption font-semibold whitespace-nowrap", TONES[tone])}>{text}</span>
);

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

export function TextArea({ label, hint, ...rest }: TextareaHTMLAttributes<HTMLTextAreaElement> & { label: string; hint?: ReactNode }) {
  const id = useId();
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-semibold">{label}</label>
      <textarea id={id} rows={3} maxLength={500} aria-describedby={hint ? `${id}-hint` : undefined} {...rest} className={`${fieldClass} py-3`} />
      {hint && <p id={`${id}-hint`} className="mt-1 text-caption text-ink-3">{hint}</p>}
    </div>
  );
}

export function Choices<T extends string>({ label, value, onChange, options }: {
  label: string; value: T; onChange: (value: T) => void; options: { value: T; name: string; text?: string }[];
}) {
  const name = useId();
  return (
    <fieldset>
      <legend className="mb-1.5 text-sm font-semibold">{label}</legend>
      <div className="space-y-2">
        {options.map((option) => (
          <label key={option.value} className="flex cursor-pointer items-start gap-3 rounded-md border border-line px-4 py-3 text-sm has-checked:border-brand has-checked:bg-brand-soft">
            <input type="radio" name={name} checked={value === option.value} onChange={() => onChange(option.value)} className="mt-0.5 size-4.5 shrink-0 accent-brand" />
            <span><span className="font-semibold">{option.name}</span>{option.text && <span className="block text-ink-2">{option.text}</span>}</span>
          </label>
        ))}
      </div>
    </fieldset>
  );
}

export function Chips<T extends string>({ value, options, onChange, label }: { value: T; options: (readonly [T, string])[]; onChange: (value: T) => void; label: string }) {
  return (
    <div role="group" aria-label={label} className="mb-4 flex flex-wrap gap-2">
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

export function Dialog({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null);
  const id = useId();
  useEffect(() => ref.current?.showModal(), []);
  return (
    <dialog
      ref={ref} aria-labelledby={id} onClose={onClose}
      className="m-auto w-[min(480px,calc(100vw-32px))] rounded-xl bg-white p-6 text-ink shadow-overlay backdrop:bg-on-accent/50"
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

/** Every risky step needs a reason, which ends up in the audit log. */
export function ReasonDialog({ title, text, label = "Lý do", hint = "Lý do được ghi vào nhật ký", action, danger, onSubmit, onClose, children }: {
  title: string; text?: ReactNode; label?: string; hint?: string; action: string; danger?: boolean; onSubmit: (reason: string) => Promise<unknown>;
  onClose: () => void; children?: ReactNode;
}) {
  const [reason, setReason] = useState("");
  const { busy, error, run } = useAction();
  return (
    <Dialog title={title} onClose={onClose}>
      <form
        className="space-y-4"
        onSubmit={(e) => {
          e.preventDefault();
          void run(async () => {
            await onSubmit(reason.trim());
            onClose();
          });
        }}
      >
        {text && <div className="text-sm text-ink-2">{text}</div>}
        {children}
        <TextArea label={label} hint={hint} value={reason} onChange={(e) => setReason(e.target.value)} />
        <Problem error={error} />
        <Button type="submit" className="w-full" variant={danger ? "danger" : "primary"} busy={busy} disabled={!reason.trim()}>{action}</Button>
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

export const Loading = ({ rows = 4 }: { rows?: number }) => (
  <div role="status" aria-label="Đang tải" className="space-y-3">
    {Array.from({ length: rows }, (_, i) => <div key={i} className="h-10 animate-pulse rounded-md bg-subtle" />)}
  </div>
);

export const Empty = ({ children }: { children: ReactNode }) => <p className="py-8 text-center text-sm text-ink-2">{children}</p>;

export const Avatar = ({ text }: { text: string }) => (
  <span aria-hidden className="grid size-11 shrink-0 place-items-center rounded-full bg-brand text-sm font-semibold text-white">{text}</span>
);

const Toasts = createContext<(text: string) => void>(() => undefined);

export const useToast = () => useContext(Toasts);

export function ToastProvider({ children }: { children: ReactNode }) {
  const [text, setText] = useState("");
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const show = useCallback((next: string) => {
    clearTimeout(timer.current);
    setText(next);
    timer.current = setTimeout(() => setText(""), 5000);
  }, []);
  return (
    <Toasts value={show}>
      {children}
      <div role="status" className="pointer-events-none fixed inset-x-4 bottom-6 z-30 flex justify-center">
        {text && <p className="rounded-md bg-ink px-5 py-3 text-sm font-semibold text-white shadow-overlay">{text}</p>}
      </div>
    </Toasts>
  );
}

/** The panel of the chosen row. On a narrow screen it is under the list, so it moves into view. */
export function Side({ chosen, children }: { chosen?: string; children: ReactNode }) {
  const ref = useRef<HTMLDivElement>(null);
  const first = useRef(chosen);
  useEffect(() => {
    if (chosen && chosen !== first.current && window.innerWidth < 1280) ref.current?.scrollIntoView({ behavior: "smooth" });
    first.current = undefined;
  }, [chosen]);
  return <div ref={ref} className="grid min-w-0 scroll-mt-20 gap-4 lg:gap-6">{children}</div>;
}
