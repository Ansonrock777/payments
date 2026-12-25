import { useEffect, useState } from "react";

const PARTS = new Intl.DateTimeFormat("en-IN", {
  timeZone: "Asia/Kolkata",
  day: "numeric",
  month: "short",
  hour: "2-digit",
  minute: "2-digit",
  second: "2-digit",
  hourCycle: "h23",
});

function parts(instant: string | number) {
  const found = Object.fromEntries(PARTS.formatToParts(new Date(instant)).map((p) => [p.type, p.value]));
  return { day: `${found.day} ${found.month}`, minutes: `${found.hour}:${found.minute}`, seconds: found.second };
}

/** "25 Dec" in India. */
export const day = (instant: string | number) => parts(instant).day;

/** "14:03:02" in India. */
export function clock(instant: string | number): string {
  const p = parts(instant);
  return `${p.minutes}:${p.seconds}`;
}

/** "25 Dec 14:03" in India. */
export function moment(instant: string | number): string {
  const p = parts(instant);
  return `${p.day} ${p.minutes}`;
}

/** The time, and the day in front if it is not the day of {@code other}. */
export function clockAfter(instant: string | number, other?: string | number): string {
  return other !== undefined && day(other) === day(instant) ? clock(instant) : `${day(instant)} ${clock(instant)}`;
}

/** 42 s, 1 min 8 s, 2 h 5 min, 6 d 3 h. */
export function duration(seconds: number): string {
  const s = Math.round(seconds);
  if (s < 1) return "under 1 s";
  const pair = (big: number, bigName: string, small: number, smallName: string) =>
    small === 0 ? `${big} ${bigName}` : `${big} ${bigName} ${small} ${smallName}`;
  if (s < 60) return `${s} s`;
  if (s < 3600) return pair(Math.floor(s / 60), "min", s % 60, "s");
  if (s < 86_400) return pair(Math.floor(s / 3600), "h", Math.floor((s % 3600) / 60), "min");
  return pair(Math.floor(s / 86_400), "d", Math.floor((s % 86_400) / 3600), "h");
}

/** The time of this computer, once a second. */
export function useNow(): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, []);
  return now;
}
