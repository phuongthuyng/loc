import { Check } from "lucide-react";
import type { ReactNode } from "react";

export type Step = { title: string; text?: ReactNode; state: "done" | "current" | "next" };

const DOTS = {
  done: "bg-brand text-white",
  current: "bg-accent text-on-accent",
  next: "bg-subtle",
};

export const Timeline = ({ steps }: { steps: Step[] }) => (
  <ol className="py-1">
    {steps.map((step, i) => (
      <li key={i} className="relative flex gap-3 pb-5 last:pb-1">
        {i < steps.length - 1 && <span aria-hidden className={`absolute top-6 bottom-0 left-3 w-0.5 -translate-x-1/2 ${step.state === "done" ? "bg-brand" : "bg-line"}`} />}
        <span aria-hidden className={`grid size-6 shrink-0 place-items-center rounded-full ${DOTS[step.state]}`}>
          {step.state === "done" ? <Check size={14} strokeWidth={3} /> : step.state === "current" && <span className="size-2 rounded-full bg-current" />}
        </span>
        <div className="min-w-0 text-sm">
          <p className={step.state === "next" ? "font-semibold text-ink-2" : "font-semibold"}>{step.title}</p>
          {step.text && <div className="text-ink-2 [overflow-wrap:anywhere]">{step.text}</div>}
        </div>
      </li>
    ))}
  </ol>
);
