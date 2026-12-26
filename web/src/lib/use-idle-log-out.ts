import { useEffect } from "react";

const LIMIT = 5 * 60_000;
const KEY = "loc-last-used";
const SIGNS = ["pointerdown", "pointermove", "keydown", "scroll"] as const;

/** Leaves an unattended browser. Every tab of the site counts as use of all of them. */
export function useIdleLogOut(logOut: () => void, paused: boolean) {
  useEffect(() => {
    const use = () => {
      if (Date.now() - Number(localStorage.getItem(KEY)) > 1000) localStorage.setItem(KEY, String(Date.now()));
    };
    use();
    const timer = setInterval(() => {
      if (paused) return use();
      if (Date.now() - Number(localStorage.getItem(KEY)) >= LIMIT) logOut();
    }, 5000);
    SIGNS.forEach((sign) => window.addEventListener(sign, use, { passive: true }));
    return () => {
      clearInterval(timer);
      SIGNS.forEach((sign) => window.removeEventListener(sign, use));
    };
  }, [logOut, paused]);
}
