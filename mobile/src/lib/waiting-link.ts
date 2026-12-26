import * as Linking from "expo-linking";
import type { Href } from "expo-router";
import { readCode } from "./vietqr";

/**
 * A link usually finds the app locked, and the router drops it because the screen is not open to anyone yet.
 * This keeps it until the customer has signed in.
 */
const screenIn = (url: string | null): Href | null => {
  const code = url ? readCode(url) : null;
  if (code?.kind === "payment") return `/pay/${code.id}`;
  return code?.kind === "group" ? `/groups/join/${code.code}` : null;
};

let locked = true;
let waiting = screenIn(Linking.getLinkingURL());

Linking.addEventListener("url", ({ url }) => {
  if (locked) waiting = screenIn(url) ?? waiting;
});

/** The screen to open now, only once. From here on the router follows links itself, until lockLinks. */
export function unlockLinks() {
  const screen = waiting;
  waiting = null;
  locked = false;
  return screen;
}

export function lockLinks() {
  locked = true;
}
