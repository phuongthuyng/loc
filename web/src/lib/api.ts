import useSWR, { mutate, type SWRConfiguration } from "swr";

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
  ) {
    super(code);
  }

  /** Nobody knows whether the backend did it, so a new try has to carry the same idempotency key. */
  get isUnclear() {
    return this.status === 0 || this.status >= 500;
  }
}

type Options = { method?: "GET" | "POST" | "PUT" | "DELETE"; body?: unknown; key?: string; shop?: string };

export async function request<T>(url: string, { method = "GET", body, key, shop }: Options = {}): Promise<T> {
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  if (key) headers["Idempotency-Key"] = key;
  if (shop) headers["Loc-Merchant-Id"] = shop;
  let response: Response;
  let text: string;
  try {
    response = await fetch(url, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    text = await response.text();
  } catch {
    throw new ApiError(0, "unreachable");
  }
  let content: { code?: string } | undefined;
  try {
    content = text ? JSON.parse(text) : undefined;
  } catch {
    throw new ApiError(502, "unreachable");
  }
  if (!response.ok) throw new ApiError(response.status, content?.code ?? "unauthenticated");
  return content as T;
}

export const bank = <T>(path: string, options?: Options) => request<T>(`/api/bank${path}`, options);

export function useBank<T>(path: string | null, options?: SWRConfiguration<T, ApiError>) {
  return useSWR<T, ApiError>(path, bank<T>, options);
}

/** After money moved, every balance and list on the screen may be out of date. */
export const reloadAll = () => mutate(() => true);
