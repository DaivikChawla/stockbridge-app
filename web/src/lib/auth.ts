import type { Me, Role, SessionOut } from "@/lib/api/types";
import { createStore } from "@/lib/store";

/** Roles that may sign in to the dashboard (AGENTS.md §1; prompt 27). */
export const DASHBOARD_ROLES: readonly Role[] = ["distributor_admin", "accountant"];

export type Session = { token: string; expiresAt: string; me: Me; simulated: boolean };

/** Prototype: the session lives in localStorage (no refresh tokens yet; see web/README.md). */
export const sessionStore = createStore<Session | null>(null, "sb.session");

export function saveSession(s: SessionOut): Session {
  const session = { token: s.token, expiresAt: s.expires_at, me: s.me, simulated: s.simulated_otp };
  sessionStore.set(session);
  return session;
}

export function signOut() {
  sessionStore.set(null);
}

export function isExpired(s: Session, now = Date.now()): boolean {
  return Date.parse(s.expiresAt) <= now;
}

export function canUseDashboard(role: Role): boolean {
  return DASHBOARD_ROLES.includes(role);
}

/** The token for API calls, or null when signed out or expired. */
export function currentToken(): string | null {
  const s = sessionStore.get();
  return s && !isExpired(s) ? s.token : null;
}
