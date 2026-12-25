import { useAction } from "@/hooks/use-action";
import { bank, reloadAll } from "@/lib/api";
import { Button } from "./button";
import { Problem } from "./ui";

const AMOUNT = 10_000_000;

/** The product moves no real money, so a new customer needs some play money to try it with. */
export function DemoDeposit() {
  const { busy, error, run } = useAction();
  return (
    <>
      <Button variant="outline" busy={busy} onPress={() => run(async () => {
        await bank("/demo/deposits", { method: "POST", body: { amount: AMOUNT } });
        await reloadAll();
      })}>Nạp 10 triệu tiền thử</Button>
      <Problem error={error} />
    </>
  );
}
