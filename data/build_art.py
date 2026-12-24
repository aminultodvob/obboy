"""Builds the pictures and fonts of the stickers and GIFs, into the app's assets.

    npm pack @lobehub/fluent-emoji-3d@1.1.0
    npm pack @lobehub/fluent-emoji-anim-1@1.0.0      (and -2, -3, -4)
    unpack each into its own folder below PICTURES, then
    python3 data/build_art.py PICTURES BalooDa2[wght].ttf Galada-Regular.ttf

Still pictures are 256 pixels square. Moving ones become one sheet each: FRAMES pictures, COLUMNS in a row.
Beside each font lies its licence, copied by hand. Needs Pillow and fonttools. Sources and licences are in docs/LICENSES.md.
"""
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
from PIL import Image

STILL = """
    1f42f 1f3cf 1f6fa 1f68c 1f697 1f319 2b50 1f31e 2601-fe0f 1f327-fe0f 1f525 1f389 1f388 1f382 1f381 1f375 1f35b
    1f338 1f33a 1f339 1f490 1f33c 2764-fe0f 1f494 1f48c 1f4af 1f680 1f1e7-1f1e9 1f54c 1fa94 1fab7 1f384 2744-fe0f
    1f4da 23f0 1f3c6 1f4b8 1f4b5 1f932 1f44d 1f64f 1f44f 1f4aa 1f44b 1f91d 1f48d 1f941 1f54a-fe0f 1f315 1f340 2728
    1f3a7 1f41f 1f96d 1fa81 1f33b 2757 2753 1f4a4
    1f602 1f923 1f970 1f62d 1f621 1f634 1f60e 1f973 1f914 1f631 1f97a 1f60d 1f618 1f917 1f644 1f605 1f607 1f929
    1f60b 1f92f 1f924 1f648 1f913 1f92a
""".split()
MOVING = """
    1f602 1f923 1f970 1f62d 1f621 1f634 1f60e 1f973 1f914 1f631 1f97a 1f60d 1f618 1f917 1f644 1f605 1f929 1f60b
    1f92f 1f913 1f92a 1f648 1f44d 1f44f 1f4aa 1f44b 1f64f 1f525 1f389 1f31e 1f42f 1f382 1f375
""".split()
FRAMES, COLUMNS, SIZE = 24, 6, 160

src, baloo, galada = map(Path, sys.argv[1:])
assets = Path(__file__).parents[1] / "android/app/src/main/assets"
art = assets / "art"
(art / "moving").mkdir(parents=True, exist_ok=True)
still = {p.stem: p for p in src.glob("**/fluent-emoji-3d*/**/assets/*.webp")}
moving = {p.stem: p for p in src.glob("**/fluent-emoji-anim*/**/assets/*.webp")}



def one(code):
    im = Image.open(still[code]).convert("RGBA")
    assert im.size == (256, 256), code
    im.save(art / f"{code}.webp", quality=82, method=6)


def sheet(code):
    im = Image.open(moving[code])
    out = Image.new("RGBA", (SIZE * COLUMNS, SIZE * (FRAMES // COLUMNS)))
    for i in range(FRAMES):
        im.seek(i * im.n_frames // FRAMES)
        frame = im.convert("RGBA").resize((SIZE, SIZE), Image.LANCZOS)
        out.paste(frame, (i % COLUMNS * SIZE, i // COLUMNS * SIZE))
    out.save(art / "moving" / f"{code}.webp", quality=56, method=6, alpha_quality=70)


with ProcessPoolExecutor() as pool:
    list(pool.map(one, STILL))
    list(pool.map(sheet, MOVING))

SIGNS = [*range(0x20, 0x7F), *range(0xA0, 0x100), *range(0x980, 0xA00), 0x964, 0x965, 0x200C, 0x200D]
SIGNS += [0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2026, 0x25CC, 0x20B9]


def cut(source, name, weight=None):
    font = TTFont(source)
    if weight:
        font = instancer.instantiateVariableFont(font, {"wght": weight})
    options = subset.Options(layout_features=["*"], name_IDs=["*"], hinting=False, notdef_outline=True)
    cutter = subset.Subsetter(options)
    cutter.populate(unicodes=SIGNS)
    cutter.subset(font)
    font.save(assets / name)


cut(baloo, "BalooDa2.ttf", 800)
cut(galada, "Galada.ttf")

size = lambda pattern: sum(p.stat().st_size for p in art.glob(pattern))
print(len(STILL), "still,", size("*.webp"), "bytes;", len(MOVING), "moving,", size("moving/*.webp"), "bytes")
