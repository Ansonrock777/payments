import createClient, { type Middleware } from "openapi-fetch";
import type { paths } from "./schema";

/** Read when the console is built, not when it starts. */
const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8090";

/** Only here, in memory: never in a cookie or in the browser's storage. So a page reload signs out. */
let login: string | null = null;
let onSignedOut = () => {};

export function setLogin(username: string, password: string) {
  // btoa only knows simple characters, so other ones become bytes first.
  const bytes = new TextEncoder().encode(`${username}:${password}`);
  login = `Basic ${btoa(String.fromCharCode(...bytes))}`;
}

export function forgetLogin() {
  login = null;
}

export function whenSignedOut(listener: () => void) {
  onSignedOut = listener;
}

const sendLogin: Middleware = {
  onRequest({ request }) {
    if (login) request.headers.set("Authorization", login);
    return request;
  },
  onResponse({ response }) {
    // The password was changed while we were signed in. "Try again" could never help.
    if (response.status === 401 && login) {
      forgetLogin();
      onSignedOut();
    }
  },
};

export const api = createClient<paths>({ baseUrl: API_URL });
api.use(sendLogin);

export class ApiError extends Error {
  /** @param status 0 means that nobody answered */
  constructor(
    message: string,
    readonly status: number,
  ) {
    super(message);
  }
}

/** The data, or an ApiError with a sentence that a person can read. */
export async function answer<T>(
  call: Promise<{ data?: T; error?: unknown; response: Response }>,
): Promise<T> {
  const { data, error, response } = await call.catch(() => {
    throw new ApiError("The payment service does not answer.", 0);
  });
  if (data === undefined) {
    const detail = (error as { detail?: unknown } | undefined)?.detail;
    throw new ApiError(
      typeof detail === "string" ? detail : `The payment service had a problem (${response.status}).`,
      response.status,
    );
  }
  return data;
}
