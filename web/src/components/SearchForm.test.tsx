import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { SearchForm } from './SearchForm';

describe('SearchForm', () => {
  it('has a labelled search box and a labelled group of sources', () => {
    render(<SearchForm initialQuery="" initialSources={[]} onSearch={vi.fn()} />);

    expect(screen.getByRole('search')).toBeInTheDocument();
    expect(screen.getByRole('searchbox', { name: 'Title, author, subject or keyword' })).toBeInTheDocument();
    expect(screen.getByRole('group', { name: 'Sources' })).toBeInTheDocument();
    expect(screen.getAllByRole('checkbox', { checked: true })).toHaveLength(3);
  });

  it('submits the trimmed query with the selected sources in a stable order', async () => {
    const onSearch = vi.fn();
    const user = userEvent.setup();
    render(<SearchForm initialQuery="" initialSources={[]} onSearch={onSearch} />);

    await user.click(screen.getByRole('checkbox', { name: 'Library of Congress' }));
    await user.click(screen.getByRole('checkbox', { name: 'Library of Congress' }));
    await user.click(screen.getByRole('checkbox', { name: 'Open Library' }));
    await user.type(screen.getByRole('searchbox'), '  shipwreck archaeology {Enter}');

    expect(onSearch).toHaveBeenCalledWith('shipwreck archaeology', ['loc', 'local']);
  });

  it('explains an empty query instead of searching', async () => {
    const onSearch = vi.fn();
    const user = userEvent.setup();
    render(<SearchForm initialQuery="" initialSources={[]} onSearch={onSearch} />);

    await user.click(screen.getByRole('button', { name: 'Search' }));

    const box = screen.getByRole('searchbox');
    expect(box).toHaveAttribute('aria-invalid', 'true');
    expect(box).toHaveAccessibleDescription('Enter a title, author, subject or keyword.');
    expect(onSearch).not.toHaveBeenCalled();
  });

  it('requires at least one source', async () => {
    const onSearch = vi.fn();
    const user = userEvent.setup();
    render(<SearchForm initialQuery="maps" initialSources={['loc']} onSearch={onSearch} />);

    await user.click(screen.getByRole('checkbox', { name: 'Library of Congress' }));
    await user.click(screen.getByRole('button', { name: 'Search' }));

    expect(screen.getByText('Choose at least one source.')).toBeInTheDocument();
    expect(onSearch).not.toHaveBeenCalled();
  });
});
