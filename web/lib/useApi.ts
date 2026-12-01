"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { apiGet } from "./api";

interface State<T> {
  data: T | null;
  error: string | null;
  loading: boolean;
}

/**
 * Fetches an API path and keeps it fresh.
 * `refreshMs` may depend on the data (e.g. poll faster while a match is live);
 * return 0/undefined to stop polling. Polling pauses while the tab is hidden.
 */
export function useApi<T>(path: string | null, refreshMs?: number | ((data: T) => number | undefined)) {
  const [state, setState] = useState<State<T>>({ data: null, error: null, loading: !!path });
  const refreshRef = useRef(refreshMs);
  refreshRef.current = refreshMs;
  const [tick, setTick] = useState(0);
  const prevPath = useRef<string | null>(null);
  const reload = useCallback(() => setTick((t) => t + 1), []);

  useEffect(() => {
    if (!path) return;
    let cancelled = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    let controller: AbortController | undefined;

    const schedule = (data: T | null) => {
      const r = refreshRef.current;
      const ms = typeof r === "function" ? (data ? r(data) : 30_000) : r;
      if (ms && !cancelled) timer = setTimeout(load, ms);
    };

    async function load() {
      clearTimeout(timer);
      if (document.hidden) return; // resumes on visibilitychange
      controller?.abort();
      controller = new AbortController();
      try {
        const data = await apiGet<T>(path!, controller.signal);
        if (cancelled) return;
        setState({ data, error: null, loading: false });
        schedule(data);
      } catch (err) {
        if (cancelled || (err as Error).name === "AbortError") return;
        setState((s) => ({ data: s.data, error: (err as Error).message, loading: false }));
        schedule(null);
      }
    }

    const onVisible = () => {
      if (!document.hidden) load();
    };

    // A new path (e.g. another day) must not show the previous path's data.
    const pathChanged = prevPath.current !== path;
    prevPath.current = path;
    setState((s) => ({ data: pathChanged ? null : s.data, error: null, loading: true }));
    load();
    document.addEventListener("visibilitychange", onVisible);
    return () => {
      cancelled = true;
      clearTimeout(timer);
      controller?.abort();
      document.removeEventListener("visibilitychange", onVisible);
    };
  }, [path, tick]);

  return { ...state, reload };
}
