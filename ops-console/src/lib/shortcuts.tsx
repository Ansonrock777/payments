"use client";

import { createContext, useContext, useMemo, useState, type ReactNode } from "react";

type Shortcuts = { enabled: boolean; toggle: () => void };

const ShortcutsContext = createContext<Shortcuts>({ enabled: true, toggle: () => {} });

/** j and k can be switched off, so that a person who speaks to the computer does not press them by accident. */
export function ShortcutsProvider({ children }: { children: ReactNode }) {
  const [enabled, setEnabled] = useState(true);
  const value = useMemo(() => ({ enabled, toggle: () => setEnabled((on) => !on) }), [enabled]);
  return <ShortcutsContext.Provider value={value}>{children}</ShortcutsContext.Provider>;
}

export const useShortcuts = () => useContext(ShortcutsContext);
