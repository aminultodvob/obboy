#!/usr/bin/env python3
"""Makes the two measuring lists from Dakshina's Bangla lexicon. Nothing from here is shipped.

    data/dakshina_lists.py LEXICONS BN.TXT OUT

dev.tsv is for choosing costs. test.tsv is 300 words the engine is never tuned on: spellings
that at least two people wrote, of words seen at least 10 times in the everyday sentences.
"""
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from build_dict import clean, count
import re

lex, sentences, out = map(Path, sys.argv[1:])
seen, _ = count(sentences, re.compile("[\u0985-\u09b9\u09ce\u09dc-\u09df][\u0981-\u09df\u200d]*"))
for name in ("dev", "test"):
    rows = []
    for line in open(lex / f"bn.translit.sampled.{name}.tsv", encoding="utf-8"):
        word, typed, n = line.rstrip("\n").split("\t")
        if int(n) >= 2 and typed.isalpha() and typed.isascii() and seen[clean(word)] >= 10:
            rows.append(f"{typed}\t{clean(word)}\n")
    rows.sort()
    if name == "test":
        rows = random.Random(300).sample(rows, 300)
    (out / f"{name}.tsv").write_text("".join(rows), encoding="utf-8")
    print(name, len(rows))
