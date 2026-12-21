import type { MouseEvent } from 'react';
import type { ResultItem } from '../api';
import { navigate, searchHref } from '../router';
import { SpineLabel } from './SpineLabel';

function recordHref(source: string, id: string) {
  return `/records/${source}/${encodeURIComponent(id)}`;
}

/** Client-side navigation for internal links, leaving modified clicks to the browser. */
export function followInternal(event: MouseEvent<HTMLAnchorElement>) {
  if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
    return;
  }
  event.preventDefault();
  navigate(event.currentTarget.getAttribute('href') ?? '/');
}

export function byline(item: Pick<ResultItem, 'authors' | 'publisher' | 'year'>): string {
  const parts: string[] = [];
  if (item.authors.length > 0) {
    const shown = item.authors.slice(0, 3).join('; ');
    const more = item.authors.length - 3;
    parts.push(more > 0 ? `${shown}; and ${more} more` : shown);
  }
  const imprint = [item.publisher, item.year].filter((v) => v !== null && v !== undefined && v !== '').join(', ');
  if (imprint) parts.push(imprint);
  // Names that end in an initial ("Weber, M.") already supply the period.
  return parts.reduce((text, part) => (text ? `${text}${text.endsWith('.') ? ' ' : '. '}${part}` : part), '');
}

/**
 * A source can contribute more than one record to a merged result (a print and an e-book
 * catalog record, say); number them so the badges stay distinguishable.
 */
export function holdingLabel(holdings: ResultItem['holdings'], index: number): string {
  const holding = holdings[index];
  const sameSource = holdings.filter((h) => h.source === holding.source);
  if (sameSource.length === 1) return holding.sourceLabel;
  const position = holdings.slice(0, index + 1).filter((h) => h.source === holding.source).length;
  return `${holding.sourceLabel} (${position} of ${sameSource.length})`;
}

export function ResultCard({ item }: { item: ResultItem }) {
  const primary = item.holdings.find((h) => h.id);
  const title = item.title ?? 'Untitled';
  const subjects = item.subjects.slice(0, 6);
  return (
    <article className="result">
      <SpineLabel callNumber={item.callNumber} />
      <div className="result__body">
        <h3 className="result__title">
          {primary?.id ? (
            <a href={recordHref(primary.source, primary.id)} onClick={followInternal}>
              {title}
            </a>
          ) : (
            title
          )}
        </h3>
        {byline(item) && <p className="result__byline">{byline(item)}</p>}
        {item.format && <p className="result__format">{item.format}</p>}
        {subjects.length > 0 && (
          <ul className="result__subjects" aria-label="Subjects">
            {subjects.map((subject) => (
              <li key={subject}>
                <a href={searchHref(subject, [])} onClick={followInternal}>
                  {subject}
                </a>
              </li>
            ))}
          </ul>
        )}
        <div className="result__holdings">
          <span className="result__holdings-intro" aria-hidden="true">
            Found in
          </span>
          <ul className="badges" aria-label="Found in">
            {item.holdings.map((holding, index) => {
              const label = holdingLabel(item.holdings, index);
              return (
                <li key={`${holding.source}-${holding.id ?? index}`} className={`badge badge--${holding.source}`}>
                  {holding.id ? (
                    <a href={recordHref(holding.source, holding.id)} onClick={followInternal}>
                      {label}
                    </a>
                  ) : (
                    label
                  )}
                </li>
              );
            })}
          </ul>
        </div>
      </div>
    </article>
  );
}
