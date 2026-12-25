import { Panel } from "@/components/ui";

export const Stat = ({ name, value, text }: { name: string; value?: string; text?: string }) => (
  <Panel>
    <p className="text-sm text-ink-2">{name}</p>
    <p className="my-1 text-h2 font-bold tracking-tight tabular-nums">{value ?? "…"}</p>
    <p className="text-caption text-ink-2">{text}</p>
  </Panel>
);
