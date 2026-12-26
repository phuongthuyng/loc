import { useRouter } from "expo-router";
import { useEffect, useRef } from "react";
import { useBank } from "@/lib/api";
import type { WebOrder, WebSignIn } from "@/lib/types";

const POLL = { refreshInterval: 4000 };

/** Opens what the website asks for, as soon as it asks. Each request comes up once; later it is still among the news. */
export function useApprovals() {
  const router = useRouter();
  const shown = useRef(new Set<string>());
  const { data: orders } = useBank<WebOrder[]>("/web-orders", POLL);
  const { data: signIns } = useBank<WebSignIn[]>("/security/web-sign-ins", POLL);
  useEffect(() => {
    const paths = [...(signIns ?? []).map((s) => `/approve/sign-in/${s.id}` as const), ...(orders ?? []).map((o) => `/approve/order/${o.id}` as const)];
    const next = paths.find((path) => !shown.current.has(path));
    if (!next) return;
    paths.forEach((path) => shown.current.add(path));
    router.push(next);
  }, [orders, signIns, router]);
}
