import { describe, expect, it } from "vitest";
import { clueSize, linesFor } from "./clueSize";

describe("linesFor", () => {
  it("fills lines greedily", () => {
    expect(linesFor("Главен град", 11)).toBe(1);
    expect(linesFor("Главен град", 10)).toBe(2);
  });
  it("never breaks a word", () => expect(linesFor("Скандинавка", 10)).toBe(Infinity));
});

describe("clueSize", () => {
  it("gives a short clue the largest text", () => expect(clueSize("Тим", "right", false)).toBe(0.19));
  it("makes longer clues smaller, down to a limit", () => {
    const short = clueSize("Црвен полски цвет", "right", false);
    const long = clueSize("Најголем град во државата што има излез на две мориња", "right", false);
    expect(long).toBeLessThan(short);
    expect(clueSize("а".repeat(200), "below", true)).toBe(0.11);
  });
  it("makes a clue smaller when it shares the cell", () =>
    expect(clueSize("Домашно животно", "below", true)).toBeLessThan(clueSize("Домашно животно", "below", false)));
});
