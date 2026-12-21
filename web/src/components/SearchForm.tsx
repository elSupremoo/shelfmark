import { useId, useState, type FormEvent } from 'react';
import { SOURCES, type SourceKey } from '../api';

interface Props {
  initialQuery: string;
  initialSources: SourceKey[];
  onSearch: (query: string, sources: SourceKey[]) => void;
}

export const MAX_QUERY_LENGTH = 200;

export function SearchForm({ initialQuery, initialSources, onSearch }: Props) {
  const [query, setQuery] = useState(initialQuery);
  const [sources, setSources] = useState<SourceKey[]>(
    initialSources.length > 0 ? initialSources : SOURCES.map((s) => s.key),
  );
  const [error, setError] = useState<{ field: 'query' | 'sources'; message: string } | null>(null);
  const id = useId();

  function toggle(key: SourceKey) {
    setSources((current) => (current.includes(key) ? current.filter((k) => k !== key) : [...current, key]));
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    const trimmed = query.trim();
    if (!trimmed) {
      setError({ field: 'query', message: 'Enter a title, author, subject or keyword.' });
      return;
    }
    if (sources.length === 0) {
      setError({ field: 'sources', message: 'Choose at least one source.' });
      return;
    }
    setError(null);
    // Keep the order of SOURCES so URLs are stable regardless of click order.
    onSearch(
      trimmed,
      SOURCES.map((s) => s.key).filter((k) => sources.includes(k)),
    );
  }

  const queryErrorId = `${id}-query-error`;
  const sourcesErrorId = `${id}-sources-error`;

  return (
    <form className="search" role="search" onSubmit={submit} noValidate>
      <label className="search__label" htmlFor={`${id}-q`}>
        Title, author, subject or keyword
      </label>
      <div className="search__row">
        <input
          id={`${id}-q`}
          className="search__input"
          type="search"
          name="q"
          value={query}
          maxLength={MAX_QUERY_LENGTH}
          autoComplete="off"
          spellCheck={false}
          aria-invalid={error?.field === 'query' || undefined}
          aria-describedby={error?.field === 'query' ? queryErrorId : undefined}
          onChange={(event) => setQuery(event.target.value)}
        />
        <button className="button button--primary" type="submit">
          Search
        </button>
      </div>
      {error?.field === 'query' && (
        <p id={queryErrorId} className="field-error">
          {error.message}
        </p>
      )}
      <fieldset
        className="search__sources"
        aria-invalid={error?.field === 'sources' || undefined}
        aria-describedby={error?.field === 'sources' ? sourcesErrorId : undefined}
      >
        <legend>Sources</legend>
        {SOURCES.map((source) => (
          <label key={source.key} className="checkbox">
            <input
              type="checkbox"
              name="sources"
              value={source.key}
              checked={sources.includes(source.key)}
              onChange={() => toggle(source.key)}
            />
            {source.label}
          </label>
        ))}
      </fieldset>
      {error?.field === 'sources' && (
        <p id={sourcesErrorId} className="field-error">
          {error.message}
        </p>
      )}
    </form>
  );
}
