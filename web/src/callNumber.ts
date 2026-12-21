/**
 * Splits a Library of Congress call number into the lines printed on a spine label:
 * "QA76.9.D3 D155916 1999" becomes ["QA", "76.9", ".D3", "D155916", "1999"], and a double
 * cutter written without a space ("QA76.73.P98M42") is split into ".P98" and "M42".
 * Anything that is not LC-shaped is split on whitespace only.
 */
export function spineLines(callNumber: string | null | undefined): string[] {
  const trimmed = (callNumber ?? '').trim().replace(/\s+/g, ' ');
  if (!trimmed) return [];
  const lc = trimmed.match(/^([A-Z]{1,3})\s?(\d+(?:\.\d+)?)(.*)$/);
  if (!lc) return trimmed.split(' ');
  const [, letters, number, rest] = lc;
  const tail = rest
    .trim()
    .split(/\s+|(?=\.[A-Z])|(?<=\d)(?=[A-Z])/)
    .map((part) => part.trim())
    .filter(Boolean);
  return [letters, number, ...tail];
}
