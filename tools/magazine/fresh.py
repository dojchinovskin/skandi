"""Makes pool-0024.tsv for puzzle 0024: pool.tsv, with words used in the puzzles before it made dearer.

Run in this folder, after pool.py:  python3 fresh.py 0024
The more recent and the more often a word was used, the higher its cost, so the search takes it only if it must.
"""
import glob, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))


def answers(path):
    rows = []
    for line in open(path, encoding="utf-8").read().split():
        rows.append(list(line))
    lines = ["".join(r) for r in rows] + ["".join(c) for c in zip(*rows)]
    return {w for l in lines for w in "".join(c if c.isalpha() else " " for c in l).split() if len(w) > 1}


if __name__ == "__main__":
    number = int(sys.argv[1])
    extra = {}
    for path in glob.glob(os.path.join(HERE, "grids", "*.txt")):
        age = number - int(os.path.basename(path)[:4])
        if 0 < age <= 28:
            for w in answers(path):
                extra[w] = extra.get(w, 0) + (3 if age <= 7 else 1.5 if age <= 14 else 0.5)
    with open(os.path.join(HERE, f"pool-{number:04d}.tsv"), "w", encoding="utf-8") as out:
        for line in open(os.path.join(HERE, "pool.tsv"), encoding="utf-8"):
            w, cost = line.split()
            out.write(f"{w}\t{float(cost) + extra.get(w, 0):.2f}\n")
