import { type CSSProperties, useCallback, useEffect, useMemo, useReducer, useState } from "react";
import { Archive } from "./components/Archive";
import { Grid } from "./components/Grid";
import { Header } from "./components/Header";
import { Keyboard, usePhysicalKeyboard } from "./components/Keyboard";
import { Actions, ClueBar, SolutionStrip, Toast } from "./components/Parts";
import { restore, save } from "./game/progress";
import { type Action, type GameState, reduce } from "./game/state";
import { type ArchiveEntry, choosePuzzle, loadArchive, todayInSkopje } from "./puzzle/archive";
import { formatDate, loadPuzzle } from "./puzzle/load";
import { buildModel, type Model } from "./puzzle/model";
import type { Puzzle } from "./puzzle/types";

export default function App() {
  const [archive, setArchive] = useState<ArchiveEntry[] | null>(null);
  const [puzzle, setPuzzle] = useState<Puzzle | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [archiveOpen, setArchiveOpen] = useState(false);

  // Runs once after the first render — like LaunchedEffect(Unit) in Compose.
  useEffect(() => {
    (async () => {
      try {
        const entries = await loadArchive();
        setArchive(entries);
        const choice = choosePuzzle(window.location.search, entries, todayInSkopje());
        if (choice.kind === "open") setPuzzle(await loadPuzzle(choice.id));
        else setMessage(choice.text);
      } catch (e) {
        setMessage((e as Error).message);
      }
    })();
  }, []);

  const openArchive = useCallback(() => setArchiveOpen(true), []);
  // No archive button until there is a list to show.
  const onArchive = archive ? openArchive : undefined;

  return (
    <div className="app">
      {puzzle && puzzle.clues.length > 0 ? (
        // key: a different puzzle gets a fresh Game (and fresh state), like a new ViewModel per screen.
        <Game key={puzzle.id} puzzle={puzzle} onArchive={onArchive} />
      ) : (
        <>
          <Header onArchive={onArchive} />
          <p className="note">{message ?? (puzzle ? "Оваа сложувалка нема прашања." : "Се вчитува…")}</p>
        </>
      )}
      {archive && archiveOpen && <Archive entries={archive} current={puzzle?.id ?? null} onClose={() => setArchiveOpen(false)} />}
    </div>
  );
}

function Game({ puzzle, onArchive }: { puzzle: Puzzle; onArchive?: () => void }) {
  const model = useMemo(() => {
    try {
      return buildModel(puzzle);
    } catch {
      return null; // a broken file should show a message, not a blank page
    }
  }, [puzzle]);
  if (!model) {
    return (
      <>
        <Header onArchive={onArchive} />
        <p className="note">Сложувалката {puzzle.id} е оштетена.</p>
      </>
    );
  }
  return <Board puzzle={puzzle} model={model} onArchive={onArchive} />;
}

function Board({ puzzle, model, onArchive }: { puzzle: Puzzle; model: Model; onArchive?: () => void }) {
  // useReducer = state + a pure reduce function (game/state.ts); dispatch(action) produces the next state.
  const [state, rawDispatch] = useReducer((s: GameState, a: Action) => reduce(model, s, a), model, (m) => restore(m));
  const dispatch = useCallback((a: Action) => rawDispatch(a), []);
  usePhysicalKeyboard(dispatch);
  useEffect(() => save(puzzle, state), [puzzle, state.letters, state.revealed, state.solved]);

  return (
    <div className="game" style={{ "--cols": model.width } as CSSProperties}>
      <Header onHelp={() => dispatch({ type: "help" })} onArchive={onArchive} />
      <div className="meta">
        Бр. {puzzle.number} · {formatDate(puzzle.date)}
      </div>
      <ClueBar model={model} state={state} />
      <Grid model={model} state={state} dispatch={dispatch} />
      <div className="below">
        <SolutionStrip model={model} state={state} />
        <Actions state={state} dispatch={dispatch} />
      </div>
      {/* A solved grid takes no letters, so the whole of it is shown instead. */}
      {!state.solved && <Keyboard dispatch={dispatch} />}
      {/* The win message waits for the green flip to finish, as in the demo. */}
      <Toast toast={state.toast} delay={state.solved ? model.letterKeys.length * 35 + 450 : 0} />
    </div>
  );
}
