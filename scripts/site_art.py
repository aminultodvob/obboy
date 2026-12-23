"""Makes the website's pictures from the store pictures, and its fonts from the app's. Run after store_art.py.
Needs Pillow, fonttools and brotli. The results are kept in site/files, so building the site needs none of them."""
from pathlib import Path
import shutil
from fontTools.ttLib import TTFont
from PIL import Image

R = Path(__file__).resolve().parents[1]
STORE, ASSETS, OUT = R / "docs/store", R / "android/app/src/main/assets", R / "site/files"
OUT.mkdir(parents=True, exist_ok=True)


def save(im, name):
    im.save(OUT / name, quality=84, method=6)


for lang in ("en", "bn"):
    for shot in ("1-type", "5-practice", "6-emoji", "7-clipboard"):
        im = Image.open(STORE / lang / f"{shot}.png").convert("RGB")
        save(im.resize((540, 1080), Image.LANCZOS), f"{lang}-{shot[2:]}.webp")
    shutil.copy(STORE / f"feature-{lang}.png", OUT)
    shutil.copy(STORE / f"logo/name-{lang}-on-dark.svg", OUT / f"name-{lang}.svg")
save(Image.open(STORE / "en/2-probhat.png").convert("RGB").crop((0, 1360, 1080, 2160)), "probhat.webp")
themes = Image.open(STORE / "en/4-themes.png").convert("RGB")
for i, (x, y) in enumerate([(54, 1054), (552, 1054), (54, 1480), (552, 1480)], 1):
    save(themes.crop((x, y, x + 474, y + 312)), f"theme-{i}.webp")
Image.open(STORE / "icon-512.png").resize((96, 96), Image.LANCZOS).save(OUT / "icon.png", optimize=True)
for font, name in (("Figtree", "figtree"), ("NotoSansBengali", "bengali")):
    f = TTFont(ASSETS / f"{font}.ttf")
    f.flavor = "woff2"
    f.save(OUT / f"{name}.woff2")
(OUT / "fonts.txt").write_text(
    "\n\n".join((ASSETS / f"{n}-OFL.txt").read_text() for n in ("Figtree", "NotoSansBengali"))
)
