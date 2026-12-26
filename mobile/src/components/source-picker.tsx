import { View } from "react-native";
import { useAccount, useWallet } from "@/hooks/use-statement";
import { SOURCES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import type { PaySource } from "@/lib/types";
import { Landmark, Wallet } from "./icons";
import { Choice } from "./ui";

export const SOURCE_ICONS = { WALLET: Wallet, ACCOUNT: Landmark };

/** What is left in the wallet and in the account. Undefined until both are known. */
export function useBalances(): Record<PaySource, number> | undefined {
  const { data: account } = useAccount();
  const { data: wallet } = useWallet();
  return account && wallet && { WALLET: toNumber(wallet.balance), ACCOUNT: toNumber(account.availableBalance) };
}

type Props = { value: PaySource | null; onChange: (source: PaySource) => void; amount: number; first?: PaySource };

/** Lộc never takes money from two sources together, so each one shows whether it is enough alone. */
export function SourcePicker({ value, onChange, amount, first = "WALLET" }: Props) {
  const balances = useBalances();
  const order: PaySource[] = first === "WALLET" ? ["WALLET", "ACCOUNT"] : ["ACCOUNT", "WALLET"];
  return (
    <View role="radiogroup" aria-label="Trả bằng" style={{ gap: 12 }}>
      {order.map((source) => (
        <Choice key={source} Icon={SOURCE_ICONS[source]} title={SOURCES[source]} checked={value === source} onPress={() => onChange(source)}
          text={balances && `Còn ${vnd(balances[source])}${balances[source] < amount ? ", không đủ" : ""}`} />
      ))}
    </View>
  );
}
