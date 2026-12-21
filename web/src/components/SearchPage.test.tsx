import { render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { SearchResponse } from '../api';
import { SearchPage } from './SearchPage';

const response: SearchResponse = {
  query: 'data visualization',
  page: 1,
  pageSize: 10,
  results: [
    {
      title: 'Data visualization techniques',
      authors: ['Bajaj, Chandrajit'],
      publisher: 'Wiley',
      year: 1999,
      isbns: [],
      subjects: [],
      callNumber: 'QA76.9.D3 D155916 1999',
      format: 'Book',
      description: null,
      holdings: [{ source: 'loc', sourceLabel: 'Library of Congress', id: '00269187', url: null, path: null }],
    },
  ],
  sources: [
    { source: 'loc', label: 'Library of Congress', state: 'ok', returned: 1, total: 1, elapsedMillis: 400, message: null },
    {
      source: 'openlibrary',
      label: 'Open Library',
      state: 'timeout',
      returned: 0,
      total: null,
      elapsedMillis: 6000,
      message: 'Open Library did not respond in time',
    },
  ],
};

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('SearchPage', () => {
  it('announces the result count and any source that failed', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(JSON.stringify(response), { headers: { 'Content-Type': 'application/json' } })),
    );

    render(<SearchPage query="data visualization" sources={[]} page={1} />);

    expect(await screen.findByRole('heading', { name: /Results for/ })).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent(
      '1 result for data visualization. Open Library did not respond in time',
    );
  });

  it('shows the problem detail when the server rejects the search', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(
        async () =>
          new Response(JSON.stringify({ status: 400, title: 'Unknown source', detail: "Unknown source 'x'." }), {
            status: 400,
            headers: { 'Content-Type': 'application/problem+json' },
          }),
      ),
    );

    render(<SearchPage query="maps" sources={[]} page={1} />);

    expect(await screen.findByRole('heading', { name: 'The search did not complete' })).toBeInTheDocument();
    expect(screen.getByText("Unknown source 'x'.")).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('introduces the sources before the first search', () => {
    render(<SearchPage query="" sources={[]} page={1} />);
    expect(screen.getByRole('heading', { name: 'What gets searched' })).toBeInTheDocument();
  });
});
