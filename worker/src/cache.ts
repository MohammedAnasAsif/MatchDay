// Two-level cache for upstream responses:
//   1. an in-memory Map (per Worker instance, instant)
//   2. Cloudflare's edge cache (shared by instances in the same data centre)
// Entries are stored for a day but are only considered "fresh" for `ttl` seconds.
// When a refresh fails (rate limit, outage), the last good copy is served instead.

interface Entry {
  body: unknown;
  fetchedAt: number;
}

const memory = new Map<string, Entry>();
const inFlight = new Map<string, Promise<Entry>>();
const MAX_MEMORY_ENTRIES = 300;
const KEEP_SECONDS = 24 * 60 * 60;

function edgeCache(): Cache | null {
  // `caches.default` only exists on Cloudflare; skip it under Node.
  const c = (globalThis as { caches?: { default?: Cache } }).caches;
  return c?.default ?? null;
}

function cacheRequest(key: string): Request {
  return new Request(`https://cache.matchday.internal/${encodeURIComponent(key)}`);
}

async function readEdge(key: string): Promise<Entry | null> {
  const cache = edgeCache();
  if (!cache) return null;
  try {
    const res = await cache.match(cacheRequest(key));
    return res ? ((await res.json()) as Entry) : null;
  } catch {
    return null;
  }
}

async function writeEdge(key: string, entry: Entry): Promise<void> {
  const cache = edgeCache();
  if (!cache) return;
  try {
    await cache.put(
      cacheRequest(key),
      new Response(JSON.stringify(entry), {
        headers: { "content-type": "application/json", "cache-control": `max-age=${KEEP_SECONDS}` },
      }),
    );
  } catch {
    /* caching is best-effort */
  }
}

function remember(key: string, entry: Entry) {
  if (memory.size >= MAX_MEMORY_ENTRIES) {
    const oldest = memory.keys().next().value;
    if (oldest !== undefined) memory.delete(oldest);
  }
  memory.set(key, entry);
}

export interface CachedOptions<T> {
  /** How long (seconds) a copy stays fresh. May depend on the data, e.g. shorter while a match is live. */
  ttl: (body: T) => number;
  /** Optional hook to keep background work alive after the response (ctx.waitUntil on Cloudflare). */
  waitUntil?: (p: Promise<unknown>) => void;
}

export async function cached<T>(key: string, load: () => Promise<T>, opts: CachedOptions<T>): Promise<T> {
  let entry = memory.get(key) ?? (await readEdge(key));
  if (entry && Date.now() - entry.fetchedAt < opts.ttl(entry.body as T) * 1000) {
    if (!memory.has(key)) remember(key, entry);
    return entry.body as T;
  }

  let pending = inFlight.get(key);
  if (!pending) {
    pending = (async () => {
      const body = await load();
      const fresh = { body, fetchedAt: Date.now() };
      remember(key, fresh);
      const write = writeEdge(key, fresh);
      if (opts.waitUntil) opts.waitUntil(write);
      else await write;
      return fresh;
    })().finally(() => inFlight.delete(key));
    inFlight.set(key, pending);
  }

  try {
    entry = await pending;
    return entry.body as T;
  } catch (err) {
    if (entry) return entry.body as T; // serve stale rather than fail
    throw err;
  }
}

/** Test helper. */
export function clearMemoryCache() {
  memory.clear();
}
