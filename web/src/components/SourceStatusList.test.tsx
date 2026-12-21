import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { SourceStatus } from '../api';
import { SourceStatusList, statusSentence } from './SourceStatusList';

const ok: SourceStatus = {
  source: 'loc',
  label: 'Library of Congress',
  state: 'ok',
  returned: 10,
  total: 425,
  elapsedMillis: 812,
  message: null,
};

const timedOut: SourceStatus = {
  source: 'openlibrary',
  label: 'Open Library',
  state: 'timeout',
  returned: 0,
  total: null,
  elapsedMillis: 6000,
  message: 'Open Library did not respond in time',
};

const emptyIndex: SourceStatus = {
  source: 'local',
  label: 'OAKTrust (harvested)',
  state: 'ok',
  returned: 0,
  total: 0,
  elapsedMillis: 3,
  message: 'No records have been harvested yet.',
};

describe('SourceStatusList', () => {
  it('lists each source with its match count or explanation', () => {
    render(<SourceStatusList sources={[ok, timedOut, emptyIndex]} />);

    const items = screen.getAllByRole('listitem');
    expect(items[0]).toHaveTextContent('Library of Congress 425 matches.');
    expect(items[1]).toHaveTextContent('Open Library did not respond in time');
    expect(items[2]).toHaveTextContent('OAKTrust (harvested) No records have been harvested yet.');
  });

  it('explains that the other sources are still shown when one fails', () => {
    render(<SourceStatusList sources={[ok, timedOut]} />);
    expect(screen.getByText('Results from the other sources are shown below.')).toBeInTheDocument();
  });

  it('adds no failure note when every source answered', () => {
    render(<SourceStatusList sources={[ok]} />);
    expect(screen.queryByText(/other sources/)).not.toBeInTheDocument();
  });

  it('builds sentences for the live region', () => {
    expect(statusSentence(ok)).toBe('Library of Congress: 425 matches.');
    expect(statusSentence(timedOut)).toBe('Open Library did not respond in time');
  });
});
