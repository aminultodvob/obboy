"""Makes the website's pictures from the store pictures, and its fonts from the app's. Run after store_art.py.
Needs Pillow, fonttools and brotli. The results are kept in site/files, so building the site needs none of them."""
from pathlib import Path
import shutil
from fontTools import subset
from fontTools.ttLib import TTFont
from PIL import Image

R = Path(__file__).resolve().parents[1]
STORE, ASSETS, OUT = R / "docs/store", R / "android/app/src/main/assets", R / "site/files"
OUT.mkdir(parents=True, exist_ok=True)


def save(im, name):
    im.save(OUT / name, quality=84, method=6)


for lang in ("en", "bn"):
    for shot in ("5-stickers", "6-emoji", "7-clipboard"):
        im = Image.open(STORE / lang / f"{shot}.png").convert("RGB").crop((0, 1360, 1080, 2160))
        save(im.resize((810, 600), Image.LANCZOS), f"{lang}-{shot[2:]}.webp")
    shutil.copy(STORE / f"feature-{lang}.png", OUT)
    shutil.copy(STORE / f"logo/name-{lang}-on-dark.svg", OUT / f"name-{lang}.svg")
shutil.copy(STORE / "logo/mark-on-dark.svg", OUT / "mark.svg")
save(Image.open(STORE / "en/2-probhat.png").convert("RGB").crop((0, 1360, 1080, 2160)), "probhat.webp")
themes = Image.open(STORE / "en/4-themes.png").convert("RGB")
for i, (x, y) in enumerate([(54, 1054), (552, 1054), (54, 1480), (552, 1480)], 1):
    save(themes.crop((x, y, x + 474, y + 312)), f"theme-{i}.webp")
Image.open(STORE / "icon-512.png").resize((96, 96), Image.LANCZOS).save(OUT / "icon.png", optimize=True)
for font, name in (("Figtree", "figtree"), ("NotoSansBengali", "bengali")):
    f = TTFont(ASSETS / f"{font}.ttf")
    f.flavor = "woff2"
    f.save(OUT / f"{name}.woff2")
o = subset.Options()
o.flavor, o.layout_features = "woff2", ["*"]
f = subset.load_font(R / "site/TiroBangla-Regular.ttf", o)
cut = subset.Subsetter(o)
cut.populate(unicodes=[*range(0x20, 0x7F), 0x964, 0x965, *range(0x980, 0xA00), 0x200C, 0x200D, 0x2018, 0x2019, 0x201C, 0x201D, 0x25CC])
cut.subset(f)
subset.save_font(f, OUT / "tiro.woff2", o)
(OUT / "fonts.txt").write_text(
    "\n\n".join(
        p.read_text()
        for p in (ASSETS / "Figtree-OFL.txt", ASSETS / "NotoSansBengali-OFL.txt", R / "site/TiroBangla-OFL.txt")
    )
)


def frame(x, w, top, neck, post, bars, slant=0):
    """One frame of the Shaheed Minar: two posts, a head that leans forward and catches the light, thin bars between."""
    base, out = 560, []
    l, r = x - w / 2, x + w / 2
    grow = w * 0.035
    y = lambda px, at: at + slant * (px - x) / w  # the side frames turn towards the middle

    def quad(a, b, colour, t=neck, u=base, wide=False):
        g = grow if wide else 0
        s = lambda p: x + (p - x) * (1 + 2 * g / w)
        pts = [(s(a), y(a, t)), (s(b), y(b, t)), (b, y(b, u) if u != base else u), (a, y(a, u) if u != base else u)]
        out.append(f'<path fill="{colour}" d="M' + "L".join(f"{p:.1f} {q:.1f}" for p, q in pts) + 'Z"/>')

    gap = (w - 2 * post) / (bars + 1)
    for i in range(1, bars + 1):
        c = l + post + gap * i
        quad(c - 2, c + 2, "#8f8a83")
        quad(c - 2, c + 2, "#c9c4bc", top + post, neck, True)
    for a, b in ((l, l + post), (r - post, r)):
        quad(a, b, "#cfcac2")
        quad(a, b, "#f7f4ee", top, neck, True)
    quad(l, r, "#f7f4ee", top, top + post, True)
    return "".join(out)


minar = (
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1200 640"><circle cx="600" cy="300" r="186" fill="#d3172e"/>'
    + frame(258, 104, 330, 400, 15, 3, 14)
    + frame(942, 104, 330, 400, 15, 3, -14)
    + frame(402, 132, 252, 340, 18, 3, 12)
    + frame(798, 132, 252, 340, 18, 3, -12)
    + frame(600, 208, 96, 236, 25, 4)
    + "".join(
        f'<path fill="{c}" d="M{600 - w} {y}H{600 + w}V{y + 16}H{600 - w}Z"/>'
        for w, y, c in ((400, 560, "#b9b4ac"), (450, 576, "#96918a"), (500, 592, "#736f69"), (550, 608, "#504d49"))
    )
    + "</svg>"
)
(OUT / "minar.svg").write_text(minar)
