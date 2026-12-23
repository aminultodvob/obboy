"""Checks a built APK, or the bundle for Google Play, against promises that source code alone cannot prove."""
import os
import re
import struct
import subprocess
import sys
import zipfile
from pathlib import Path

apk = Path(sys.argv[1])
bundle = apk.suffix == ".aab"
if bundle:
    # The manifest in a bundle is a protocol buffer, with the names in plain text.
    with zipfile.ZipFile(apk) as z:
        manifest = z.read("base/manifest/AndroidManifest.xml").decode("utf-8", "replace")
    perms = "\n".join(re.findall(r"android\.permission\.\w+", manifest))
    assert "VIBRATE" in perms, "the manifest could not be read"
else:
    sdk = Path(os.environ["ANDROID_HOME"]) / "build-tools"
    aapt = sorted(sdk.iterdir())[-1] / "aapt2"
    perms = subprocess.run([aapt, "dump", "permissions", apk], capture_output=True, text=True, check=True).stdout
bad = [p for p in perms.splitlines() if "INTERNET" in p or "NETWORK" in p]
assert not bad, f"network permission in the final manifest: {bad}"

size = apk.stat().st_size
assert size < 20_000_000, f"{size} bytes is over the 20 MB target"

abis = set()
with zipfile.ZipFile(apk) as z:
    for name in z.namelist():
        # A bundle also carries symbols for crash reports. They never reach a phone.
        if not name.endswith(".so") or "BUNDLE-METADATA" in name:
            continue
        abis.add(name.split("/")[-2])
        so = z.read(name)
        if so[4] != 2:  # 16 KB pages concern 64-bit code only
            continue
        phoff, = struct.unpack_from("<Q", so, 32)
        phentsize, phnum = struct.unpack_from("<HH", so, 54)
        for i in range(phnum):
            at = phoff + i * phentsize
            if struct.unpack_from("<I", so, at)[0] == 1:
                align, = struct.unpack_from("<Q", so, at + 48)
                assert align >= 16384, f"{name}: segment aligned to {align}, needs 16384"
assert {"arm64-v8a", "armeabi-v7a", "x86_64"} <= abis, abis
print(f"{'Bundle' if bundle else 'APK'} ok: {size / 1e6:.2f} MB, no network permission, 16 KB pages, {', '.join(sorted(abis))}")
