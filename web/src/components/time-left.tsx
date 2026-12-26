"use client";

import { useEffect, useState } from "react";
import { dateTime } from "@/lib/format";
import { Badge } from "./ui";

/** Seconds until then, or null before the first look at the clock of the browser. */
export function useSecondsLeft(until: string | number) {
  const [now, setNow] = useState<number | null>(null);
  useEffect(() => {
    const tick = () => setNow(Date.now());
    tick();
    const timer = setInterval(tick, 1000);
    return () => clearInterval(timer);
  }, []);
  return now === null ? null : Math.max(0, Math.floor((new Date(until).getTime() - now) / 1000));
}

export const clock = (seconds: number) => `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;

export function TimeLeft({ until }: { until: string }) {
  const left = useSecondsLeft(until);
  if (left === null) return null;
  return left >= 3600 ? <Badge tone="neutral">Hạn trả {dateTime(until)}</Badge> : <Badge tone="warning">Còn {clock(left)}</Badge>;
}
