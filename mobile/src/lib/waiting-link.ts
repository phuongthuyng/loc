import * as Linking from "expo-linking";
import { readCode } from "./vietqr";

/**
 * The link of an order usually finds the app locked, and the router drops it because the screen is not open to anyone yet.
 * This keeps it until the customer has signed in.
 */
const paymentIn = (url: string | null) => {
  const code = url ? readCode(url) : null;
  return code?.kind === "payment" ? code.id : null;
};

let locked = true;
let waiting = paymentIn(Linking.getLinkingURL());

Linking.addEventListener("url", ({ url }) => {
  if (locked) waiting = paymentIn(url) ?? waiting;
});

/** The order to open now, only once. From here on the router follows links itself, until lockLinks. */
export function unlockLinks() {
  const id = waiting;
  waiting = null;
  locked = false;
  return id;
}

export function lockLinks() {
  locked = true;
}
