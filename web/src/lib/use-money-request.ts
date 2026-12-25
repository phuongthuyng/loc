import { useRef } from "react";
import { ApiError, bank, reloadAll } from "./api";

/**
 * Sends a request that moves money. While the result of a try is unknown, sending the same content again reuses its
 * idempotency key, so the money moves once however often the customer presses the button.
 */
export function useMoneyRequest(shop?: string) {
  const open = useRef<{ content: string; key: string } | null>(null);

  return async function send<T>(path: string, body: Record<string, unknown>): Promise<T> {
    const { pin: _pin, ...rest } = body;
    const content = (shop ?? "") + path + JSON.stringify(rest);
    if (open.current?.content !== content) open.current = { content, key: crypto.randomUUID() };
    try {
      const result = await bank<T>(path, { method: "POST", body, key: open.current.key, shop });
      open.current = null;
      return result;
    } catch (error) {
      if (!(error instanceof ApiError && error.isUnclear)) open.current = null;
      throw error;
    } finally {
      void reloadAll();
    }
  };
}
