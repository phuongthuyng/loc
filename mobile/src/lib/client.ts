export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    /** The body of the answer. A refused transfer, for example, comes with the transfer. */
    readonly details?: unknown,
  ) {
    super(code);
  }

  /** Nobody knows whether the backend did it, so a new try has to carry the same idempotency key. */
  get isUnclear() {
    return this.status === 0 || this.status >= 500;
  }
}

export type Options = { method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE"; body?: unknown; key?: string };

type Answer = { accessToken: string; refreshToken: string; expiresInSeconds: number };

type Settings = {
  baseUrl: string;
  fetch?: typeof fetch;
  now?: () => number;
  /** Keeps the newest refresh token, or null when there is none. The next request waits for it. */
  save: (refreshToken: string | null) => Promise<void>;
  /** The backend no longer accepts the session. */
  onEnded: () => void;
};

/** A slow phone clock or network must not turn a valid token into an expired one on the way. */
const RENEW_BEFORE_MS = 30_000;

/** Talks to the backend for one signed-in customer. The access token stays in memory only. */
export function createClient({ baseUrl, fetch: send = fetch, now = Date.now, save, onEnded }: Settings) {
  let access: { token: string; until: number } | null = null;
  let refreshToken: string | null = null;
  let renewing: Promise<void> | null = null;

  async function call<T>(path: string, { method = "GET", body, key }: Options = {}, token?: string): Promise<T> {
    const headers: Record<string, string> = { "Content-Type": "application/json" };
    if (key) headers["Idempotency-Key"] = key;
    if (token) headers.Authorization = `Bearer ${token}`;
    let response: Response;
    let text: string;
    try {
      response = await send(baseUrl + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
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
    if (!response.ok) throw new ApiError(response.status, content?.code ?? (response.status === 401 ? "unauthenticated" : "unknown"), content);
    return content as T;
  }

  async function keep(answer: Answer) {
    access = { token: answer.accessToken, until: now() + answer.expiresInSeconds * 1000 };
    refreshToken = answer.refreshToken;
    await save(refreshToken);
  }

  async function forget() {
    access = null;
    refreshToken = null;
    await save(null);
  }

  async function renew() {
    if (!refreshToken) throw new ApiError(401, "session_ended");
    try {
      await keep(await call<Answer>("/auth/refresh", { method: "POST", body: { refreshToken } }));
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        await forget();
        onEnded();
        throw new ApiError(401, "session_ended");
      }
      throw error;
    }
  }

  /** A refresh token works once and a second use ends the session, so requests that need one at the same time share it. */
  const renewOnce = () => (renewing ??= renew().finally(() => { renewing = null; }));

  return {
    /** For what a customer can do before signing in. */
    ask: <T>(path: string, options?: Options) => call<T>(path, options),

    /** Signs in or opens an account, without needing a session. */
    async start(path: "/auth/login" | "/auth/register", body: unknown) {
      await keep(await call<Answer>(path, { method: "POST", body }));
    },

    /** Continues the session of the last time the app was open. */
    async resume(savedToken: string) {
      refreshToken = savedToken;
      await renewOnce();
    },

    async request<T>(path: string, options?: Options): Promise<T> {
      if (!access || access.until - now() < RENEW_BEFORE_MS) await renewOnce();
      try {
        return await call<T>(path, options, access!.token);
      } catch (error) {
        // A wrong PIN is a 401 as well, but has its own code.
        if (!(error instanceof ApiError && error.code === "unauthenticated")) throw error;
        await renewOnce();
        return call<T>(path, options, access!.token);
      }
    },

    /** Drops the access token. The session can be resumed if its refresh token was kept. */
    pause() {
      access = null;
      refreshToken = null;
    },

    /** The phone forgets the session even if the backend cannot be reached. */
    async end() {
      const token = refreshToken;
      await forget();
      if (token) await call("/auth/logout", { method: "POST", body: { refreshToken: token } }).catch(() => undefined);
    },
  };
}
