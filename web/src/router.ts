import { useSyncExternalStore } from 'react';

/**
 * A very small history-based router: the app has two views, so a dependency would be more
 * code than it saves. Paths are real URLs, and the server forwards /records/* to index.html.
 */
export type Route =
  | { view: 'search'; query: string; sources: string[]; page: number }
  | { view: 'record'; source: string; id: string };

const listeners = new Set<() => void>();

function subscribe(listener: () => void) {
  listeners.add(listener);
  window.addEventListener('popstate', listener);
  return () => {
    listeners.delete(listener);
    window.removeEventListener('popstate', listener);
  };
}

function snapshot() {
  return window.location.pathname + window.location.search;
}

export function parseRoute(location: string): Route {
  const url = new URL(location, 'http://localhost');
  const record = url.pathname.match(/^\/records\/([a-z]+)\/([A-Za-z0-9._-]+)\/?$/);
  if (record) {
    return { view: 'record', source: record[1], id: record[2] };
  }
  const page = Number.parseInt(url.searchParams.get('page') ?? '1', 10);
  const sources = (url.searchParams.get('sources') ?? '').split(',').filter(Boolean);
  return {
    view: 'search',
    query: url.searchParams.get('q') ?? '',
    sources,
    page: Number.isFinite(page) && page > 0 ? page : 1,
  };
}

export function searchHref(query: string, sources: string[], page = 1) {
  const params = new URLSearchParams();
  if (query) params.set('q', query);
  if (sources.length > 0) params.set('sources', sources.join(','));
  if (page > 1) params.set('page', String(page));
  const qs = params.toString();
  return qs ? `/?${qs}` : '/';
}

export function navigate(href: string) {
  if (href === snapshot()) return;
  window.history.pushState({ fromApp: true }, '', href);
  listeners.forEach((listener) => listener());
}

export function useRoute(): Route {
  const location = useSyncExternalStore(subscribe, snapshot, () => '/');
  return parseRoute(location);
}
