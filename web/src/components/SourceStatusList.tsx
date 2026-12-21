import type { SourceStatus } from '../api';

function describe(status: SourceStatus): string {
  if (status.state === 'ok') {
    if (status.message) return status.message;
    if (status.total === 0 || (status.total === null && status.returned === 0)) return 'No matches.';
    if (status.total !== null) {
      return `${status.total.toLocaleString('en-US')} ${status.total === 1 ? 'match' : 'matches'}.`;
    }
    return `${status.returned} shown.`;
  }
  return status.message ?? `${status.label} could not be searched.`;
}

export function statusSentence(status: SourceStatus): string {
  return status.state === 'ok' ? `${status.label}: ${describe(status)}` : describe(status);
}

/** One line per source, so a slow or failing source is explained rather than silently missing. */
export function SourceStatusList({ sources }: { sources: SourceStatus[] }) {
  const anyFailed = sources.some((s) => s.state !== 'ok');
  return (
    <div className="source-status">
      <ul className="source-status__list">
        {sources.map((status) => (
          <li key={status.source} className={`source-status__item source-status__item--${status.state}`}>
            {status.state === 'ok' ? (
              <>
                <span className="source-status__name">{status.label}</span> {describe(status)}
              </>
            ) : (
              describe(status)
            )}
          </li>
        ))}
      </ul>
      {anyFailed && <p className="source-status__note">Results from the other sources are shown below.</p>}
    </div>
  );
}
