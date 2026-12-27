# Skandi — project plan

Working name: **Skandi** (no final name yet; renaming later is cheap).
Repo: https://github.com/dojchinovskin/skandi

## What it is
A website where you solve a Macedonian скандинавка (Scandinavian crossword, like the ones in
Macedonian magazines) in the browser. Clues sit inside grid cells with arrows pointing to the answer.
Puzzles are generated offline by a Kotlin tool and published as JSON files; the website only displays
and plays them.

## Decisions made
| Topic | Decision |
|---|---|
| Purpose | Hobby project. No accounts, ads or backend. |
| Format | Playable web game (phone + desktop). |
| Puzzles | Auto-generated from a Macedonian word + clue list, reviewed before publishing. |
| Generator | Kotlin (JVM command-line tool, Gradle). Owner is fluent in Kotlin and Swift. |
| Website | TypeScript + React + Vite, static site. |
| Contract | Puzzle JSON format is the only link between generator and website. |
| Hosting | GitHub Pages, deployed by `.github/workflows/deploy.yml` on every push to `main` (brought forward from milestone 6 so the owner can test on any device). Needs the repo public (free plan) and Settings → Pages → Source: GitHub Actions. |
| Design | Clean and white, like Wordle / Зборле: square tiles, thin grey borders, bold letters, little colour. |
| Input | On-screen Cyrillic keyboard (31 letters) on mobile, physical keyboard on desktop. |
| Word list | TSV file in the repo: `data/words/words.tsv` (word, clues, optional picture), format in `data/words/README.md`. Claude drafts a starter list; owner reviews and extends it. |
| Clues per word | Several, separated by `\|`, so a common word like ОКО doesn't get the same clue in every puzzle (owner, 2026-11-16). A word appears on only one line. |
| Picture in grid | Yes. A block of cells holds an image that clues one or more answers. Only own or freely licensed images. |
| Picture answer | A normal entry (one whole row or column word) with its own clue cell, e.g. „Што гледаш на сликата?“. Its cells are shaded yellow, like the shaded entries in Macedonian magazines (see „100 Сканди“). Also shown in the **Решение** strip. |
| Pictures per puzzle | One for now; the format should allow more later. |
| Split clue cells | Supported: a clue cell holds up to two clues, as in the magazines. |
| No empty cells | Published puzzles are fully dense: every cell is a letter, a clue or the picture (owner, 2026-11-15). The validator warns on filler cells that could hold a clue; in magazine grids two cells no answer can start beside show the logo and the puzzle number. |
| Bent arrows | A clue's answer can start in the cell right of it or below it (`start` in the format), as in magazines. Needed for dense grids: with straight arrows only, the rows/columns next to the edge would all have to be unbroken long words. |
| Answers | Longer, meaningful words; no prepositions, conjunctions or short pronouns as answers; names of famous people are welcome (owner, 2026-12). |
| Words | Only real Macedonian words — no loanword slang (e.g. „ама“), no other languages. Applies to answers and clues. |
| Keyboard | Macedonian layout (Љ Њ Е Р Т Ѕ…), not alphabetical. Approved. |
| First grid size | About 7×9, growing as the word list grows. |
| Workflow | Owner directs and reviews; Claude writes the code. One branch + one PR per milestone. |
| Machines | Owner works on two laptops, switching between them. All state lives in this repo (see below). |

## Repo layout
- `format/` — puzzle JSON format v1: `README.md` (fields + grid rules) and `puzzle.schema.json`.
- `generator/` — Kotlin CLI (Gradle 9.1 wrapper, Kotlin 2.2, JDK 17+; CI tests JDK 17 and 25). Commands `generate`, `validate`, `index` and `words-check`.
  Uses only the kotlinx-serialization JSON *tree* API (no compiler plugin) and JUnit 4 for tests.
- `web/` — TypeScript + React + Vite site (Node 22.12+). Vitest checks puzzles against the schema.
- `data/site/` — published files served at the site root: `puzzles/NNNN.json`, `puzzles/index.json`, `pictures/*`.
  The word list lives in `data/words/`, outside the published folder.
- `.github/workflows/build.yml` — builds and tests both parts on every push to `main` and every PR.
- `CLAUDE.md` — project rules for the coding agent. `README.md` — how to run things.

## Milestones
| # | Milestone | Done when | Agent practice to learn |
|---|---|---|---|
| 0 | Design demo (static page) | Owner approves the look | Visual review in the browser |
| 1 | Repo setup: tooling, CLAUDE.md, puzzle JSON format | Both parts build; example puzzle validates | Project rules, plan before code |
| 2 | Player UI with one hand-made puzzle | Solvable on phone and desktop with the agreed design | Reviewing a PR |
| 3 | Word list: format, starter list, validation | List loads; duplicates and bad rows rejected | Tests as definition of done |
| 4 | Generator: layout, clue cells, fill | Valid ~7×9 grids from the list | Breaking a hard problem down, code review |
| 5 | Picture block in the grid | A picture-clue puzzle generates and renders | Extending a design safely |
| 6 | Puzzle archive + deploy | Site live with several puzzles | CI and deploy automation |
| 7 | Polish: progress saving, check/reveal, larger grids | Agreed later | Parallel sessions, custom skills |
| 8 | Better words: longer answers, famous names, livelier clues | Owner likes solving them | Turning feedback into measurable goals |

## Open risk
Generator quality depends on the word list. A dense Scandinavian grid needs many short words (2–5
letters). If the starter list can't fill ~7×9 densely, use a smaller grid or add words first.

## Status
- 2026-11-15: Plan agreed. Coding of the real project waits for the owner's green light.
  Design demo (milestone 0) built at `demo/index.html`: a single static file, hand-made 8×8 puzzle,
  picture block plus a solution word, on-screen Macedonian keyboard, light/dark. Waiting for the owner's feedback.
  Demo content is placeholder, hand-made; the real generator will build the grids.
- 2026-11-15: Git installed on laptop 1; everything pushed to GitHub (`main`). Owner continues on the other PC.
- 2026-11-15 (laptop 2): Owner reviewed the demo. Likes the look, the keyboard and the picture + solution idea.
  Changes requested and done: the picture's answer is a whole entry with its own clue (ОБЛАК in row 6,
  where a normal word would be), and only Macedonian words. Demo rebuilt with non-repeating words.
  A private preview of the demo is published on claude.ai for viewing on phone.
  Milestone 0 approved. Owner gave the green light for milestone 1.
- 2026-11-15: Milestone 1 built on branch `m1-repo-setup`: puzzle format v1 + schema, the demo puzzle as
  `data/site/puzzles/0001.json`, Kotlin generator with `validate` + 9 tests, React/Vite site that loads the
  puzzle (placeholder screen), GitHub Actions build. In Claude's cloud workspace Maven/Gradle downloads are
  blocked, so the Kotlin code was compiled and tested there with Gradle's bundled Kotlin compiler; the real
  `./gradlew build` runs in GitHub Actions. Web tests + build pass. PR #1 reviewed (Claude + independent reviewer agent) and merged by the owner.
- 2026-11-15: Added the independent `reviewer` agent (`.claude/agents/reviewer.md`). Its first review of
  milestone 1 found: Gradle 8.14 can't run on JDK 25+, and the Kotlin validator and JSON Schema disagreed on
  several rules (unknown fields, file names, size limits, blank text). Fixed on branch `m1-review-fixes`:
  Gradle 9.1 + Kotlin 2.2 (CI tests JDK 17 and 25), validator matches the schema, shared test data in
  `format/testdata/` checked by both test suites, real-date check, max one highlight per picture, Macedonian
  error messages, `.gitattributes`, two clue fixes in 0001.json.

- 2026-11-15: PR #2 merged. Milestone 2 built on branch `m2-player-ui`: puzzle 0001 is playable in the React
  site with the approved design. Game logic is a pure reducer (`web/src/game/state.ts`); 56 web tests in total;
  components in `web/src/components/`. Supports split clue cells (two clues in one cell). Checked with
  screenshots at 320px, 390px (light + dark) and desktop, playing through to the win. PR #3 reviewed and merged.
- 2026-11-15: Repo made public; GitHub Pages (Source: GitHub Actions) live at
  https://dojchinovskin.github.io/skandi/ — every push to `main` redeploys.

- 2026-11-15: Owner: no empty rows/columns. Added bent arrows (format `start`, validator, player) on branch
  `bent-arrows` and rebuilt puzzle 0001 fully dense (picture top-left, ОБЛАК down column 5, 19 answers)
  with a search script; Claude reviewed the words and clues by hand. PR #4 reviewed (self + independent)
  and merged; the dense grid is live on the site.

- 2026-11-16: Owner gave the green light for milestone 3 and chose several clues per word. Built on branch
  `m3-word-list`: format in `data/words/README.md`; Kotlin `parseWordList` + `words-check` command (errors:
  columns, Macedonian capitals only with Latin look-alikes named, letter+accent typed as two characters,
  duplicates, empty/repeated clues, clue containing its answer, Latin letters or `"` in clues, picture name/file;
  warnings: clue over 30 characters or with a word over 8 letters; report of words per length). Runs in
  `./gradlew build` (task `checkWords`) and CI. 26 new tests (57 Kotlin tests in total).
  Starter list: 378 words, 399 clues, 359 of them 2–5 letters; includes 12 Macedonian place names in their own
  section, easy to delete. PR #5. Independent review found wrong clues (ГРАВ, СРНА, ВРАНА „грачи“, КАЈ as a
  question word) and a format gap: fixed. Picture answers get their clue („Што покажува сликата?“) from the
  generator, so `опис` holds only ordinary clues. Waiting for the owner's word-by-word review in the PR.

- 2026-11-17: PR #5 merged (owner kept the short words, verbs and place names). Owner gave the green light for
  milestone 4. Built on branch `m4-generator`: `generate` command (`Layout.kt`, `LetterCheck.kt`, `Fill.kt`,
  `Generate.kt`). How it works:
  1. Layout: simulated annealing flips cells between clue and letter until there are no orphan letters,
     every word has a length the list can fill, and a clue assignment exists. The assignment (which clue cell
     and arrow each word uses) is an exact max-flow with lower bounds: every word gets one clue spot, every
     clue cell gets 1–2 clues, never two the same way.
  2. Letter check (inside the annealing): arc consistency over the word list. Without it 55 of 60 layouts
     were unfillable because of simple letter clashes; with it 1 in 2–3 layouts fills.
  3. Fill: backtracking, most constrained slot first, bit sets per (length, position, letter), no word twice.
  4. Pick a random clue per word, run `validate` (must pass), write JSON in the 0001 style; never overwrites.
  Tuned on the starter list (7×9): clue cells ~30%, a penalty on 2-letter answers (46% → ~32%), average answer
  3.2 letters, ~1.6 s a puzzle (6×8 0.7 s, 9×11 8 s). Same seed → same puzzle. 77 Kotlin tests.

- 2026-11-17: PR #6 merged. The independent review of #6 (after merge) found three input bugs in `generate`:
  an impossible `--date` crashed after generating, `--out` with a file name not matching the id wrote a file
  `validate` rejects, a too-small word list crashed with a stack trace. Fixed on the milestone 5 branch, with
  repeated options rejected and the time limit also checked inside the layout search.
- 2026-11-17: Owner gave the green light for milestone 5. Built on branch `m5-picture`:
  - `data/words/pictures.tsv` (file, description, credit), checked by `words-check` against the word list.
  - Five new pictures drawn by Claude (сонце, риба, мак, клуч, чаша), simple SVGs like oblak.svg.
  - Generator: by default every puzzle gets a picture block in a random corner (3×3 in 7×9; about half the
    shorter side), a random picture word, pinned to one slot of its length; its clue is „Што е на сликата?“
    (shorter than 0001's text, which needed three lines in a split clue cell) and it's highlighted. The letter
    check tests that the picture word fits during the layout search: 7×9 ~1.5 s, usually the first layout.
    Options `--picture FILE|none`, `--picture-size WxH`.
  - Puzzle 0002 (seed 31, picture bottom-right) is published; open it with `?p=0002` (stopgap until the
    archive in milestone 6). Played to the win in Chrome at 390px; screenshots at 320px and dark mode.
  - 95 Kotlin tests, 68 web tests. Independent review: merge after fixes; fixed a test that compared 0002 with a
    fresh run (would break CI on the first new word), a stack trace on a huge `--picture-size`, `--picture-size`
    silently ignored with `--picture none`, `NONE` not accepted, README example that overwrote 0002.

- 2026-11-16 (late): PR #7 merged. Owner gave the green light for milestone 6 and chose: **one puzzle per day**
  (the site shows puzzles dated today or earlier, Skopje time, and opens today's) and **7 new puzzles**.
- 2026-12-21: Milestone 6 finished on branch `m6-archive`:
  - Format: `data/site/puzzles/index.json` lists the puzzles; folder rules in `format/README.md`,
    `format/index.schema.json`. `validate <folder>` checks them, `index <folder>` rebuilds the file.
  - `generate`: number from the `--out` file name; date defaults to the first free day (after the newest
    puzzle, never in the past); a date that clashes with a neighbour is refused; `--avoid N` (default 3)
    skips 3+ letter answers of the last N puzzles; index.json is rewritten.
  - Puzzles 0003–0009, dated 2026-12-22 to 12-28 (first planned for 11-18 to 11-24), seeds 33, 44 … 99.
  - Site: opens the newest puzzle that is out; calendar button in the header opens „Архива“ (a native
    `<dialog>` over the game, so the half-solved grid stays); `?p=` opens one puzzle, a future one says when
    it comes out.
  - 109 Kotlin tests, 87 web tests. All seven new puzzles solved to the win in Chrome.
  - PR #8. Independent review: merge after fixes. Fixed: an unreadable puzzle file was silently left out of
    the index and its date reused; `--picture` failed when its word was recently used; focus after closing the
    archive; English error on a malformed index; `validate folder/*.json`.
- Owner is short on time: keep reports to what's done and what needs him.

- 2026-12-21: PR #8 merged; milestone 6 live. Owner said to continue, with minimal overview. Milestone 7 on branch
  `m7-polish`, scope chosen by Claude:
  - Progress is saved per puzzle in the browser (`web/src/game/progress.ts`); the archive shows „Започната“ /
    „Решена“; a solved puzzle has „Почни одново“. A corrected puzzle file drops its old progress.
  - Phones: keyboard always on screen, clue bar stays on top, active cell scrolls into view, solution and buttons on one row.
  - Long clues in split cells fit (tighter spacing on the site; the generator prefers clues that fit).
  - Generator: compares up to 5 finished puzzles and keeps the one with the fewest long split clues and
    recently used words; 2-letter words not used in the last 7 puzzles come first. A puzzle takes ~15 s.
  - Puzzles 0010–0023, dated 2026-12-29 to 2027-01-11 (seeds 110, 121 … 253; made when 8 puzzles were compared).
  - Not done: larger grids (need more words first), screen-reader support for the grid.
  - PR #9. Independent review: merge after fixes. Fixed: keyboard hid the active cell on low, wide windows (now
    sticky only on upright phones); overflow at 320px; seed wording; storage key prefix; flip replayed on reload.
    Left: two open tabs overwrite each other's progress; РУДА „... рудник“ and ВОЗ „Се вози ...“ share a root
    with their clue (owner's call).
  - 113 Kotlin tests, 106 web tests. All 23 puzzles solved to the win in Chrome at 390×664.

- 2026-12-23: PR #9 merged. Owner's feedback: longer, more meaningful words, fewer за/на/те, famous names are fine,
  the puzzles feel a bit boring. Milestone 8 on branch `m8-better-words`:
  - Word list: 829 words (was 378). 48 grammar words and exclamations removed as answers; about 500 words added, around
    180 of them famous people and characters (sections „Познати“ in `words.tsv`, easy to delete); 64 older clues
    (mostly „Обратно од ...“) rewritten; РУДА and ВОЗ no longer share a root with their clue. ЛИ and ДАЛИ are now Bruce and Salvador.
    Words checked against the Macedonian Hunspell dictionary; people and facts were not checked against a source.
  - Generator: the search penalises 2- and 3-letter answers; `flaws` also counts short answers and clues that give away
    another answer in the same puzzle, also with a short ending (НОВ, „Нова“); words not used in the last 21 puzzles go first. The letter check only rechecks what changed.
    A 7×9 puzzle takes about 5–35 s, sometimes the full minute.
  - Puzzles 0006–0023 (2026-12-25 to 2027-01-11) regenerated, seed = number × 13. Against the old ones: 2-letter answers
    90 → 32, answers of 5+ letters 25 → 69, famous names 0 → 60, average length 3.1 → 3.8. 0001–0005 are unchanged.
  - PR #10. Independent review: merge after fixes. Fixed: wrong spellings (now БОУВИ, МЕРКЈУРИ, ДЕП, ВЕРВЕРИЦА, ЛАМБА), clues sharing
    a root or naming another answer; РИАНА removed (spelling not confirmed). Left for the owner's ear: КАФАНА.
  - 115 Kotlin tests, 106 web tests. All 18 new puzzles solved to the win in Chrome at 390×664.
  - Next ideas: more pictures (only six, so they repeat), a larger grid (8×10 now generates, at the time limit).

- 2026-12-24: PR #10 merged. Owner played and still wants **much longer words** („предвидливост“, „асистенција“); two- and
  three-letter words don't feel like a скандинавка. It's a fun game: small mistakes in words are fine, one quick check is
  enough. Milestone 9 on branch `m9-bigger-words`:
  - Word list: 1661 words (was 829), mostly 5–13 letters: abstract nouns, professions, nature, countries, food. Spell-checked
    with the Macedonian Hunspell dictionary; facts in the clues weren't checked against a source.
  - Default grid 8×12 (was 7×9), so words up to 12 letters fit; `--height 13` for ПРЕДВИДЛИВОСТ. Every puzzle has a word of 9+ letters.
    `--long N` sets how many are forced, `--with WORD` asks for a particular one.
  - Layout search rewritten on plain arrays (~30× faster per step). It minimises short answers and estimates how fillable
    each slot is, which gives an open weave instead of tight blocks. It returns several neighbouring grids per run.
    The filler looks further ahead (arc consistency). A puzzle takes up to 2 min; it keeps the best of 15.
  - `flaws` weighs short answers more and wants three answers of 7+ letters.
  - Puzzles 0005–0023 (2026-12-24 to 2027-01-11) regenerated.
    Against the ones they replace, per puzzle: 2-letter answers 2.2 → 0.8, 3-letter 6.4 → 3.7, 5+ letters 3.7 → 12.3;
    average length 3.7 → 4.61. All 19 solved to the win in Chrome at 390×664, no clue overflows.
  - 117 Kotlin tests, 106 web tests.
  - Site: a clue with a word over 8 letters is set smaller instead of breaking mid-word.

- 2026-12-26: PR #11 merged. Owner: even bigger words, and it should look like the magazine (he sent a cover of „100 Сканди“):
  one open block of letters, no grey boxes scattered through the grid. Milestone 10 on branch `m10-magazine`:
  - Grid 10×14: clues in the top row and left column, a 3×4 picture top right, about 13–14 clue cells inside. All arrows straight.
  - A grid like that needs tens of thousands of words. `tools/magazine` searches with a spell-checked frequency list; clues are
    then written for the words it picked (389 new ones). `from-grid` turns a grid and the clues into a puzzle.
  - Puzzles 0007–0023 (2026-12-26 to 2027-01-11) replaced. Per puzzle, before → after: 2-letter answers 0.8 → 0,
    3-letter 3.7 → 1.2, 7+ letters 1.4 → 4.3; average length 4.61 → 4.97, about 37 answers instead of 23.
  - 17 new pictures, one per puzzle (`data/site/pictures/`).
  - Site: narrower margins; each clue gets the largest text that fits its cell (`clueSize.ts`); a cell no answer can start
    beside prints the logo or the number instead of staying empty.
  - Clues are Claude's; names and facts weren't checked against a source.
  - 123 Kotlin tests, 111 web tests. All 17 puzzles solved to the win in Chrome at 390×664; no clue overflows.
  - Changing 0007 on its own day drops progress saved in the old one.

- 2026-12-27: PR #12 merged; the owner likes the magazine look. Next wish: a better word list, because puzzles ended on
  2027-01-11. Milestone 11 on branch `m11-fun-words`:
  - Word list 2050 → 3005 words: 637 famous people, films, Macedonian places and lively words, plus clues for what the grids picked.
  - `tools/magazine/fun.txt` (words to favour), a longer `reviewed-bad.txt` (never use), and `fresh.py` (words used lately cost more).
  - `from-grid` gives a returning word a clue it hasn't had yet.
  - Puzzles 0024–0043 (2027-01-12 to 2027-01-31), each with its own new picture. Per puzzle, 0007–0023 → 0024–0043:
    `fun.txt` words 1.3 → 5.9, 7+ letters 4.4 → 4.0, 3-letter 1.2 → 2.0, no 2-letter answers, average length 4.97 → 4.90.
  - Clues are Claude's; names and facts weren't checked against a source.
  - Agreed ideas for later: a share button and a link preview, then an own domain (.mk) on GitHub Pages.

- 2026-12-27: the owner sends photos of his solved paper скандинавки; their words go in `words.tsv`, short ones too, but not the
  people in the page's photos. Branch `paper-words` (on top of milestone 11), first page (Екстра Бла Бла, p. 18):
  - 64 new words and a second clue for 4 we had. The clues are newly written, not copied from the magazine.
  - 29 of them also in `fun.txt`; ПАРИ and АКРА taken off `reviewed-bad.txt`. No published puzzle changed; the words can appear from 0044 on.
  - Pages 12 and 13 added the same way: 128 new words, a further clue for 19, 48 more in `fun.txt`; taken off `reviewed-bad.txt`: ТЕДИ, ОНА, ТАКА, ТЕНК.
    Skipped, the owner agreed: ЛИТМАРИ, КАЛИЦА, ИЛК, ЛИНЕТЕ, НЕРА.
  - Owner's rule (2026-12-27): 2-letter answers only as initials, and as few as possible; no adjectives. `pool.py` now follows it
    for new grids: other 2-letter words stay out, adjectives with a clue are in `reviewed-bad.txt`, the rest are spotted by
    their -ИОТ form. Puzzles up to 0043 were made before the rule and still have adjectives.

## Notes for later milestones
- Generator quality grows with the word list: more 3–5 letter words mean fewer 2-letter answers (prepositions,
  short pronouns) and faster generation. `words-check` prints the counts per length.
- Picture position: only the four corners so far; magazines also put pictures along an edge.
- A slower laptop finds fewer puzzles in the 2-minute limit, so it may pick a different one or give up. Try another seed.
- Clue length: on small phones (320px) clue cells are ~37px wide, and words longer than ~8 letters break
  mid-word (browsers can't hyphenate Macedonian). The generator (milestone 4) should prefer short clue words,
  or we add soft hyphens to long words in the word list. `words-check` warns about such words; it rejects
  invisible characters, so allow U+00AD there first if we choose soft hyphens.
- The demo picture is light even in dark mode; fine for photos, revisit for drawn pictures.
- Accessibility: the grid has no ARIA rows and letter cells aren't focusable; screen-reader support is for
  milestone 7.

## Changes from the demo (agreed in review, milestone 2)
- Keyboard: Tab is left to the browser (so keyboard users can reach the buttons); Enter / Shift+Enter move to
  the next / previous answer; Delete clears only the current cell.
- Dropped the small numbers in the shaded cells and Решение slots, and the „Слика“ tag: the solution is now a
  normal answer read left to right, so they added nothing.

## Next session
1. `git pull`, open the folder in Claude, and ask it to read `PLAN.md`.
2. Owner reviews and merges the milestone 11 PR.
3. Puzzles run out after 2027-01-31 (the site then keeps showing the last one): make the next batch
   from 0044 with `tools/magazine/README.md`.
4. Owner keeps adding words to `data/words/words.tsv`, especially 3–5 letters; that also makes larger grids possible.
   Note: in Claude's cloud workspace `gh` works only through the REST API (`gh api ...`), not `gh pr ...`.
   Maven/Gradle downloads are blocked there too: compile and test the Kotlin code with the Kotlin compiler
   bundled in /opt/gradle/lib (kotlin-compiler-embeddable, kotlinx-serialization-json, junit, annotations jars);
   the real `./gradlew build` runs in GitHub Actions.
