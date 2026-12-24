"""Builds data/emoji.tsv from the npm package emojibase-data.

    npm pack emojibase-data@18.0.0 && tar xzf emojibase-data-18.0.0.tgz
    python3 data/build_emoji.py package

Columns: group, emoji, its five skin tones, search words. The emoji's own names come first in the
search words, one per language, before the first "|".
"""
import json
import sys
import unicodedata
from pathlib import Path

GROUPS = {0: 0, 1: 1, 3: 2, 4: 3, 6: 4, 5: 5, 7: 6, 8: 7, 9: 8}  # their number to our order

# Our own Bangla names, where Unicode's is a greeting and not what the picture shows. The other name can still be searched for.
NAMES = {"1F64F": "জোড় হাত"}

src = Path(sys.argv[1])
load = lambda lang: json.loads((src / lang / "data.json").read_text())
bangla = {e["hexcode"]: e for e in load("bn")}


def words(entry):
    clean = lambda s: unicodedata.normalize("NFC", s).lower().replace("|", " ").replace("’", "'")
    name = clean(entry["label"])
    seen = set(name.split())
    tags = [w for t in entry.get("tags", []) for w in clean(t).split()]
    return name, [w for w in dict.fromkeys(tags) if w not in seen]


rows = []
for e in load("en"):
    if e.get("group") not in GROUPS:
        continue
    skins = {s["tone"]: s["emoji"] for s in e.get("skins", []) if isinstance(s.get("tone"), int)}
    tones = " ".join(skins[t] for t in sorted(skins))
    en, en_tags = words(e)
    bn, bn_tags = words(bangla.get(e["hexcode"], {"label": ""}))
    if own := NAMES.get(e["hexcode"]):
        bn, bn_tags = own, bn.split() + bn_tags
    rows.append((GROUPS[e["group"]], e["order"], e["emoji"], tones, f"{en};{bn}|{' '.join(en_tags + bn_tags)}"))
rows.sort()
out = Path(__file__).with_name("emoji.tsv")
out.write_text("".join(f"{g}\t{e}\t{t}\t{w}\n" for g, _, e, t, w in rows))
print(len(rows), "emoji,", sum(len(r[3].split()) for r in rows), "skin tones,", out.stat().st_size, "bytes")
