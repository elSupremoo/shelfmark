import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { SpineLabel } from './SpineLabel';

describe('SpineLabel', () => {
  it('shows stacked lines visually and the full call number to screen readers', () => {
    const { container } = render(<SpineLabel callNumber="QA76.9.D3 D155916 1999" />);

    expect(screen.getByText('Call number QA76.9.D3 D155916 1999')).toHaveClass('visually-hidden');
    const lines = container.querySelectorAll('.spine__line');
    expect(Array.from(lines, (line) => line.textContent)).toEqual(['QA', '76.9', '.D3', 'D155916', '1999']);
    expect(container.querySelector('.spine__lines')).toHaveAttribute('aria-hidden', 'true');
  });

  it('says so when a record has no call number', () => {
    const { container } = render(<SpineLabel callNumber={null} />);

    expect(screen.getByText('No call number')).toBeVisible();
    expect(container.querySelector('.spine')).toHaveClass('spine--blank');
  });
});
