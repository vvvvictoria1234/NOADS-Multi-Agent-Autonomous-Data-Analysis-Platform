import { onUnmounted, ref } from 'vue';
import type { SseEvent } from '@/types';

interface UseSseOptions {
  /** Called for every parsed event. */
  onEvent: (e: SseEvent) => void;
  /** Optional override for retry delays in ms; default is 1s/3s/10s. */
  retries?: number[];
}

/**
 * Wraps EventSource for a Vue setup() block.
 *
 * - Auth uses the `noads_token` cookie set by the auth store; EventSource
 *   can't carry custom headers (frontend-pages §14.3 / SecurityConfig).
 * - On disconnect, retries with the documented backoff. After exhaustion the
 *   `error` ref is populated and consumers usually surface a "请刷新" banner.
 * - The composable returns a `disconnect` callback so the page can drop the
 *   stream early (e.g. on cancel).
 */
export function useSseStream(url: string, opts: UseSseOptions) {
  const connected = ref(false);
  const error = ref<string | null>(null);
  const retryAttempts = opts.retries ?? [1_000, 3_000, 10_000];

  let source: EventSource | null = null;
  let retryIndex = 0;
  let retryTimer: ReturnType<typeof setTimeout> | null = null;
  let stopped = false;

  function open() {
    if (stopped) return;
    try {
      source = new EventSource(url, { withCredentials: true });
    } catch (e) {
      error.value = (e as Error).message ?? 'EventSource init failed';
      return;
    }

    source.onopen = () => {
      connected.value = true;
      error.value = null;
      retryIndex = 0;
    };

    source.onmessage = (ev) => {
      if (!ev.data) return;
      try {
        opts.onEvent(JSON.parse(ev.data) as SseEvent);
      } catch (e) {
        // Malformed frame — log to console and keep the stream alive.
        console.warn('[sse] non-JSON frame', ev.data, e);
      }
    };

    source.onerror = () => {
      connected.value = false;
      source?.close();
      source = null;
      if (stopped) return;
      const delay = retryAttempts[retryIndex];
      if (delay == null) {
        error.value = '连接中断，请刷新页面';
        return;
      }
      retryIndex++;
      retryTimer = setTimeout(open, delay);
    };
  }

  function disconnect() {
    stopped = true;
    if (retryTimer) clearTimeout(retryTimer);
    source?.close();
    source = null;
    connected.value = false;
  }

  open();
  onUnmounted(disconnect);

  return { connected, error, disconnect };
}
