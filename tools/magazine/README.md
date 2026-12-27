# Magazine grids

Tools for the magazine look: clues along the top and left edges, a picture in the corner, and one open block of letters.
Such a grid is far too dense for the words in `words.tsv` alone, so the search uses tens of thousands of Macedonian words
and we write clues only for the ones it picks.

1. `pool.py` makes `pool.tsv`, the candidate words with a cost each (its first lines say how to run it): words in `fun.txt`
   (famous people, films, Macedonian places, lively words) are free, words with a clue cost a little, the rest more.
   Then `python3 fresh.py 0024` makes `pool-0024.tsv`, where words used in the 28 puzzles before 0024 cost extra.
2. `g++ -O3 -march=native -std=c++17 -o search search.cpp`, then for a grid with ЈАБОЛКО as the picture answer:
   `./search -W 10 -H 14 -b 14 -e 22 -p pool-0024.tsv -w ЈАБОЛКО -t 70 -s 1 -o grids/0024.txt`
   - `-b` inside clue cells and `-e` how easy the shape must be to fill: `14/22` gives better known words, `13/18` longer ones.
     `-t` seconds, `-s` seed. The output shows each word with its cost.
   - Words you don't like go in `reviewed-bad.txt`, fine ones in `reviewed-good.txt`. Rerun `pool.py`, then repair the grid
     with `-i grids/0024.txt` (words no longer in the pool must be added to it with a high cost, e.g. 14).
   - `reviewed-bad.txt` is the „never use“ list. Add fun words to `fun.txt` and give them a clue in `words.tsv`.
   - Each round of blocking brings in a few new odd words, so review, repair and repeat; three or four rounds are normal.
3. `cd generator && ./gradlew run --args="from-grid tools/magazine/grids/0024.txt"` (paths are from the repo root) lists the
   words without a clue. Add them to `words.tsv`, then run it with `--out data/site/puzzles/0024.json --picture jabolko.svg`
   (without `--picture` the longest answer that has a picture wins). A word that comes back gets a clue it hasn't had yet,
   if `words.tsv` has one.

`grids/` holds the grids of the published puzzles. The search is C++ because it does millions of set operations per
second; everything after it (clues, checks, JSON) is Kotlin, in `Magazine.kt`.
