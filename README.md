# Skandi

A Macedonian скандинавка (Scandinavian crossword) you solve in the browser. Puzzles are generated
offline by a Kotlin tool and published as JSON; the website only plays them. See `PLAN.md`.

## Folders

| Folder | What |
|---|---|
| `format/` | The puzzle and archive JSON formats (`README.md`) and their JSON Schemas. The only contract between the two parts. |
| `generator/` | Kotlin command-line tool (Gradle): `generate` builds puzzles from the word list; `validate` and `words-check` check files; `index` rebuilds the archive list. |
| `web/` | The website: TypeScript + React + Vite. |
| `data/site/` | Published files, served as-is by the website: `puzzles/*.json` (with `index.json`, the archive list), `pictures/*`. |
| `data/words/` | The word list the generator picks answers and clues from (`words.tsv`, format in its `README.md`). Not published. |
| `tools/magazine/` | Finds the open, magazine-style grids; `from-grid` in the generator turns them into puzzles. |
| `demo/` | The approved static design demo (milestone 0). |

## Running it

Needs **JDK 17 or newer** (CI tests 17 and 25) and **Node.js 22.12 or newer**.

```sh
# Generator: compile, run tests, validate every puzzle and the word list
cd generator
./gradlew build                                  # Windows: gradlew.bat build
./gradlew run --args="validate data/site/puzzles/0001.json"
./gradlew run --args="words-check data/words/words.tsv"   # errors, warnings, words per length
./gradlew run --args="generate --seed 11"                   # preview a new 8×12 puzzle with a picture (up to 2 min)
# Publish the next puzzle from a finished grid (tools/magazine/README.md): date = first free day, index.json updated
./gradlew run --args="from-grid tools/magazine/grids/0024.txt --out data/site/puzzles/0024.json"
./gradlew run --args="index data/site/puzzles"              # after deleting or editing a puzzle by hand
./gradlew run --args="help"                                 # all options

# Website
cd web
npm install
npm run dev        # local dev server, opens at http://localhost:5173 (add ?p=0002 for puzzle 0002)
npm test           # checks puzzles against the schema
npm run build      # production build in web/dist
```

GitHub Actions runs both builds on every push to `main` and every pull request, and deploys the site to
GitHub Pages on every push to `main` (`.github/workflows/deploy.yml`).
