import { useEffect, useRef } from "react";
import { type ArchiveEntry, todayInSkopje, visiblePuzzles } from "../puzzle/archive";
import { statusOf } from "../game/progress";
import { formatDate } from "../puzzle/load";

const NOTES: Record<string, string | undefined> = { solved: "Решена", started: "Започната" };

/**
 * The archive screen, over the game so that closing it returns to the same half-solved grid.
 * A native modal <dialog>: the browser handles Esc, Android's back gesture and keeping focus inside.
 */
export function Archive({ entries, current, onClose }: { entries: ArchiveEntry[]; current: string | null; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const dialog = ref.current!;
    dialog.showModal();
    return () => dialog.close();
  }, []);
  // Only when it really closed: in development StrictMode runs the effect twice (open, close, open), and
  // the close event of the first round arrives while the dialog is open again.
  const onCloseEvent = () => { if (!ref.current?.open) onClose(); };
  // Close natively, so the browser returns focus to the calendar button; onCloseEvent then tells the app.
  const close = () => ref.current?.close();
  // Read the clock on every opening, so a tab left open overnight lists the new puzzle.
  const today = todayInSkopje();
  const puzzles = visiblePuzzles(entries, today);

  return (
    <dialog ref={ref} className="archive" aria-labelledby="archive-title" onClose={onCloseEvent}>
      <div className="archive-bar">
        <h2 id="archive-title">Архива</h2>
        <button className="icon-btn" onClick={close} aria-label="Затвори">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
            <path d="M6 6l12 12M18 6L6 18" />
          </svg>
        </button>
      </div>
      {puzzles.length === 0 && <p className="note">Сè уште нема објавени сложувалки.</p>}
      <ul>
        {puzzles.map((p) => (
          <li key={p.id}>
            {/* Plain links: the address can be shared, and the browser's back button works. The open puzzle
                isn't a link, since reloading it would clear the grid. */}
            {p.id === current ? (
              <button className="archive-row" aria-current="page" onClick={close}>
                <Row entry={p} note={statusOf(p.id) === "solved" ? "Решена" : "Отворена"} />
              </button>
            ) : (
              <a className="archive-row" href={`?p=${p.id}`}>
                <Row entry={p} note={NOTES[statusOf(p.id) ?? "none"] ?? (p.date === today ? "Денес" : undefined)} />
              </a>
            )}
          </li>
        ))}
      </ul>
    </dialog>
  );
}

function Row({ entry, note }: { entry: ArchiveEntry; note?: string }) {
  return (
    <>
      <span className="archive-no">Бр. {entry.number}</span>
      <span>{formatDate(entry.date)}</span>
      {note && <span className="archive-note">{note}</span>}
    </>
  );
}
