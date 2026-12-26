import type { Start } from "../puzzle/types";

// Clue cells are small and clues are of very different lengths, so each clue gets the largest text that fits its cell.
// Everything is in cell widths, so it works for any screen: 0.17 is 17% of a cell.

const LARGEST = 0.19;
const SMALLEST = 0.11;
/** Width of an average letter and height of a line, in font sizes (measured on the site's font, a little generous). */
const LETTER = 0.66;
const LINE = 1.1;

/** How many lines [text] takes when a line holds [perLine] letters; Infinity when a word doesn't fit on one
 *  (browsers can't hyphenate Macedonian, so it would break anywhere). */
export function linesFor(text: string, perLine: number): number {
  let lines = 1;
  let used = 0;
  for (const word of text.trim().split(/\s+/)) {
    if (word.length > perLine) return Infinity;
    if (used > 0 && used + 1 + word.length > perLine) { lines++; used = 0; }
    used += (used > 0 ? 1 : 0) + word.length;
  }
  return lines;
}

/** Text size for a clue, in cell widths. [split]: the cell holds two clues, one above the other. */
export function clueSize(text: string, start: Start, split: boolean): number {
  // The arrow takes a strip on the edge where the answer starts.
  const width = start === "right" ? 0.79 : 0.93;
  const height = (split ? 0.5 : 1) - (start === "below" ? 0.21 : 0.07);
  for (let size = LARGEST; size > SMALLEST; size -= 0.005) {
    if (linesFor(text, Math.floor(width / (size * LETTER))) * size * LINE <= height) return Number(size.toFixed(3));
  }
  return SMALLEST;
}
