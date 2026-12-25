"use client";

import { useQueryClient } from "@tanstack/react-query";
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { ApiError, answer, api, forgetLogin, setLogin, whenSignedOut } from "@/api/client";

type Auth = {
  signedIn: boolean;
  /** Gives back what went wrong, or null. */
  signIn: (username: string, password: string) => Promise<string | null>;
  signOut: () => void;
};

const AuthContext = createContext<Auth | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [signedIn, setSignedIn] = useState(false);
  const client = useQueryClient();

  const signOut = useCallback(() => {
    forgetLogin();
    setSignedIn(false);
    client.clear(); // the next person must not see this one's data
  }, [client]);

  useEffect(() => whenSignedOut(signOut), [signOut]);

  const signIn = useCallback(async (username: string, password: string) => {
    setLogin(username, password);
    try {
      await answer(api.GET("/jobs/dead")); // any staff page will do: there is nothing to log in to
      setSignedIn(true);
      return null;
    } catch (e) {
      forgetLogin();
      if (e instanceof ApiError && e.status === 401) return "That user name or password is not right.";
      return e instanceof Error ? e.message : "Sign-in did not work.";
    }
  }, []);

  const value = useMemo(() => ({ signedIn, signIn, signOut }), [signedIn, signIn, signOut]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): Auth {
  const auth = useContext(AuthContext);
  if (!auth) throw new Error("useAuth needs an AuthProvider around it");
  return auth;
}
