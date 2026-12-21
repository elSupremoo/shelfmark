import { render, screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { ResultItem } from '../api';
import { byline, holdingLabel, ResultCard } from './ResultCard';

const item: ResultItem = {
  title: 'Mobile data visualization',
  authors: ['Lee, Bongshin'],
  publisher: 'CRC Press',
  year: 2022,
  isbns: ['9780367548421'],
  subjects: ['Information visualization', 'Mobile computing'],
  callNumber: 'QA76.9.I52 M63 2022',
  format: 'Book',
  description: null,
  holdings: [
    { source: 'loc', sourceLabel: 'Library of Congress', id: '2021037816', url: null, path: '/api/records/loc/2021037816' },
    { source: 'openlibrary', sourceLabel: 'Open Library', id: 'OL1W', url: null, path: '/api/records/openlibrary/OL1W' },
  ],
};

describe('ResultCard', () => {
  it('links the title to the record view of the primary source', () => {
    render(<ResultCard item={item} />);
    expect(screen.getByRole('link', { name: 'Mobile data visualization' })).toHaveAttribute(
      'href',
      '/records/loc/2021037816',
    );
  });

  it('shows a badge for every source that holds the item', () => {
    render(<ResultCard item={item} />);
    const badges = within(screen.getByRole('list', { name: 'Found in' })).getAllByRole('link');
    expect(badges.map((badge) => badge.textContent)).toEqual(['Library of Congress', 'Open Library']);
    expect(badges[1]).toHaveAttribute('href', '/records/openlibrary/OL1W');
  });

  it('turns subjects into new searches', () => {
    render(<ResultCard item={item} />);
    const subjects = within(screen.getByRole('list', { name: 'Subjects' })).getAllByRole('link');
    expect(subjects[0]).toHaveAttribute('href', '/?q=Information+visualization');
  });

  it('shows the call number on the spine label', () => {
    render(<ResultCard item={item} />);
    expect(screen.getByText('Call number QA76.9.I52 M63 2022')).toBeInTheDocument();
  });

  it('numbers badges when one source holds two records of the same item', () => {
    const twoCatalogRecords = [item.holdings[0], { ...item.holdings[0], id: '2021702139' }, item.holdings[1]];
    expect(twoCatalogRecords.map((_, index) => holdingLabel(twoCatalogRecords, index))).toEqual([
      'Library of Congress (1 of 2)',
      'Library of Congress (2 of 2)',
      'Open Library',
    ]);
  });

  it('writes a short byline without inventing missing parts', () => {
    expect(byline(item)).toBe('Lee, Bongshin. CRC Press, 2022');
    expect(byline({ authors: [], publisher: null, year: 2001 })).toBe('2001');
    expect(byline({ authors: ['A', 'B', 'C', 'D', 'E'], publisher: null, year: null })).toBe('A; B; C; and 2 more');
  });

  it('does not double the period after a trailing initial', () => {
    expect(byline({ authors: ['Weber, M.'], publisher: 'Cherry Lake Press', year: 2020 })).toBe(
      'Weber, M. Cherry Lake Press, 2020',
    );
  });
});
