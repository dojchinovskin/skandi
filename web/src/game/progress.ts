import { type Key, LETTERS, type Model } from "../puzzle/model";
import type { Puzzle } from "../puzzle/types";
import { type GameState, initialState, isComplete } from "./state";

// Saves each puzzle's progress in this browser (localStorage: a small string map that survives closing
// the page, like UserDefaults / SharedPreferences). Storage can be missing, full or hold anything, so
// every read is checked and every failure just means "no saved progress".

type Store = Pick<Storage, "getItem" | "setItem" | "removeItem">;
export type Status = "solved" | "started";

interface Saved {
  grid: string; // the grid it was typed into; a corrected puzzle file starts fresh
  letters: Record<string, string>;
  revealed: string[];
  solved: boolean; // for the archive list, which doesn't load the puzzles
}

// Prefixed: all GitHub Pages sites of one account share the same storage.
const keyFor = (id: string) => `skandi-${id}`;
const gridOf = (p: Puzzle) => p.grid.join("/");

function browserStore(): Store | null {
  try { return window.localStorage; } catch { return null; }
}

function read(id: string, store: Store | null): Saved | null {
  try {
    const d = JSON.parse(store?.getItem(keyFor(id)) ?? "null");
    const ok = d && typeof d.grid === "string" && d.letters && typeof d.letters === "object" && Array.isArray(d.revealed);
    return ok ? (d as Saved) : null;
  } catch { return null; }
}

/** The state to start with: the saved grid, or an empty one. */
export function restore(model: Model, store: Store | null = browserStore()): GameState {
  const fresh = initialState(model);
  const saved = read(model.puzzle.id, store);
  if (!saved || saved.grid !== gridOf(model.puzzle)) return fresh;
  const letters: Record<Key, string> = {};
  for (const k of model.letterKeys) {
    const v = saved.letters[k];
    if (typeof v === "string" && v.length === 1 && LETTERS.includes(v)) letters[k] = v;
  }
  const revealed = new Set(model.letterKeys.filter((k) => saved.revealed.includes(k) && letters[k]));
  // Continue at the first answer that still has a gap.
  const next = model.entries.find((e) => e.cells.some((k) => !letters[k])) ?? model.entries[0];
  const cursor = next.cells.find((k) => !letters[k]) ?? next.cells[0];
  return { ...fresh, letters, revealed, entry: next.index, cursor, solved: isComplete(model, letters) };
}

export function save(puzzle: Puzzle, s: GameState, store: Store | null = browserStore()) {
  try {
    if (Object.keys(s.letters).length === 0) store?.removeItem(keyFor(puzzle.id));
    else {
      const data: Saved = { grid: gridOf(puzzle), letters: s.letters, revealed: [...s.revealed], solved: s.solved };
      store?.setItem(keyFor(puzzle.id), JSON.stringify(data));
    }
  } catch { /* full or blocked: play on without saving */ }
}

export function statusOf(id: string, store: Store | null = browserStore()): Status | undefined {
  const saved = read(id, store);
  return saved ? (saved.solved === true ? "solved" : "started") : undefined;
}
