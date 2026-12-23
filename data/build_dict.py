#!/usr/bin/env python3
"""Builds the word files the keyboard ships: android/app/src/main/assets/{bn,en}.dict

    data/build_dict.py FOLDER bn
    data/build_dict.py FOLDER en

FOLDER holds what docs/LICENSES.md names: bn.txt and en.txt (Common Voice's sentence-collector.txt),
wiki.bn.txt, wiki.en.txt and wiki2.en.txt (its sentences from Wikipedia), riti.json (riti's
dictionary.json) and scowl/ (SCOWL's folder `final`). Only words and counts go into the files.

File, all little-endian:
    "OBD1", nodes u32, heads u32, pairs u32, weight of all words together u32
    nodes:  child u32, letter u8, best u8, own u8, capitals u8
            child's top bit marks the last of its sisters, the next one a node without children.
            Such a node still points where its children would be, so that a parent can be found.
            capitals: 1 the first letter, 2 every letter, 4 a rude word
    heads:  node u32, first pair u32          what follows this word
    pairs:  node u32, its top 8 bits the weight
The words are a tree of letters. `own` says how common a word is, 0 if the path is not a word;
`best` is the highest `own` below. Weights are 12 * log2(count + 1) + 1.
A Bangla letter is its code point - 0x900, ZWJ is 1, others are ASCII.
"""
import collections
import json
import math
import re
import struct
import sys
import unicodedata
from pathlib import Path

OUT = Path(__file__).parent.parent / "android/app/src/main/assets"
FOLLOWERS = 12


def clean(s):
    s = unicodedata.normalize("NFC", s)
    for a, b in (("\u09af\u09bc", "\u09df"), ("\u09a1\u09bc", "\u09dc"), ("\u09a2\u09bc", "\u09dd"), ("\u200c", "")):
        s = s.replace(a, b)
    # At the start of a word র্য is always the র of র\u200d্যাব, which many type without its joiner.
    s = re.sub("(?<![\u0980-\u09ff\u200d])\u09b0\u09cd\u09af", "\u09b0\u200d\u09cd\u09af", s)
    # A joiner only has work to do between a letter and its hasanta.
    return re.sub("\u200d(?!\u09cd)", "", s)


def letter(c):
    n = ord(c)
    return n - 0x900 if n >= 0x980 and n != 0x200D else 1 if n == 0x200D else n


def weight(count):
    return min(255, 1 + round(12 * math.log2(count + 1)))


def lines(path):
    """Every sentence once, so that a repeated one does not weigh more."""
    return dict.fromkeys(l.strip() for l in open(path, encoding="utf-8"))


# The old written language, from books out of copyright. Few people type it today.
OLD = re.compile(r"(^|\s)(করিয়া|হইয়া|হইল|হইলে|করিল|তাহার|তাহাকে|তাহা|তাহাদের|তাহারা|যাহা|যাহার|কহিল|কহিলেন|হইতে|বলিল|বলিয়া|"
                 r"বলিলেন|করিতে|হইবে|করিলেন|ইহা|ইহার|কহিলাম|লইয়া|\w+(ইয়াছে|িয়াছে|িতেছে|িয়াছিল|িতেছিল|িলাম|িয়াছি|িতেছি)\w*)(?=\s|$)")


def count(path, word):
    words, pairs = collections.Counter(), collections.Counter()
    old = re.compile(clean(OLD.pattern))
    for line in lines(path):
        if old.search(clean(line)):
            continue
        for part in re.split(r"[।.?!;:,\"“”()—–]", clean(line)):
            ws = word.findall(part)
            words.update(ws)
            pairs.update(zip(ws, ws[1:]))
    return words, pairs


def write(name, words, pairs, capitals={}):
    root = {}
    for w in words:
        at = root
        for c in w:
            at = at.setdefault(c, {})
        at[""] = w
    order, first, where = [("", root)], {}, {}
    i = 0
    while i < len(order):
        first[i] = len(order)
        kids = sorted((c, n) for c, n in order[i][1].items() if c)
        order += kids
        if "" in order[i][1]:
            where[order[i][1][""]] = i
        i += 1
    own = [weight(words[n[""]]) if "" in n else 0 for _, n in order]
    best = own[:]
    child, last, leaf = [first[i] for i in range(len(order))], [False] * len(order), [False] * len(order)
    for i in range(len(order) - 1, -1, -1):
        kids = len([c for c in order[i][1] if c])
        if kids:
            last[first[i] + kids - 1] = True
            best[i] = max(own[i], max(best[first[i]:first[i] + kids]))
        leaf[i] = not kids
    nodes = b"".join(
        struct.pack("<IBBBB", child[i] | last[i] << 31 | leaf[i] << 30, letter(order[i][0]) if i else 0, best[i], own[i],
                    capitals.get(order[i][1].get(""), 0))
        for i in range(len(order)))
    after = collections.defaultdict(list)
    for (a, b), n in pairs.items():
        if n >= 5 and a in where and b in where:
            after[where[a]].append((n, where[b]))
    heads, tails = b"", []
    for a in sorted(after):
        heads += struct.pack("<II", a, len(tails))
        tails += [where_b | weight(n) << 24 for n, where_b in sorted(after[a], reverse=True)[:FOLLOWERS]]
    total = round(12 * math.log2(sum(words.values())))
    data = b"OBD1" + struct.pack("<IIII", len(order), len(after), len(tails), total) + nodes + heads + struct.pack(f"<{len(tails)}I", *tails)
    (OUT / name).write_bytes(data)
    print(name, len(words), "words", len(order), "nodes", len(tails), "pairs", len(data), "bytes")


# Never offered unless typed in full. Stems, so that the endings go with them.
RUDE = {
    "bn": "চুদ চোদ মাগি মাগী খানকি খানকী বেশ্যা বাল্ছাল বাঞ্চোদ বানচোদ গুদ ভোদা নুনু ধোন হারামজাদ শুয়োরের কুত্তার রেন্ডি পোঁদ",
    "en": "fuck shit cunt bitch whore slut nigger nigga faggot dick cock pussy asshole bastard wank porn rape",
}


def rude(words, code):
    stems = RUDE[code].split()
    # Whole words for short stems that also begin decent ones.
    exact = {"dick", "cock", "ধোন", "গুদ", "rape", "wank"}
    return {w for w in words if any(w == t if t in exact else w.startswith(t) for t in stems)}


BANGLA = re.compile("[\u0985-\u09b9\u09ce\u09dc-\u09df][\u0981-\u09df\u200d]*")


def bangla(folder):
    seen, pairs = count(folder / "bn.txt", BANGLA)
    more, more_pairs = count(folder / "wiki.bn.txt", BANGLA)
    # People write to each other more as they speak than as an encyclopedia does.
    for total in (seen, pairs):
        for k in total:
            total[k] *= 4
    seen.update(more)
    pairs.update(more_pairs)
    known = {clean(w) for ws in json.load(open(folder / "riti.json", encoding="utf-8")).values() for w in ws}
    known = {w for w in known if BANGLA.fullmatch(w)}
    # One letter alone is seldom a word, and a hasanta at the end is a word cut short.
    alone = {w for w in seen if len(w) == 1 and w not in "ও এ সে ঐ".split()}
    words = {w: seen[w] for w in known} | {w: n for w, n in seen.items() if n >= 12}
    words = {w: n for w, n in words.items() if w not in alone and not w.endswith("\u09cd\u200d")}
    write("bn.dict", words, pairs, dict.fromkeys(rude(words, "bn"), 4))


ENGLISH = re.compile(r"[A-Za-z]+(?:'[A-Za-z]+)*")


def spoken(path):
    """Words, pairs, and how each word is written when it does not start a sentence."""
    words, pairs, forms = collections.Counter(), collections.Counter(), collections.Counter()
    for line in lines(path):
        for i, part in enumerate(re.split(r"[.?!;:,\"“”()—–]", line.replace("’", "'"))):
            ws = ENGLISH.findall(part)
            low = [w.lower() for w in ws]
            words.update(low)
            pairs.update(zip(low, low[1:]))
            forms.update(ws[i == 0:])
    return words, pairs, forms


def english(folder):
    words, pairs, forms = collections.Counter(), collections.Counter(), collections.Counter()
    # People write to each other more as they speak than as an encyclopedia does.
    for name, times in (("en.txt", 20), ("wiki.en.txt", 1), ("wiki2.en.txt", 1)):
        for total, new in zip((words, pairs, forms), spoken(folder / name)):
            for k, n in new.items():
                total[k] += n * times
    listed, lower = set(), set()
    for f in (folder / "scowl").iterdir():
        kind, size = f.name.rsplit(".", 1)
        if int(size) <= 60 and kind.split("-")[0] in ("english", "american", "british"):
            for w in open(f, encoding="iso-8859-1"):
                w = w.strip()
                if ENGLISH.fullmatch(w) and (len(w) > 1 or w in "aI"):
                    listed.add(w.lower())
                    lower |= {w} if w.islower() else set()
    capitals = {}
    for w in words:
        first, every = forms[w.capitalize()], forms[w.upper()] if len(w) > 1 else 0
        small = forms[w]
        if w in lower and small * 8 > first + every:
            continue
        if first + every > small:
            capitals[w] = 2 if every > first else 1
    # Names and new words that no list has, if they are common.
    keep = {w: words[w] for w in listed} | {
        w: n for w, n in words.items() if n >= 40 and len(w) > 2 and "'" not in w and w in capitals}
    for w in rude(keep, "en"):
        capitals[w] = capitals.get(w, 0) | 4
    write("en.dict", keep, pairs, capitals)


if __name__ == "__main__":
    {"bn": bangla, "en": english}[sys.argv[2]](Path(sys.argv[1]))
