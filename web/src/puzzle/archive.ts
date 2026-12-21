import { formatDate, SITE_DATA } from "./load";
import { SUPPORTED_FORMAT } from "./types";

// The list of published puzzles (format/README.md, "The archive") and the rule for which one to open.
// Everything except loadArchive is a pure function of its arguments, so it can be tested without a clock.

/** One line of index.json. */
export interface ArchiveEntry {
  id: string;
  number: number;
  date: string; // YYYY-MM-DD, so comparing strings compares dates
}

/** What to show for an address: a puzzle to load, or a message. A tagged union, like a Kotlin sealed class. */
export type Choice = { kind: "open"; id: string } | { kind: "message"; text: string };

/** Today's date in Skopje as YYYY-MM-DD, wherever the player is. */
export function todayInSkopje(now: Date = new Date()): string {
  // formatToParts, not a locale's own date order, which differs between browsers.
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone: "Europe/Skopje", year: "numeric", month: "2-digit", day: "2-digit",
  }).formatToParts(now);
  const get = (type: string) => parts.find((p) => p.type === type)!.value;
  return `${get("year")}-${get("month")}-${get("day")}`;
}

/** Puzzles that are already out, newest first. */
export function visiblePuzzles(entries: ArchiveEntry[], today: string): ArchiveEntry[] {
  return entries.filter((e) => e.date <= today).sort((a, b) => b.number - a.number);
}

/** `?p=0002` opens that puzzle if it's out; without a usable `p`, the newest puzzle that is out. */
export function choosePuzzle(search: string, entries: ArchiveEntry[], today: string): Choice {
  const asked = new URLSearchParams(search).get("p");
  if (asked !== null && /^\d{1,4}$/.test(asked)) {
    const id = asked.padStart(4, "0");
    const entry = entries.find((e) => e.id === id);
    if (!entry) return { kind: "message", text: `Сложувалката ${id} не е пронајдена.` };
    if (entry.date > today) return { kind: "message", text: `Сложувалката бр. ${entry.number} излегува на ${formatDate(entry.date)}.` };
    return { kind: "open", id };
  }
  const newest = visiblePuzzles(entries, today)[0];
  return newest ? { kind: "open", id: newest.id } : { kind: "message", text: "Сè уште нема објавени сложувалки." };
}

const isEntry = (e: Partial<ArchiveEntry> | null) =>
  typeof e?.id === "string" && typeof e.number === "number" && typeof e.date === "string";

/** Fetches index.json. Error messages are in Macedonian because the page shows them. */
export async function loadArchive(): Promise<ArchiveEntry[]> {
  let res: Response;
  try {
    res = await fetch(`${SITE_DATA}index.json`);
  } catch {
    throw new Error("Нема врска. Провери го интернетот и обиди се повторно.");
  }
  const data = res.ok ? await res.json().catch(() => null) : null;
  if (data?.format !== SUPPORTED_FORMAT || !Array.isArray(data.puzzles) || !data.puzzles.every(isEntry)) throw new Error("Архивата не може да се вчита.");
  return data.puzzles as ArchiveEntry[];
}
