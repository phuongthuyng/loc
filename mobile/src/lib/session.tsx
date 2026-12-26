import * as Crypto from "expo-crypto";
import * as Device from "expo-device";
import { createContext, use, useCallback, useEffect, useMemo, useState, type ReactNode } from "react";
import { mutate } from "swr";
import { askBiometrics } from "./biometrics";
import { ApiError, createClient } from "./client";
import { API_URL } from "./config";
import { load, store } from "./storage";
import type { Account } from "./types";

export type Customer = { phone: string; name: string };

type State =
  | { status: "loading" }
  | { status: "out"; customer: Customer | null; reason?: "idle" | "ended" }
  | { status: "in"; customer: Customer };

type Session = {
  state: State;
  biometrics: boolean;
  /** Opens the account. The customer is inside after `enter`. */
  register: (account: { phoneProof: string; identityCheckId: string; pin: string }) => Promise<void>;
  enter: () => Promise<void>;
  login: (phone: string, pin: string) => Promise<void>;
  /** False when the customer did not pass, or there is no session to continue. */
  unlock: () => Promise<boolean>;
  setBiometrics: (on: boolean) => Promise<void>;
  lock: (reason?: "idle") => Promise<void>;
  /** Also forgets who used this phone. */
  signOut: () => Promise<void>;
};

const KEYS = { customer: "customer", device: "device", biometrics: "biometrics", refreshToken: "refresh-token" };

let ended = () => {};
/** The refresh token is written to the phone only when the sensor can guard it. Without that, leaving the app ends the session. */
let keepsToken = false;
let current: string | null = null;

export const client = createClient({
  baseUrl: API_URL,
  save: async (token) => {
    current = token;
    await store(KEYS.refreshToken, keepsToken ? token : null);
  },
  onEnded: () => ended(),
});

async function device() {
  let deviceId = await load(KEYS.device);
  if (!deviceId) {
    deviceId = Crypto.randomUUID();
    await store(KEYS.device, deviceId);
  }
  return { deviceId, device: (Device.deviceName ?? Device.modelName ?? "Điện thoại").slice(0, 60) };
}

/**
 * Part of every cache key. SWR reuses a request of the last two seconds, so without it an app that is locked and
 * opened again at once would wait for an answer that belongs to the closed session and is thrown away.
 */
export let sessionNo = 0;

/** Another customer must never see what the last one loaded. */
function clearCache() {
  sessionNo++;
  return mutate(() => true, undefined, { revalidate: false });
}

const Context = createContext<Session | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<State>({ status: "loading" });
  const [biometrics, setOn] = useState(false);

  useEffect(() => {
    void (async () => {
      const [customer, on] = await Promise.all([load(KEYS.customer), load(KEYS.biometrics)]);
      keepsToken = on === "yes";
      setOn(keepsToken);
      setState({ status: "out", customer: customer ? JSON.parse(customer) : null });
    })();
  }, []);

  const close = useCallback((reason?: "idle" | "ended") => {
    setState((now) => (now.status === "in" ? { status: "out", customer: now.customer, reason } : now));
    void clearCache();
  }, []);

  useEffect(() => {
    ended = () => close("ended");
  }, [close]);

  const open = useCallback(async () => {
    const account = await client.request<Account>("/accounts/me");
    const customer = { phone: account.accountNo, name: account.ownerName };
    await store(KEYS.customer, JSON.stringify(customer));
    setState({ status: "in", customer });
  }, []);

  const session = useMemo<Session>(() => ({
    state,
    biometrics,
    async register(account) {
      await client.start("/auth/register", { ...account, ...(await device()) });
    },
    enter: open,
    async login(phone, pin) {
      await client.start("/auth/login", { phone, pin, ...(await device()) });
      await open();
    },
    async unlock() {
      const token = await load(KEYS.refreshToken);
      if (!token || !(await askBiometrics("Mở khoá Lộc"))) return false;
      try {
        await client.resume(token);
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) return false;
        throw error;
      }
      await open();
      return true;
    },
    async setBiometrics(on) {
      if (on && !(await askBiometrics("Bật mở khoá bằng sinh trắc học"))) return;
      keepsToken = on;
      setOn(on);
      await Promise.all([store(KEYS.biometrics, on ? "yes" : null), store(KEYS.refreshToken, on ? current : null)]);
    },
    async lock(reason) {
      close(reason);
      if (keepsToken) client.pause();
      else await client.end();
    },
    async signOut() {
      keepsToken = false;
      setOn(false);
      setState({ status: "out", customer: null });
      void clearCache();
      await Promise.all([store(KEYS.customer, null), store(KEYS.biometrics, null)]);
      await client.end();
    },
  }), [state, biometrics, open, close]);

  return <Context value={session}>{children}</Context>;
}

export function useSession() {
  const session = use(Context);
  if (!session) throw new Error("SessionProvider is missing");
  return session;
}
