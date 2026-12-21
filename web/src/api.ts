export type SourceKey = 'loc' | 'openlibrary' | 'local';

export interface Holding {
  source: SourceKey;
  sourceLabel: string;
  id: string | null;
  url: string | null;
  path: string | null;
}

export interface ResultItem {
  title: string | null;
  authors: string[];
  publisher: string | null;
  year: number | null;
  isbns: string[];
  subjects: string[];
  callNumber: string | null;
  format: string | null;
  description: string | null;
  holdings: Holding[];
}

export interface SourceStatus {
  source: SourceKey;
  label: string;
  state: 'ok' | 'timeout' | 'error';
  returned: number;
  total: number | null;
  elapsedMillis: number;
  message: string | null;
}

export interface SearchResponse {
  query: string;
  page: number;
  pageSize: number;
  results: ResultItem[];
  sources: SourceStatus[];
}

export interface RecordResponse {
  source: SourceKey;
  sourceLabel: string;
  id: string;
  title: string | null;
  authors: string[];
  publisher: string | null;
  year: number | null;
  isbns: string[];
  subjects: string[];
  callNumber: string | null;
  format: string | null;
  description: string | null;
  url: string | null;
}

/** An RFC 9457 problem detail, as every API error is returned. */
export interface Problem {
  status: number;
  title?: string;
  detail?: string;
}

export class ApiError extends Error {
  readonly status: number;

  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export const SOURCES: { key: SourceKey; label: string }[] = [
  { key: 'loc', label: 'Library of Congress' },
  { key: 'openlibrary', label: 'Open Library' },
  { key: 'local', label: 'OAKTrust (harvested)' },
];

async function getJson<T>(url: string, signal?: AbortSignal): Promise<T> {
  let response: Response;
  try {
    response = await fetch(url, { headers: { Accept: 'application/json' }, signal });
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      throw error;
    }
    throw new ApiError(0, 'The search service could not be reached. Check that the server is running, then try again.');
  }
  if (!response.ok) {
    let message = `The server answered with status ${response.status}.`;
    try {
      const problem = (await response.json()) as Problem;
      message = problem.detail ?? problem.title ?? message;
    } catch {
      // The body was not a problem detail; keep the status message.
    }
    throw new ApiError(response.status, message);
  }
  return (await response.json()) as T;
}

export function search(query: string, sources: SourceKey[], page: number, signal?: AbortSignal) {
  const params = new URLSearchParams({ q: query, page: String(page) });
  if (sources.length > 0 && sources.length < SOURCES.length) {
    params.set('sources', sources.join(','));
  }
  return getJson<SearchResponse>(`/api/search?${params.toString()}`, signal);
}

export function fetchRecord(source: string, id: string, signal?: AbortSignal) {
  return getJson<RecordResponse>(`/api/records/${encodeURIComponent(source)}/${encodeURIComponent(id)}`, signal);
}
