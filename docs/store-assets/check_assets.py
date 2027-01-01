#!/usr/bin/env python3
"""Checks the Play Store graphics against the Play Console specs. Run from the repo root: python3 docs/store-assets/check_assets.py [icon] [feature]"""
import os, sys
from PIL import Image

icon = sys.argv[1] if len(sys.argv) > 1 else "docs/store-assets/icon-512.png"
feat = sys.argv[2] if len(sys.argv) > 2 else "docs/store-assets/feature-graphic-draft.png"
bad = 0

def report(name, path, size, modes, need_alpha, max_kb, formats):
    global bad
    im = Image.open(path)
    has_alpha = im.mode in ("RGBA", "LA") or "transparency" in im.info
    kb = os.path.getsize(path) / 1024
    ok = im.size == size and im.mode in modes and im.format in formats and has_alpha == need_alpha and kb <= max_kb
    print(f"{'PASS' if ok else 'FAIL'}  {name}: {im.size[0]}x{im.size[1]} {im.format} mode={im.mode} alpha={has_alpha} {kb:.0f} KB "
          f"(need {size[0]}x{size[1]}, {'/'.join(formats)}, alpha={need_alpha}, <= {max_kb} KB)")
    bad += 0 if ok else 1

report("icon", icon, (512, 512), ("RGBA",), True, 1024, ("PNG",))
report("feature graphic", feat, (1024, 500), ("RGB",), False, 15 * 1024, ("PNG", "JPEG"))
sys.exit(1 if bad else 0)
