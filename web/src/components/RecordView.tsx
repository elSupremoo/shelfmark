import { useEffect, useRef, useState } from 'react';
import { ApiError, fetchRecord, type RecordResponse } from '../api';
import { searchHref } from '../router';
import { byline, followInternal } from './ResultCard';
import { SpineLabel } from './SpineLabel';

type State =
  | { status: 'loading' }
  | { status: 'done'; record: RecordResponse }
  | { status: 'error'; message: string; notFound: boolean };

function BackLink() {
  const cameFromApp = typeof window !== 'undefined' && window.history.state?.fromApp === true;
  if (cameFromApp) {
    return (
      <button className="link-button back" type="button" onClick={() => window.history.back()}>
        Back to results
      </button>
    );
  }
  return (
    <a className="back" href="/" onClick={followInternal}>
      New search
    </a>
  );
}

export function RecordView({ source, id }: { source: string; id: string }) {
  const [state, setState] = useState<State>({ status: 'loading' });
  const heading = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    const controller = new AbortController();
    setState({ status: 'loading' });
    fetchRecord(source, id, controller.signal)
      .then((record) => setState({ status: 'done', record }))
      .catch((error: unknown) => {
        if (controller.signal.aborted) return;
        const apiError = error instanceof ApiError ? error : null;
        setState({
          status: 'error',
          message: apiError?.message ?? 'Something went wrong while loading this record.',
          notFound: apiError?.status === 404,
        });
      });
    return () => controller.abort();
  }, [source, id]);

  useEffect(() => {
    if (state.status !== 'loading') {
      heading.current?.focus();
      if (state.status === 'done' && state.record.title) {
        document.title = `${state.record.title} | shelfmark`;
      }
    }
    return () => {
      document.title = 'shelfmark';
    };
  }, [state]);

  if (state.status === 'loading') {
    return (
      <section className="record" aria-busy="true">
        <BackLink />
        <p className="state__title">Loading record</p>
        <div className="progress" aria-hidden="true">
          <span />
        </div>
      </section>
    );
  }

  if (state.status === 'error') {
    return (
      <section className="record state state--error">
        <BackLink />
        <h1 className="record__title" tabIndex={-1} ref={heading}>
          {state.notFound ? 'Record not found' : 'This record could not be loaded'}
        </h1>
        <p>{state.message}</p>
      </section>
    );
  }

  const { record } = state;
  const credit = byline(record);
  return (
    <article className="record">
      <BackLink />
      <div className="record__layout">
        <div className="record__main">
          <h1 className="record__title" tabIndex={-1} ref={heading}>
            {record.title ?? 'Untitled'}
          </h1>
          {credit && <p className="record__byline">{credit}</p>}
          <dl className="record__fields">
            {record.format && (
              <div>
                <dt>Format</dt>
                <dd>{record.format}</dd>
              </div>
            )}
            <div>
              <dt>Call number</dt>
              <dd>{record.callNumber ?? 'None recorded'}</dd>
            </div>
            {record.isbns.length > 0 && (
              <div>
                <dt>{record.isbns.length === 1 ? 'ISBN' : 'ISBNs'}</dt>
                <dd>{record.isbns.slice(0, 8).join(', ')}</dd>
              </div>
            )}
            {record.subjects.length > 0 && (
              <div>
                <dt>Subjects</dt>
                <dd>
                  <ul className="record__subjects">
                    {record.subjects.map((subject) => (
                      <li key={subject}>
                        <a href={searchHref(subject, [])} onClick={followInternal}>
                          {subject}
                        </a>
                      </li>
                    ))}
                  </ul>
                </dd>
              </div>
            )}
            <div>
              <dt>Source</dt>
              <dd>
                {record.sourceLabel}
                {record.url && (
                  <>
                    {' '}
                    (
                    <a href={record.url} rel="noopener noreferrer" target="_blank">
                      view the original record<span className="visually-hidden">, opens in a new tab</span>
                    </a>
                    )
                  </>
                )}
              </dd>
            </div>
          </dl>
          {record.description && (
            <section className="record__description" aria-labelledby="description-title">
              <h2 id="description-title">Description</h2>
              <p>{record.description}</p>
            </section>
          )}
        </div>
        <SpineLabel callNumber={record.callNumber} size="large" />
      </div>
    </article>
  );
}
