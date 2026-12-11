"use client";

import { useQueryClient } from "@tanstack/react-query";
import { useEffect } from "react";

import { API_BASE } from "@/lib/api/client";
import type { EventOut } from "@/lib/api/types";
import { currentToken, signOut } from "@/lib/auth";
import { createStore } from "@/lib/store";

import { invalidationsFor } from "./invalidate";
import { createRefresher } from "./refresh";

/**
 * Live updates for one route (ARCHITECTURE §5, ADR-015): WebSocket `/v1/ws/route/{id}`, SSE fallback. Keeps the
 * last `seq`, resumes from it after a drop (the server replays the gap or says `resync`), and turns each event into
 * TanStack Query invalidations. The screens never read events directly, except the last sale line.
 */
export type LiveStatus = "connecting" | "live" | "reconnecting" | "paused";
export type LastSale = { at: string; shopId: string; items: { item_id: string; qty: number }[] };
export type LiveState = { status: LiveStatus; transport: "ws" | "sse" | null; lastSale: LastSale | null };

export const liveStore = createStore<LiveState>({ status: "connecting", transport: null, lastSale: null });

const HEARTBEAT_MS = 15_000;
const WATCHDOG_MS = 2 * HEARTBEAT_MS + 5_000; // two missed pings → reconnect
/** A firewall that drops packets never fails a socket: give up on an unopened one after this long. */
const HANDSHAKE_MS = 6_000;
const BACKOFF_MS = [1_000, 2_000, 4_000, 8_000, 15_000];
const WS_FAILURES_BEFORE_SSE = 2;
const CONTROL = new Set(["ready", "resync", "ping", "pong", "error"]);
/** Close codes that retrying can't fix (routes.py): role can't use the stream, route not found. */
const FATAL = new Set([4403, 4404]);

function wsBase(): string {
  const env = process.env.NEXT_PUBLIC_WS_URL;
  if (env) return env.replace(/\/$/, "");
  const proto = window.location.protocol === "https:" ? "wss:" : "ws:";
  return `${proto}//${window.location.hostname}:8000`;
}

type Msg = Partial<Omit<EventOut, "type">> & { type: string; head_seq?: number; route_id?: string; code?: string };

export function useRouteLive(routeId: string | null) {
  const qc = useQueryClient();

  useEffect(() => {
    if (!routeId) return;
    let stopped = false;
    let lastSeq: number | null = null;
    let attempt = 0;
    let wsFailures = 0;
    let connected = false;
    let socket: WebSocket | null = null;
    let sseAbort: AbortController | null = null;
    let retryTimer: ReturnType<typeof setTimeout> | undefined;
    let watchdog: ReturnType<typeof setTimeout> | undefined;

    const setStatus = (status: LiveStatus, transport: LiveState["transport"]) =>
      liveStore.set((s) => ({ ...s, status, transport }));

    const refresher = createRefresher(qc);
    const invalidate = (type: Parameters<typeof invalidationsFor>[0]) => refresher.stale(invalidationsFor(type, routeId));

    /** Stop for good on codes retrying can't fix (routes.py close codes, also sent as SSE `error`). */
    let terminal = false;
    const endFor = (code: string | number | undefined): boolean => {
      const c = Number(code);
      if (c === 4401) {
        terminal = true;
        signOut();
        return true;
      }
      if (FATAL.has(c)) {
        terminal = true;
        setStatus("paused", null);
        return true;
      }
      return false;
    };

    const handle = (m: Msg) => {
      if (m.type === "error") {
        endFor(m.code);
        return;
      }
      if (CONTROL.has(m.type)) {
        if (typeof m.head_seq === "number") lastSeq = Math.max(lastSeq ?? 0, m.head_seq);
        if (m.type === "ready") {
          attempt = 0;
          wsFailures = 0;
          // First connect: the server replays nothing, and the pages read before the stream was up. Read again, or
          // whatever happened in between is missing while the bar says Live (ARCHITECTURE §5.4).
          if (!connected) invalidate("resync");
          connected = true;
        }
        refresher.heal();
        if (m.type === "resync") {
          lastSeq = m.head_seq ?? null;
          invalidate("resync");
        }
        setStatus("live", socket ? "ws" : "sse");
        return;
      }
      if (typeof m.seq === "number") {
        if (lastSeq !== null && m.seq <= lastSeq) return; // a replayed duplicate
        lastSeq = m.seq;
      }
      invalidate(m.type as EventOut["type"]);
      if (m.type === "demo.reset") liveStore.set((s) => ({ ...s, lastSale: null })); // a sale of the run before
      if (m.type === "sale.saved" && m.data) {
        const d = m.data as { shop_id?: string; item_qty?: { item_id: string; qty: number }[] };
        if (d.shop_id) {
          liveStore.set((s) => ({
            ...s,
            lastSale: { at: m.occurred_at ?? new Date().toISOString(), shopId: d.shop_id!, items: d.item_qty ?? [] },
          }));
        }
      }
    };

    /** Two missed pings on either transport: drop the connection at once and retry (a dead network can take
     * minutes to fire `onclose`). */
    const armWatchdog = (onDead: () => void, ms = WATCHDOG_MS) => {
      clearTimeout(watchdog);
      watchdog = setTimeout(onDead, ms);
    };

    const scheduleRetry = () => {
      if (stopped) return;
      setStatus("reconnecting", null);
      const wait = BACKOFF_MS[Math.min(attempt, BACKOFF_MS.length - 1)];
      attempt += 1;
      retryTimer = setTimeout(connect, wait);
    };

    const connectWs = (token: string) => {
      const ws = new WebSocket(`${wsBase()}/v1/ws/route/${routeId}`);
      socket = ws;
      let ready = false;
      const dead = () => {
        ws.onopen = ws.onclose = ws.onmessage = ws.onerror = null;
        ws.close();
        socket = null;
        if (!ready) wsFailures += 1;
        scheduleRetry();
      };
      armWatchdog(dead, HANDSHAKE_MS);
      ws.onopen = () => {
        ws.send(JSON.stringify({ type: "auth", token, last_seq: lastSeq, route_id: lastSeq === null ? null : routeId }));
        armWatchdog(dead);
      };
      ws.onmessage = (e) => {
        armWatchdog(dead);
        try {
          const m = JSON.parse(String(e.data)) as Msg;
          if (m.type === "ready" || m.type === "resync") ready = true;
          handle(m);
        } catch {
          // A malformed frame: ignore it; the next ping or event carries the cursor.
        }
      };
      ws.onclose = (e) => {
        clearTimeout(watchdog);
        socket = null;
        if (stopped || endFor(e.code)) return;
        if (!ready) wsFailures += 1;
        scheduleRetry();
      };
    };

    const connectSse = async (token: string) => {
      const abort = new AbortController();
      sseAbort = abort;
      armWatchdog(() => abort.abort());
      const q = lastSeq === null ? "" : `?after_seq=${lastSeq}`;
      try {
        const res = await fetch(`${API_BASE}/v1/routes/${routeId}/events/stream${q}`, {
          headers: { Authorization: `Bearer ${token}`, Accept: "text/event-stream" },
          signal: abort.signal,
        });
        if (endFor(res.status === 401 ? 4401 : res.status === 403 ? 4403 : res.status === 404 ? 4404 : undefined)) return;
        if (!res.ok || !res.body) throw new Error(`stream ${res.status}`);
        const reader = res.body.pipeThrough(new TextDecoderStream()).getReader();
        let buf = "";
        for (;;) {
          const { value, done } = await reader.read();
          if (done) break;
          armWatchdog(() => abort.abort());
          buf += value;
          let i: number;
          while ((i = buf.indexOf("\n\n")) >= 0) {
            const block = buf.slice(0, i);
            buf = buf.slice(i + 2);
            const data = block
              .split("\n")
              .filter((l) => l.startsWith("data:"))
              .map((l) => l.slice(5).trimStart())
              .join("\n");
            if (data) handle(JSON.parse(data) as Msg);
            if (terminal) return;
          }
        }
      } catch {
        // Network drop, watchdog abort or a malformed frame: retry below.
      } finally {
        clearTimeout(watchdog);
        abort.abort(); // never leave the old response open while a new one starts
      }
      if (!stopped && !terminal) scheduleRetry();
    };

    function connect() {
      if (stopped) return;
      const token = currentToken();
      if (!token) return signOut();
      setStatus(attempt === 0 ? "connecting" : "reconnecting", null);
      if (wsFailures < WS_FAILURES_BEFORE_SSE && typeof WebSocket !== "undefined") connectWs(token);
      else void connectSse(token);
    }

    connect();
    const onOnline = () => {
      if (liveStore.get().status !== "reconnecting") return; // back online: retry now, not after the backoff
      attempt = 0;
      if (socket || (sseAbort && !sseAbort.signal.aborted)) return; // one is already on its way: never open a second
      clearTimeout(retryTimer);
      connect();
    };
    window.addEventListener("online", onOnline);
    return () => {
      stopped = true;
      window.removeEventListener("online", onOnline);
      clearTimeout(retryTimer);
      clearTimeout(watchdog);
      refresher.stop();
      socket?.close(1000, "leaving");
      sseAbort?.abort();
      liveStore.set({ status: "connecting", transport: null, lastSale: null });
    };
  }, [routeId, qc]);
}
