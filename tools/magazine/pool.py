"""Makes pool.tsv, the candidate words for search.cpp: word, tab, cost (0 = in fun.txt, 1.6 = has a clue, higher = less wanted).

Run in this folder:  pip install wordfreq spylls && npm pack dictionary-mk && tar xzf dictionary-mk-*.tgz && python3 pool.py
The frequency list (wordfreq) and the dictionary (GPL) are only read here, not stored in the repo.
"""
import math, os, re
import wordfreq
from spylls.hunspell import Dictionary

HERE = os.path.dirname(os.path.abspath(__file__))
ALPHABET = set("АБВГДЃЕЖЗЅИЈКЛЉМНЊОПРСТЌУФХЦЧЏШ")
read = lambda name: set(open(os.path.join(HERE, name), encoding="utf-8").read().split())
clues = dict(l.rstrip("\n").split("\t")[:2] for l in open(os.path.join(HERE, "../../data/words/words.tsv"), encoding="utf-8") if l.strip() and l[0] != "#")
own = [w for w in clues if w != "збор"]
good, bad, fun = read("reviewed-good.txt"), read("reviewed-bad.txt"), read("fun.txt")
if fun & bad: print("in both fun.txt and reviewed-bad.txt (never used):", *sorted(fun & bad))
dictionary = Dictionary.from_files(os.path.join(HERE, "package/index"))
freq = {w.upper(): f for w, f in wordfreq.get_frequency_dict("mk").items()}
V = {w: f for w, f in freq.items()
     if 3 <= len(w) <= 13 and set(w) <= ALPHABET and f >= 2e-8 and (dictionary.lookup(w.lower()) or dictionary.lookup(w.capitalize()))}

# Adjectives and participles (the owner doesn't want them): the word has a definite form in -ИОТ (темен, темна → темниот).
# Words with a clue or in reviewed-good.txt aren't tested, because it also hits nouns like КАМЕН; their adjectives go in reviewed-bad.txt.
def adjective(w):
    if len(w) < 4: return False
    stems = {w} | ({w[:-1]} if w[-1] in "АОИ" else set()) | ({w[:-2] + w[-1]} if w[-2] in "ЕО" else set())
    return any(s + "ИОТ" in freq for s in stems)

# 1 for forms nobody wants as an answer (куче → кучето, прави → правевме), up to 0.5 for less nice ones.
def infl(w):
    def b(x,r=0.02): return x in V and len(x)>=3
    for e in ('ОТ','ТА','ТО','ТЕ','ОВ','ВА','ВО','ВЕ','ОН','НА','НО','НЕ'):
        if w.endswith(e) and b(w[:-2]) : return 1
    if w.endswith(('ИОТ','ИОВ','ИОН')) : return 1
    if w.endswith('ОСТА'): return 1
    if w.endswith(('ЕНИ', 'АНИ', 'ЕНА')) and w[:-1] in V: return 1
    if w.endswith('ТОТ') and b(w[:-2]): return 1
    if re.search('(ЈЌИ|ВМЕ|ВТЕ|ВШЕ|ААТ|ЕШЕ|АШЕ|ИШЕ|ЕЈЌИ|УВАЛ[АЕО]?|ИЛ[АЕО]|УВАВ|ИЈА|ЕА|АА|ОА)$',w) and not (w.endswith('ИЈА') ): return 1
    if w.endswith('ИЈА') and w[:-1] in V and w[:-2]+'В' in V: return 1
    if w.endswith(('ЛА','ЛЕ','ЛО')) and b(w[:-1]) and w[:-2]+'В' in V: return 1
    if w.endswith('Л') and w[:-1]+'В' in V: return 1
    if w.endswith(('МЕ','ТЕ')) and b(w[:-2]): return 1
    if w[-1] in 'ВШ' and b(w[:-1]): return 1
    if w.endswith('АМ') and (w[:-1] in V or w[:-2]+'И' in V or w[:-2]+'Е' in V): return 1
    if w.endswith('АТ') and (w[:-1] in V and w[:-2]+'И' in V or w[:-2]+'И' in V and w[:-2]+'АМ' in V or w[:-2]+'Е' in V and w[:-2]+'АМ' in V): return 1
    if w.endswith('ЕТЕ') or w.endswith('ИТЕ') or w.endswith('АЈТЕ'): return 1
    if w.startswith('НАЈ') and w[3:] in V: return 1
    if w.startswith('НЕ') and w[2:] in V: return .5
    if w.endswith(('СКИ','СКА','СКО','ЧКИ','ЧКА','ЧКО')) : return .5
    if w[-1] in 'АОИ' and (w[:-1] in V) and w[-2] in 'НТ': return .5 # adjective/participle/plural forms
    if w[-1]=='И': return .4
    return 0

with open(os.path.join(HERE, "pool.tsv"), "w", encoding="utf-8") as out:
    seen = set(own)
    for w in own:
        # Two letters only as initials, and as few as possible: search.cpp makes each such place dear, and this makes the word dear too.
        if len(w) == 2 and "Иницијали:" in clues[w]: out.write(f"{w}\t14\n")
        if len(w) >= 3 and w not in bad: out.write(f"{w}\t{0 if w in fun else 1.6}\n")
    for w, f in V.items():
        if w in seen or w in bad or w not in good and adjective(w): continue
        if w in good: out.write(f"{w}\t2\n"); continue
        i = infl(w)
        if i == 1 or f < (1e-7 if len(w) > 5 else 3e-7 if len(w) > 4 else 6e-7): continue
        out.write(f"{w}\t{6 + max(0, -math.log10(f) - 4.7) + 3 * i:.2f}\n")
