import { useEffect, useRef } from "react";
import { AppState } from "react-native";
import { useSession } from "@/lib/session";

const LOCK_AFTER_MS = 5 * 60_000;

/** Locks the app when nobody touched it for five minutes, also while it was in the background. */
export function useIdleLock() {
  const { state, lock } = useSession();
  const touchedAt = useRef(0);
  const isIn = state.status === "in";
  useEffect(() => {
    if (!isIn) return;
    touchedAt.current = Date.now();
    const check = () => {
      if (Date.now() - touchedAt.current >= LOCK_AFTER_MS) void lock("idle");
    };
    const timer = setInterval(check, 10_000);
    // Timers stop in the background, so the first thing on the way back is this check.
    const listener = AppState.addEventListener("change", (next) => { if (next === "active") check(); });
    return () => {
      clearInterval(timer);
      listener.remove();
    };
  }, [isIn, lock]);
  return () => { touchedAt.current = Date.now(); };
}
