import { useSession } from "@/lib/session";
import { Unlock } from "@/screens/unlock";
import { Welcome } from "@/screens/welcome";

export default function Start() {
  const { state } = useSession();
  return state.status === "out" && state.customer ? <Unlock customer={state.customer} reason={state.reason} /> : <Welcome />;
}
