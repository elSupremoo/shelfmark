import { spineLines } from '../callNumber';

interface Props {
  callNumber: string | null;
  size?: 'regular' | 'large';
}

/**
 * The call number as it would be printed on a book's spine label. Screen readers get the
 * call number as one string; the stacked lines are visual only.
 */
export function SpineLabel({ callNumber, size = 'regular' }: Props) {
  const lines = spineLines(callNumber);
  const blank = lines.length === 0;
  return (
    <div className={`spine spine--${size}${blank ? ' spine--blank' : ''}`}>
      <div className="spine__label">
        {blank ? (
          <span className="spine__none">No call number</span>
        ) : (
          <>
            <span className="visually-hidden">Call number {callNumber}</span>
            <span className="spine__lines" aria-hidden="true">
              {lines.map((line, index) => (
                <span key={`${index}-${line}`} className="spine__line">
                  {line}
                </span>
              ))}
            </span>
          </>
        )}
      </div>
    </div>
  );
}
