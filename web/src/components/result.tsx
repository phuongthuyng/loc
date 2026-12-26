import { Check, Clock, CircleHelp, Smartphone, Undo2, X } from "lucide-react";
import type { ReactNode } from "react";

const LOOKS = {
  success: [Check, "bg-accent text-on-accent"],
  phone: [Smartphone, "bg-brand-soft text-brand"],
  waiting: [Clock, "bg-warning-soft text-warning"],
  unclear: [CircleHelp, "bg-warning-soft text-warning"],
  failed: [X, "bg-negative-soft text-negative"],
  returned: [Undo2, "bg-brand-soft text-brand"],
} as const;

export function ResultHead({ kind, title, children }: { kind: keyof typeof LOOKS; title: string; children: ReactNode }) {
  const [Icon, color] = LOOKS[kind];
  return (
    <div role="status" className="mb-4 text-center">
      <span className={`mx-auto mb-4 grid size-18 place-items-center rounded-full ${color}`}><Icon size={32} aria-hidden /></span>
      <h2 className="text-h2 font-semibold tracking-tight">{title}</h2>
      <p className="mx-auto mt-1 max-w-md text-sm text-ink-2">{children}</p>
    </div>
  );
}
