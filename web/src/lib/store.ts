import { useSyncExternalStore } from "react";

/**
 * A tiny external store: one value, subscribers, optional localStorage persistence (prototype-only settings).
 * `isValid` guards what comes back from storage: a value an older build saved (say a language that was removed)
 * falls back to `initial`.
 */
export function createStore<T>(initial: T, storageKey?: string, isValid?: (v: unknown) => v is T) {
  let value = initial;
  let loaded = !storageKey;
  const listeners = new Set<() => void>();

  const load = () => {
    if (loaded || typeof window === "undefined") return;
    loaded = true;
    try {
      const raw = window.localStorage.getItem(storageKey!);
      if (raw !== null) {
        const parsed: unknown = JSON.parse(raw);
        if (!isValid || isValid(parsed)) value = parsed as T;
      }
    } catch {
      // Storage blocked or corrupt: keep the default.
    }
  };

  const get = () => {
    load();
    return value;
  };

  const set = (next: T | ((prev: T) => T)) => {
    load();
    value = typeof next === "function" ? (next as (prev: T) => T)(value) : next;
    if (storageKey && typeof window !== "undefined") {
      try {
        if (value === null || value === undefined) window.localStorage.removeItem(storageKey);
        else window.localStorage.setItem(storageKey, JSON.stringify(value));
      } catch {
        // Ignore: the value still lives for this tab.
      }
    }
    listeners.forEach((l) => l());
  };

  const subscribe = (l: () => void) => {
    listeners.add(l);
    return () => listeners.delete(l);
  };

  function use(): T {
    return useSyncExternalStore(subscribe, get, () => initial);
  }

  return { get, set, subscribe, use };
}

/** True after the first client render (the auth gate and locale need the browser). */
const noop = () => () => {};
export function useHydrated(): boolean {
  return useSyncExternalStore(
    noop,
    () => true,
    () => false,
  );
}
