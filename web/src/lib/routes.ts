const CUSTOMER_APIS = new Set([
  "accounts", "transfers", "disputes", "cards", "savings", "jars", "finance", "payments", "demo",
  "recipients", "banks", "notifications", "security", "web-orders", "profile",
  "group-invites", "pay-later", "merchants", "payment-requests", "refunds", "settlements",
]);

/** The backend path for a customer request, or null when this site must not pass it on, such as the staff API. */
export function backendPath(segments: string[]): string | null {
  if (!CUSTOMER_APIS.has(segments[0] ?? "") || !segments.every((s) => /^[A-Za-z0-9_-]+$/.test(s))) return null;
  // What the website prepares is approved on the phone, never by the website itself.
  if (["security", "web-orders"].includes(segments[0]!) && segments.at(-1) === "approval") return null;
  return `/${segments.join("/")}`;
}

/** Where to go after signing in. Only pages of this site, so that a link cannot send a customer elsewhere. */
export function safeNext(next: string | null | undefined): string {
  return next && /^\/(?![/\\])[\w\-./?=&%]*$/.test(next) ? next : "/overview";
}
