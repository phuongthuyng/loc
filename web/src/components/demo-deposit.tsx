"use client";

import { bank, reloadAll } from "@/lib/api";
import { Button, Problem, useAction } from "./ui";

const AMOUNT = 10_000_000;

/** The product moves no real money, so a new customer needs some play money to try it with. */
export function DemoDeposit({ variant = "outline" }: { variant?: "outline" | "accent" }) {
  const { busy, error, run } = useAction();
  return (
    <div className="space-y-3">
      <Button variant={variant} busy={busy} onClick={() => run(async () => {
        await bank("/demo/deposits", { method: "POST", body: { amount: AMOUNT } });
        await reloadAll();
      })}>
        Nạp 10 triệu tiền thử
      </Button>
      <Problem error={error} />
    </div>
  );
}
