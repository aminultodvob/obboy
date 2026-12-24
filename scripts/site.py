"""Builds the website into build/site. `python3 scripts/site.py` to look at it, add `release` to refuse unfinished details."""
from html import escape
from pathlib import Path
import json
import re
import shutil
import sys

R = Path(__file__).resolve().parents[1]
SITE, OUT = R / "site", R / "build/site"
release = "release" in sys.argv[1:]
d = json.loads((SITE / "details.json").read_text())

empty = [k for k in ("developer_name", "contact_email", "privacy_date") if not d[k].strip()]
if release and empty:
    sys.exit("Not ready. Fill in site/details.json: " + ", ".join(empty))
developer, email, date = (
    escape(d[k].strip() or f"[{k}]") for k in ("developer_name", "contact_email", "privacy_date")
)

shutil.rmtree(OUT, ignore_errors=True)
shutil.copytree(SITE / "files", OUT)
for f in ("style.css", "demo.js"):
    shutil.copy(SITE / f, OUT)

arrow = '<svg viewBox="0 0 24 24"><path d="{}"/></svg>'
shift = arrow.format("M12 4 4 12h4v7h8v-7h4z")
erase = arrow.format("M8 5h13v14H8l-6-7zM12 9.500l5 5m0-5-5 5")
send = arrow.format("m5 5 15 7-15 7 3-7z")


def key(c):
    return f'<b data-k="{c}">{c}</b>'


keys = "".join(
    f'<div class="row">{r}</div>'
    for r in (
        "".join(map(key, "qwertyuiop")),
        "".join(map(key, "asdfghjkl")),
        f'<b class="wide">{shift}</b>' + "".join(map(key, "zxcvbnm")) + f'<b class="wide">{erase}</b>',
        '<b class="wide" lang="bn">১২৩</b><b>,</b><b class="space" data-k=" ">•••</b>'
        f'<b lang="bn">।</b><b class="go" data-k="send">{send}</b>',
    )
)

page = (SITE / "index.html").read_text()
texts = {lang: json.loads((SITE / f"{lang}.json").read_text()) for lang in ("bn", "en")}
assert texts["bn"].keys() == texts["en"].keys(), texts["bn"].keys() ^ texts["en"].keys()
for lang, t in texts.items():
    bn = lang == "bn"
    if d["on_google_play"]:
        play = f'<a class="play" href="https://play.google.com/store/apps/details?id=com.obboy.keyboard">{t["get"]}</a>'
    else:
        play = f'<p class="soon">{t["soon"]}</p>'
    values = t | {
        "lang": lang,
        "own": "" if bn else "en/",
        "up": "" if bn else "../",
        "other": "en" if bn else "bn",
        "other_href": "en/" if bn else "../",
        "privacy_at": "#bn" if bn else "",
        "logo_w": "112" if bn else "124",
        "address": escape(d["site_address"]),
        "developer": developer,
        "email": email,
        "keys": keys,
        "play": play,
        "names": "".join(f"<li>{n}</li>" for n in t["names"]),
        "faq": "".join(f"<details><summary>{q}</summary><p>{a}</p></details>" for q, a in t["faq"]),
    }
    html = re.sub(r"\{\{(\w+)\}\}", lambda m: values[m[1]], page)
    to = OUT / ("index.html" if bn else "en/index.html")
    to.parent.mkdir(exist_ok=True)
    to.write_text(html)

# One policy for the store and the site: the text lives in docs/store/privacy.html.
policy = (R / "docs/store/privacy.html").read_text()
for old, new in (("RELEASE_DATE", date), ("DEVELOPER_NAME", developer), ("CONTACT_EMAIL", email)):
    assert old in policy, old
    policy = policy.replace(old, new)
(OUT / "privacy.html").write_text(policy)

# Every file a page names must be there, and nothing may be loaded from anyone else.
for f in OUT.rglob("*.html"):
    html = f.read_text()
    assert "{{" not in html, f
    for link in re.findall(r'(?:src|href)="([^"]*)"', html):
        if link.startswith(("http", "mailto:", "#")):
            continue
        to = f.parent / link.split("#")[0]
        assert (to / "index.html" if to.is_dir() else to).is_file(), f"{f}: {link}"
    assert not re.search(r'src="http', html), f"{f} loads something from another site"
print("Built", OUT, "" if not empty else "for looking only. Still empty: " + ", ".join(empty))
