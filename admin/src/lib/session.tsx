import { createContext, useContext, useEffect, type ReactNode } from "react";
import { Navigate, useLocation } from "react-router";
import { LoadFailure } from "@/components/failure";
import { mutate } from "swr";
import { api, useApi } from "./api";
import type { Me, Permission } from "./types";

const Session = createContext<Me | null>(null);

export function useMe() {
  const me = useContext(Session);
  if (!me) throw new Error("no employee is signed in");
  return me;
}

export function useMay() {
  const { permissions } = useMe();
  return (permission: Permission) => permissions.includes(permission);
}

/** The API ends a session at the same time. This only makes sure that no customer data stays on an empty desk. */
const IDLE = 15 * 60_000;

export async function signOut(ended = false) {
  await api("/sign-out", {}).catch(() => undefined);
  // A full page load also drops everything that was read from memory.
  window.location.replace(ended ? "/sign-in?ended=1" : "/sign-in");
}

function useIdleSignOut() {
  useEffect(() => {
    let last = Date.now();
    const seen = () => { last = Date.now(); };
    const events = ["pointerdown", "keydown", "scroll"] as const;
    events.forEach((name) => window.addEventListener(name, seen, { passive: true, capture: true }));
    const timer = setInterval(() => {
      if (Date.now() - last > IDLE) void signOut(true);
    }, 10_000);
    return () => {
      events.forEach((name) => window.removeEventListener(name, seen, { capture: true }));
      clearInterval(timer);
    };
  }, []);
}

export function SignedIn({ children }: { children: ReactNode }) {
  const { data, error } = useApi<Me>("/me", { shouldRetryOnError: false });
  const { pathname, search } = useLocation();
  const signedOut = error?.status === 401;
  useIdleSignOut();
  useEffect(() => {
    if (signedOut) void mutate((key) => key !== "/me", undefined, { revalidate: false });
  }, [signedOut]);
  if (signedOut) {
    const ended = error.code === "session_ended" ? "ended=1&" : "";
    return <Navigate replace to={`/sign-in?${ended}next=${encodeURIComponent(pathname + search)}`} />;
  }
  if (error && !data) return <LoadFailure error={error} />;
  return data ? <Session value={data}>{children}</Session> : null;
}
