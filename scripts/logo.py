"""The logo, drawn once and written everywhere: the app's icon and names, and the pictures for the store.

Our own drawing, chosen by the owner. Every letter is one round stroke, and a red sun, or a fingertip, rests in the first one: in
the bowl of অ, in the O of Obboy. Run it after a change: python3 scripts/logo.py. Needs Pillow."""
import math
import re
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "android/app/src/main/res"
# The green and red of Bangladesh. The green is deeper than the flag's, or the red would be hard to see on it.
GROUND, PAPER, SUN = "#00523C", "#FFF8EC", "#F5333F"
# The same on a light ground.
LEAF, RED = "#006A4E", "#E0223A"


def arc(x, y, r, start, end):
    """Part of a circle as curves. Degrees, clockwise from the right, as the screen counts them."""
    n = max(1, math.ceil(abs(end - start) / 45))
    step = math.radians((end - start) / n)
    k = 4 / 3 * math.tan(step / 4)
    out = ""
    for i in range(n + 1):
        t = math.radians(start) + step * i
        c, s = math.cos(t), math.sin(t)
        if i == 0:
            out = f"M{x + r * c:.2f} {y + r * s:.2f}"
        else:
            u = t - step
            out += (f"C{x + r * (math.cos(u) - k * math.sin(u)):.2f} {y + r * (math.sin(u) + k * math.cos(u)):.2f} "
                    f"{x + r * (c + k * s):.2f} {y + r * (s - k * c):.2f} {x + r * c:.2f} {y + r * s:.2f}")
    return out


# Strokes, whole circles as (x, y, radius), dots in the ink, and the fingertip. All on one line: top 22, foot 81.
A = [arc(41.5, 57, 20.5, 207, -88), "M57.5 70L75 81V27"]
MARK = dict(size=(88, 72), at=(6, 16.2), wide=10.5, lines=["M12 22H88"] + A, round=[], dots=[], tip=(41.5, 57, 8.8))
BANGLA = dict(size=(222, 79), at=(6, 16), wide=10.5, round=[], dots=[(188, 87, 6)], tip=(41.5, 57, 8.8),
              lines=["M12 22H222", "M126 32L94 54L126 81V27", "M162 25C154 27 151.5 32 153.5 40C156 50 159.5 57 158.5 66C157.5 75 152 79 145 81.5",
                     "M178 26C186 29 194 33 200 39C192 42.5 185.5 47 180.5 52.500C193 56.5 204.5 66 212 81V27"] + A)
ENGLISH = dict(size=(255, 82), at=(4, 15), wide=10.5, dots=[], tip=(33, 45, 9.3),
               round=[(33, 45, 23.7), (90.5, 53, 15.5), (140, 53, 15.5), (189, 53, 15.5)],
               lines=["M75 21V53", "M124.5 21V53", "M219 37.5V51C219 62 225.5 68.5 234 68.5C243 68.5 249 62 249 51V37.5",
                      "M249 51V73C249 84 242.5 91 233 91C228.5 91 225 89.5 222 87"])


def ring(x, y, r):
    return f"M{x - r:g} {y:g}a{r:g} {r:g} 0 1 0 {2 * r:g} 0a{r:g} {r:g} 0 1 0 {-2 * r:g} 0Z"


def vector(name, box, scale, move, paths, note, dp):
    """An Android vector drawing."""
    out = ['<?xml version="1.0" encoding="utf-8"?>', f"<!-- {note} Written by scripts/logo.py. -->",
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           f'    android:width="{dp[0]:g}dp"', f'    android:height="{dp[1]:g}dp"',
           f'    android:viewportWidth="{box[0]:g}"', f'    android:viewportHeight="{box[1]:g}">',
           f'    <group android:scaleX="{scale:g}" android:scaleY="{scale:g}" android:translateX="{move[0]:g}" android:translateY="{move[1]:g}">']
    for d, wide, color in paths:
        out.append(f'        <path android:pathData="{d}"')
        out.append(f'            android:strokeWidth="{wide:g}" android:strokeColor="{color}" android:strokeLineCap="round" android:strokeLineJoin="round" />'
                   if wide else f'            android:fillColor="{color}" />')
    (RES / "drawable" / f"{name}.xml").write_text("\n".join(out + ["    </group>", "</vector>", ""]))


def ink(m, color):
    return [(d, m["wide"], color) for d in m["lines"] + [ring(*c) for c in m["round"]]] + [(ring(*c), 0, color) for c in m["dots"]]


def svg(m, color, tip):
    (x, y), (w, h) = m["at"], m["size"]
    body = "".join(f'<path d="{d}"' + (f' stroke="{c}" stroke-width="{s:g}"/>' if s else f' fill="{c}"/>') for d, s, c in ink(m, color) + [(ring(*m["tip"]), 0, tip)])
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x} {y} {w} {h}" fill="none" stroke-linecap="round" stroke-linejoin="round">{body}</svg>\n'


def points(d):
    """A path as short straight steps."""
    at, first, out = (0, 0), None, []
    for op, rest in re.findall(r"([MLHVCZ])([^MLHVCZ]*)", d):
        n = [float(v) for v in rest.split()]
        if op == "M": at = first = (n[0], n[1]); out.append(at)
        elif op == "L": at = (n[0], n[1]); out.append(at)
        elif op == "H": at = (n[0], at[1]); out.append(at)
        elif op == "V": at = (at[0], n[0]); out.append(at)
        elif op == "Z": at = first; out.append(at)
        elif op == "C":
            for k in range(0, len(n), 6):
                p = [at, (n[k], n[k + 1]), (n[k + 2], n[k + 3]), (n[k + 4], n[k + 5])]
                for i in range(1, 61):
                    t = i / 60
                    q = ((1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t ** 3)
                    out.append((sum(a * b[0] for a, b in zip(q, p)), sum(a * b[1] for a, b in zip(q, p))))
                at = p[3]
    return out


def paint(im, m, left, top, scale, color, tip):
    """Draws a mark on a picture, its corner at left, top. The picture should be larger than needed and made smaller after."""
    draw = ImageDraw.Draw(im)
    at = lambda x, y: (left + (x - m["at"][0]) * scale, top + (y - m["at"][1]) * scale)

    def dot(x, y, r, c):
        a, b = at(x, y)
        draw.ellipse((a - r * scale, b - r * scale, a + r * scale, b + r * scale), fill=c)

    def line(d, c):
        # One round brush, moved along in steps too small to see.
        p = points(d)
        for a, b in zip(p, p[1:]):
            n = max(1, int(max(abs(b[0] - a[0]), abs(b[1] - a[1])) * scale))
            for i in range(n + 1):
                dot(a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n, m["wide"] / 2, c)

    for d in m["lines"]:
        line(d, color)
    for x, y, r in m["round"]:
        # The hole stays open: a ring drawn by itself.
        a, b = at(x, y)
        out = (r + m["wide"] / 2) * scale
        draw.ellipse((a - out, b - out, a + out, b + out), outline=color, width=round(m["wide"] * scale))
    for x, y, r in m["dots"]:
        dot(x, y, r, color)
    dot(*m["tip"], tip)


def icon(size, ground=GROUND, color=PAPER, tip=SUN, part=.62):
    big = size * 4
    im = Image.new("RGB", (big, big), ground)
    w, h = MARK["size"]
    s = big * part / w
    paint(im, MARK, (big - w * s) / 2, (big - h * s) / 2, s, color, tip)
    return im.resize((size, size), Image.LANCZOS)


if __name__ == "__main__":
    # The launcher shows the middle 72 of 108 and may cut it to a circle.
    s = .52
    w, h = MARK["size"]
    move = (54 - (MARK["at"][0] + w / 2) * s, 54 - (MARK["at"][1] + h / 2) * s)
    vector("letter", (108, 108), s, move, ink(MARK, PAPER) + [(ring(*MARK["tip"]), 0, SUN)], "The mark: the letter with a fingertip in it.", (108, 108))
    for name, m in (("bn", BANGLA), ("en", ENGLISH)):
        w, h = m["size"]
        dp = (w * 48 / h, 48)
        move = (-m["at"][0], -m["at"][1])
        vector(f"name_{name}", m["size"], 1, move, ink(m, "#000"), "The name, without its fingertip.", dp)
        vector(f"tip_{name}", m["size"], 1, move, [(ring(*m["tip"]), 0, "#000")], "The fingertip in the name.", dp)
    out = ROOT / "docs/store/logo"
    out.mkdir(parents=True, exist_ok=True)
    for name, m in (("mark", MARK), ("name-bn", BANGLA), ("name-en", ENGLISH)):
        (out / f"{name}-on-dark.svg").write_text(svg(m, PAPER, SUN))
        (out / f"{name}-on-light.svg").write_text(svg(m, LEAF, RED))
