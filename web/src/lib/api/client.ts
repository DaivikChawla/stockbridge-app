import createClient, { type Middleware } from "openapi-fetch";

import { currentToken, signOut } from "@/lib/auth";

import type { paths } from "./schema";

/** REST goes through the Next rewrite (/api/v1/* → BACKEND_URL/v1/*): same origin, so the API needs no CORS. */
export const API_BASE = "/api";

const auth: Middleware = {
  onRequest({ request }) {
    const token = currentToken();
    if (token) request.headers.set("Authorization", `Bearer ${token}`);
    return request;
  },
  onResponse({ response }) {
    if (response.status === 401) signOut();
    return response;
  },
};

export const api = createClient<paths>({ baseUrl: API_BASE });
api.use(auth);

/** A problem+json error from the API, with its stable code. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
  ) {
    super(message);
  }
}

type Result<T> = { data?: T; error?: unknown; response: Response };

/** Unwrap an openapi-fetch result: the data, or throw an ApiError TanStack Query can show. */
export function unwrap<T>(r: Result<T>): T {
  if (r.data !== undefined) return r.data;
  const e = (r.error ?? {}) as { code?: string; title?: string };
  throw new ApiError(r.response.status, e.code ?? "error", e.title ?? r.response.statusText);
}

export function idempotencyKey(): string {
  return crypto.randomUUID();
}
