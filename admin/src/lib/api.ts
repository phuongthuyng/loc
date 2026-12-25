import useSWR, { mutate, type SWRConfiguration } from "swr";

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
  ) {
    super(code);
  }
}

/** The session is in a cookie no script can read. The header shows the API that the request comes from this portal. */
export async function api<T = void>(path: string, body?: unknown, method = body === undefined ? "GET" : "POST"): Promise<T> {
  let response: Response;
  let text: string;
  try {
    response = await fetch(`/api/v1/staff${path}`, {
      method,
      headers: { "X-Loc-Portal": "1", ...(body !== undefined && { "Content-Type": "application/json" }) },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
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
  if (!response.ok) {
    if (response.status === 401 && !path.startsWith("/auth/") && path !== "/me") void mutate("/me");
    throw new ApiError(response.status, content?.code ?? (response.status === 401 ? "unauthenticated" : "unknown"));
  }
  return content as T;
}

export const post = <T = void>(path: string, body: unknown = {}) => api<T>(path, body);

export const useApi = <T>(path: string | null, options?: SWRConfiguration<T, ApiError>) => useSWR<T, ApiError>(path, api<T>, options);

/** After a decision, every list and number on the screen may be out of date. */
export const reloadAll = () => mutate(() => true);
