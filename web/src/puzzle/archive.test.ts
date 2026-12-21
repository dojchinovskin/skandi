import { afterEach, describe, expect, it, vi } from "vitest";
import { type ArchiveEntry, choosePuzzle, loadArchive, todayInSkopje, visiblePuzzles } from "./archive";

const entries: ArchiveEntry[] = [
  { id: "0001", number: 1, date: "2026-11-15" },
  { id: "0002", number: 2, date: "2026-11-17" },
  { id: "0003", number: 3, date: "2026-12-22" },
  { id: "0004", number: 4, date: "2026-12-23" },
];

describe("todayInSkopje", () => {
  it("changes at midnight in Skopje: 23:00 UTC in winter, 22:00 UTC in summer", () => {
    expect(todayInSkopje(new Date("2026-12-21T22:59:59Z"))).toBe("2026-12-21");
    expect(todayInSkopje(new Date("2026-12-21T23:00:00Z"))).toBe("2026-12-22");
    expect(todayInSkopje(new Date("2026-07-04T21:59:59Z"))).toBe("2026-07-04");
    expect(todayInSkopje(new Date("2026-07-04T22:00:00Z"))).toBe("2026-07-05");
  });
});

describe("visiblePuzzles", () => {
  it("today and earlier, newest first", () =>
    expect(visiblePuzzles(entries, "2026-12-22").map((e) => e.number)).toEqual([3, 2, 1]));
  it("doesn't change the list it was given", () => expect(entries[0].number).toBe(1));
});

describe("choosePuzzle", () => {
  const at = (search: string, today = "2026-12-22") => choosePuzzle(search, entries, today);

  it("opens today's puzzle, or the last one before a gap", () => {
    expect(at("")).toEqual({ kind: "open", id: "0003" });
    expect(at("", "2026-12-21")).toEqual({ kind: "open", id: "0002" });
    expect(at("", "2027-06-01")).toEqual({ kind: "open", id: "0004" });
  });
  it("opens the one in ?p=, also without the zeros", () => {
    expect(at("?p=0001")).toEqual({ kind: "open", id: "0001" });
    expect(at("?p=1")).toEqual({ kind: "open", id: "0001" });
  });
  it("a future puzzle says when it comes out", () =>
    expect(at("?p=0004")).toEqual({ kind: "message", text: "Сложувалката бр. 4 излегува на 23 декември 2026." }));
  it("an unknown number is reported", () => expect(at("?p=0099")).toEqual({ kind: "message", text: "Сложувалката 0099 не е пронајдена." }));
  it("nonsense in ?p= opens today's", () => {
    for (const p of ["", "../secret", "ABC", "index"]) expect(at(`?p=${p}`)).toEqual({ kind: "open", id: "0003" });
  });
  it("nothing published yet", () => expect(at("", "2026-01-01").kind).toBe("message"));
});

describe("loadArchive", () => {
  afterEach(() => vi.unstubAllGlobals());
  const respond = (body: () => unknown, ok = true) =>
    vi.stubGlobal("fetch", vi.fn(async () => ({ ok, json: async () => body() }) as Response));

  it("returns the list", async () => {
    respond(() => ({ format: 1, puzzles: entries }));
    expect(await loadArchive()).toEqual(entries);
  });
  it("reports a missing, broken or unknown file in Macedonian", async () => {
    for (const [body, ok] of [[() => null, false], [() => null, true], [() => ({ format: 2, puzzles: [] }), true], [() => ({ format: 1 }), true],
      [() => ({ format: 1, puzzles: [null] }), true], [() => ({ format: 1, puzzles: [{ id: "0001" }] }), true],
      [() => { throw new SyntaxError("bad"); }, true]] as [() => unknown, boolean][]) {
      respond(body, ok);
      await expect(loadArchive()).rejects.toThrow("Архивата не може");
    }
  });
  it("reports a network failure in Macedonian", async () => {
    vi.stubGlobal("fetch", vi.fn(async () => { throw new TypeError("Failed to fetch"); }));
    await expect(loadArchive()).rejects.toThrow("Нема врска");
  });
});
