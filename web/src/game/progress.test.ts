import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { beforeEach, describe, expect, it } from "vitest";
import { buildModel, type Key } from "../puzzle/model";
import type { Puzzle } from "../puzzle/types";
import { restore, save, statusOf } from "./progress";
import { type Action, type GameState, initialState, reduce } from "./state";

const puzzle: Puzzle = JSON.parse(readFileSync(resolve(__dirname, "fixtures/classic.json"), "utf8"));
const model = buildModel(puzzle);
const KEY = "skandi-classic";
const data = new Map<string, string>();
const store = {
  getItem: (k: string) => data.get(k) ?? null,
  setItem: (k: string, v: string) => void data.set(k, v),
  removeItem: (k: string) => void data.delete(k),
};
const run = (from: GameState, ...actions: Action[]) => actions.reduce((s, a) => reduce(model, s, a), from);
const solve = () => {
  let s = initialState(model);
  for (const key of model.letterKeys) { const c = model.cells.flat().find((x) => `${x.row},${x.col}` === key)!; s = { ...s, letters: { ...s.letters, [key]: c.kind === "letter" ? c.solution : "" } }; }
  return run({ ...s, letters: Object.fromEntries(Object.entries(s.letters).slice(1)) as Record<Key, string>, cursor: model.letterKeys[0] }, { type: "reveal" });
};

describe("saved progress", () => {
  beforeEach(() => data.clear());

  it("starts empty when nothing is saved", () => {
    expect(restore(model, store)).toEqual(initialState(model));
    expect(statusOf("classic", store)).toBeUndefined();
  });
  it("brings back letters and revealed cells, at the first gap", () => {
    const s = run(initialState(model), { type: "type", letter: "Л" }, { type: "reveal" });
    save(puzzle, s, store);
    const back = restore(model, store);
    expect(back.letters).toEqual(s.letters);
    expect(back.revealed).toEqual(s.revealed);
    expect(back.cursor).toBe(model.entries[0].cells[2]);
    expect(statusOf("classic", store)).toBe("started");
  });
  it("a solved puzzle stays solved, without repeating the win message", () => {
    const s = solve();
    expect(s.solved).toBe(true);
    save(puzzle, s, store);
    expect(restore(model, store).solved).toBe(true);
    expect(restore(model, store).toast).toBeUndefined();
    expect([s.won, restore(model, store).won]).toEqual([true, undefined]);
    expect(statusOf("classic", store)).toBe("solved");
    // „Почни одново“ clears it.
    save(puzzle, run(s, { type: "restart" }), store);
    expect(data.size).toBe(0);
  });
  it("is dropped when the puzzle itself changed", () => {
    save({ ...puzzle, grid: ["old"] }, run(initialState(model), { type: "type", letter: "Л" }), store);
    expect(restore(model, store).letters).toEqual({});
  });
  it("survives broken data and missing or failing storage", () => {
    for (const bad of ["{", "null", "[]", "3", '{"grid":"x"}']) {
      data.set(KEY, bad);
      expect(restore(model, store)).toEqual(initialState(model));
      expect(statusOf("classic", store)).toBeUndefined();
    }
    data.set(KEY, JSON.stringify({ grid: puzzle.grid.join("/"), letters: { "1,5": "LOL", "0,0": "А", "1,6": "О" }, revealed: ["9,9"], solved: true }));
    expect(restore(model, store).letters).toEqual({ "1,6": "О" });
    expect(restore(model, store).solved).toBe(false);
    expect(restore(model, null)).toEqual(initialState(model));
    const full = { ...store, setItem: () => { throw new Error("full"); } };
    expect(() => save(puzzle, run(initialState(model), { type: "type", letter: "Л" }), full)).not.toThrow();
  });
});
