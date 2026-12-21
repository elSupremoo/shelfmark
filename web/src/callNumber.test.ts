import { describe, expect, it } from 'vitest';
import { spineLines } from './callNumber';

describe('spineLines', () => {
  it('stacks an LC call number the way a spine label prints it', () => {
    expect(spineLines('QA76.9.D3 D155916 1999')).toEqual(['QA', '76.9', '.D3', 'D155916', '1999']);
    expect(spineLines('QA76.9.I52 H43 2019')).toEqual(['QA', '76.9', '.I52', 'H43', '2019']);
  });

  it('puts each cutter of a double cutter on its own line', () => {
    expect(spineLines('QA76.73.P98M42 2017')).toEqual(['QA', '76.73', '.P98', 'M42', '2017']);
  });

  it('handles class-only numbers and single-letter classes', () => {
    expect(spineLines('QA76.9.I52')).toEqual(['QA', '76.9', '.I52']);
    expect(spineLines('Z699.A1')).toEqual(['Z', '699', '.A1']);
  });

  it('falls back to whitespace for numbers that are not LC-shaped', () => {
    expect(spineLines('025.04 B123')).toEqual(['025.04', 'B123']);
  });

  it('returns nothing when there is no call number', () => {
    expect(spineLines(null)).toEqual([]);
    expect(spineLines('  ')).toEqual([]);
  });
});
