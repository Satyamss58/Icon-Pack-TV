#!/usr/bin/env python3
"""Validate 2-APK Slate TV Icon Pack (v4.0.0) coherence:
  - app/  (Manager APK: dev.slatetv.iconpack)
  - pack/ (Hidden Icon Pack APK: dev.slatetv.iconpack.pack)
"""

from __future__ import annotations

import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from PIL import Image

from glyphs import get_glyph_ops

ROOT = Path(__file__).resolve().parent.parent
CATALOG_PATH = ROOT / "tools" / "catalog.json"
DRAWABLE_RE = re.compile(r"^[a-z][a-z0-9_]*$")
HEX_RE = re.compile(r"^#[0-9A-Fa-f]{6}$")


def main() -> int:
    errors: list[str] = []
    catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    apps = catalog["apps"]
    cat_ids = {c["id"] for c in catalog["categories"]}

    seen_drawables: set[str] = set()
    seen_components: set[str] = set()

    for app in apps:
        name = app.get("name", "<unnamed>")
        drw = app.get("drawable", "")
        if not DRAWABLE_RE.match(drw):
            errors.append(f"{name}: invalid drawable name '{drw}'")
        if drw in seen_drawables:
            errors.append(f"{name}: duplicate drawable '{drw}'")
        seen_drawables.add(drw)

        if app.get("category") not in cat_ids:
            errors.append(f"{name}: unknown category '{app.get('category')}'")
        if not HEX_RE.match(app.get("color", "")):
            errors.append(f"{name}: invalid hex color '{app.get('color')}'")
        try:
            get_glyph_ops(app.get("glyph", ""))
        except KeyError as exc:
            errors.append(f"{name}: {exc}")

        comps = app.get("components", [])
        if not comps:
            errors.append(f"{name}: missing components list")
        for comp in comps:
            if "/" not in comp:
                errors.append(f"{name}: malformed component '{comp}'")
            if comp in seen_components:
                errors.append(f"{name}: duplicate component '{comp}'")
            seen_components.add(comp)

    app_dir = ROOT / "app" / "src" / "main"
    pack_dir = ROOT / "pack" / "src" / "main"
    drw_dir = pack_dir / "res" / "drawable-nodpi"

    xml_files = [
        app_dir / "AndroidManifest.xml",
        app_dir / "res" / "xml" / "file_paths.xml",
        pack_dir / "AndroidManifest.xml",
        pack_dir / "res" / "xml" / "appfilter.xml",
        pack_dir / "res" / "xml" / "appfilter_banners.xml",
        pack_dir / "res" / "xml" / "appfilter_icons.xml",
        pack_dir / "res" / "xml" / "tv_iconpack.xml",
        pack_dir / "res" / "xml" / "drawable.xml",
        pack_dir / "res" / "xml" / "theme_resources.xml",
        pack_dir / "res" / "values" / "icon_pack.xml",
        pack_dir / "assets" / "appfilter.xml",
    ]
    for xml_path in xml_files:
        if not xml_path.exists():
            errors.append(f"Missing XML: {xml_path}")
            continue
        try:
            ET.parse(xml_path)
        except ET.ParseError as exc:
            errors.append(f"Invalid XML {xml_path}: {exc}")

    # Enforce hidden pack contract (no launcher tile in APK 2)
    pack_manifest = (pack_dir / "AndroidManifest.xml").read_text(encoding="utf-8")
    if "android.intent.category.LAUNCHER" in pack_manifest or "android.intent.category.LEANBACK_LAUNCHER" in pack_manifest:
        errors.append("pack/src/main/AndroidManifest.xml must NOT contain LAUNCHER or LEANBACK_LAUNCHER categories")
    if "dev.slatetv.iconpack.ICON_PACK" not in pack_manifest:
        errors.append("pack/src/main/AndroidManifest.xml missing dev.slatetv.iconpack.ICON_PACK intent filter")

    # Enforce Manager visibility & no duplicate theme filter in APK 1
    app_manifest = (app_dir / "AndroidManifest.xml").read_text(encoding="utf-8")
    if "dev.slatetv.iconpack.ICON_PACK" not in app_manifest:
        errors.append("app/src/main/AndroidManifest.xml missing <queries> for dev.slatetv.iconpack.ICON_PACK")
    if "org.adw.launcher.THEMES" in app_manifest.split("</queries>", 1)[-1]:
        errors.append("app/src/main/AndroidManifest.xml should not register org.adw.launcher.THEMES on Manager activity")

    # Check runtime catalog in pack module
    runtime_json = pack_dir / "assets" / "catalog_runtime.json"
    if not runtime_json.exists():
        errors.append(f"Missing runtime catalog: {runtime_json}")
    else:
        rt = json.loads(runtime_json.read_text(encoding="utf-8"))
        if len(rt.get("apps", [])) != len(apps):
            errors.append(f"catalog_runtime.json has {len(rt.get('apps', []))} apps != {len(apps)}")

    for app in apps:
        b_png = drw_dir / f'{app["drawable"]}.png'
        i_png = drw_dir / f'{app["drawable"]}_icon.png'
        for p, expected in [(b_png, (640, 360)), (i_png, (512, 512))]:
            if not p.exists():
                errors.append(f"Missing PNG in pack/: {p.name}")
            else:
                with Image.open(p) as im:
                    if im.size != expected:
                        errors.append(f"{p.name} size {im.size} != {expected}")
        for svg in [
            ROOT / "assets" / "svg" / "banners" / f'{app["drawable"]}.svg',
            ROOT / "assets" / "svg" / "square" / f'{app["drawable"]}.svg',
        ]:
            if not svg.exists():
                errors.append(f"Missing SVG: {svg}")

    for mod_name, mod_dir in [("app", app_dir), ("pack", pack_dir)]:
        for folder, size in [("drawable-xhdpi", (320, 180)), ("drawable-xxhdpi", (480, 270)), ("drawable-xxxhdpi", (640, 360))]:
            p = mod_dir / "res" / folder / "tv_banner.png"
            if not p.exists():
                errors.append(f"Missing branding banner in {mod_name}: {p}")
            else:
                with Image.open(p) as im:
                    if im.size != size:
                        errors.append(f"Branding banner {p} size {im.size} != {size}")
        fg = mod_dir / "res" / "drawable-nodpi" / "ic_launcher_foreground.png"
        if not fg.exists():
            errors.append(f"Missing ic_launcher_foreground.png in {mod_name}: {fg}")

    if errors:
        print(f"VALIDATION FAILED ({len(errors)} errors):")
        for e in errors:
            print(f"  - {e}")
        return 1

    print(
        f"VALIDATION PASSED: {len(apps)} apps, {len(seen_components)} component mappings, "
        f"2-APK split verified (Manager app/ + hidden Icon Pack pack/)."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
