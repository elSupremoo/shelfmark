import { useEffect, useRef, useState } from 'react';
import { ApiError, search, SOURCES, type SearchResponse, type SourceKey } from '../api';
import { navigate, searchHref } from '../router';
import { followInternal, ResultCard } from './ResultCard';
import { SearchForm } from './SearchForm';
import { SourceStatusList, statusSentence } from './SourceStatusList';

type State =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'done'; data: SearchResponse }
  | { status: 'error'; message: string };

const EXAMPLES = ['data visualization', 'shipwreck archaeology', 'industrial heat pumps'];

function knownSources(keys: string[]): SourceKey[] {
  return SOURCES.map((s) => s.key).filter((k) => keys.includes(k));
}

export function announcement(state: State, query: string): string {
  if (state.status === 'loading') return `Searching for ${query}.`;
  if (state.status === 'error') return `Search failed. ${state.message}`;
  if (state.status !== 'done') return '';
  const count = state.data.results.length;
  const lead = count === 0 ? `No matches for ${query}.` : `${count} ${count === 1 ? 'result' : 'results'} for ${query}.`;
  const problems = state.data.sources.filter((s) => s.state !== 'ok').map(statusSentence);
  return [lead, ...problems].join(' ');
}

export function SearchPage({ query, sources, page }: { query: string; sources: string[]; page: number }) {
  const [state, setState] = useState<State>({ status: 'idle' });
  const [attempt, setAttempt] = useState(0);
  const selected = knownSources(sources);
  const sourcesKey = selected.join(',');
  const resultsHeading = useRef<HTMLHeadingElement>(null);
  const focusResults = useRef(false);

  useEffect(() => {
    if (!query.trim()) {
      setState({ status: 'idle' });
      return;
    }
    const controller = new AbortController();
    setState({ status: 'loading' });
    search(query, sourcesKey ? (sourcesKey.split(',') as SourceKey[]) : [], page, controller.signal)
      .then((data) => setState({ status: 'done', data }))
      .catch((error: unknown) => {
        if (controller.signal.aborted) return;
        const message = error instanceof ApiError ? error.message : 'Something went wrong while searching.';
        setState({ status: 'error', message });
      });
    return () => controller.abort();
  }, [query, sourcesKey, page, attempt]);

  useEffect(() => {
    // After paging, move focus to the new results so keyboard users are not left on a button
    // that no longer exists.
    if (state.status === 'done' && focusResults.current) {
      focusResults.current = false;
      resultsHeading.current?.focus();
    }
  }, [state]);

  function onSearch(nextQuery: string, nextSources: SourceKey[]) {
    const all = nextSources.length === SOURCES.length;
    navigate(searchHref(nextQuery, all ? [] : nextSources));
  }

  function goToPage(nextPage: number) {
    focusResults.current = true;
    navigate(searchHref(query, selected.length === SOURCES.length ? [] : selected, nextPage));
  }

  const hasMore =
    state.status === 'done' &&
    state.data.sources.some((s) => s.total !== null && s.total > state.data.page * state.data.pageSize);

  return (
    <>
      <section className={query ? 'intro intro--compact' : 'intro'} aria-labelledby="page-title">
        <h1 id="page-title" className="intro__title">
          Search three library sources at once
        </h1>
        {state.status === 'idle' && (
          <p className="intro__lede">
            The Library of Congress catalog, Open Library and Texas A&amp;M&rsquo;s OAKTrust repository, searched
            together. Duplicates are merged, so each item appears once with every source that holds it.
          </p>
        )}
        <SearchForm key={`${query}|${sourcesKey}`} initialQuery={query} initialSources={selected} onSearch={onSearch} />
      </section>

      <div className="visually-hidden" role="status" aria-live="polite" aria-atomic="true">
        {announcement(state, query)}
      </div>

      {state.status === 'idle' && (
        <section className="about" aria-labelledby="about-title">
          <h2 id="about-title" className="about__title">
            What gets searched
          </h2>
          <dl className="about__sources">
            <div>
              <dt>Library of Congress</dt>
              <dd>The national catalog, searched live over SRU. Records carry LC call numbers and subject headings.</dd>
            </div>
            <div>
              <dt>Open Library</dt>
              <dd>Searched live. One entry per work, listing the ISBNs of its editions.</dd>
            </div>
            <div>
              <dt>OAKTrust (harvested)</dt>
              <dd>
                Theses, reports and digitized collections from Texas A&amp;M, harvested over OAI-PMH into a local
                index.
              </dd>
            </div>
          </dl>
          <h2 className="about__title">Example searches</h2>
          <ul className="examples">
            {EXAMPLES.map((example) => (
              <li key={example}>
                <a href={searchHref(example, [])} onClick={followInternal}>
                  {example}
                </a>
              </li>
            ))}
          </ul>
        </section>
      )}

      {state.status === 'loading' && (
        <section className="state state--loading" aria-busy="true" aria-labelledby="loading-title">
          <h2 id="loading-title" className="state__title">
            Searching
          </h2>
          <p>
            Asking{' '}
            {(selected.length > 0 ? SOURCES.filter((s) => selected.includes(s.key)) : SOURCES)
              .map((s) => s.label)
              .join(', ')}
            .
          </p>
          <div className="progress" aria-hidden="true">
            <span />
          </div>
        </section>
      )}

      {state.status === 'error' && (
        <section className="state state--error" aria-labelledby="error-title">
          <h2 id="error-title" className="state__title">
            The search did not complete
          </h2>
          <p>{state.message}</p>
          <button className="button" type="button" onClick={() => setAttempt((n) => n + 1)}>
            Try again
          </button>
        </section>
      )}

      {state.status === 'done' && (
        <section className="results" aria-labelledby="results-title">
          <h2 id="results-title" className="results__title" tabIndex={-1} ref={resultsHeading}>
            {state.data.results.length === 0 ? (
              <>No matches for &ldquo;{state.data.query}&rdquo;</>
            ) : (
              <>
                Results for &ldquo;{state.data.query}&rdquo;
                {state.data.page > 1 && <span className="results__page">, page {state.data.page}</span>}
              </>
            )}
          </h2>
          <SourceStatusList sources={state.data.sources} />
          {state.data.results.length === 0 ? (
            <p className="results__empty">
              Check the spelling, try fewer or broader words, or include more sources.
            </p>
          ) : (
            <ol className="results__list">
              {state.data.results.map((item, index) => (
                <li key={`${item.holdings[0]?.source}-${item.holdings[0]?.id ?? index}`}>
                  <ResultCard item={item} />
                </li>
              ))}
            </ol>
          )}
          {(state.data.page > 1 || hasMore) && (
            <nav className="pagination" aria-label="Result pages">
              {state.data.page > 1 && (
                <button className="button" type="button" onClick={() => goToPage(state.data.page - 1)}>
                  Previous page
                </button>
              )}
              {hasMore && (
                <button className="button" type="button" onClick={() => goToPage(state.data.page + 1)}>
                  Next page
                </button>
              )}
            </nav>
          )}
        </section>
      )}
    </>
  );
}
