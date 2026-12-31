#!/usr/bin/env python3
"""Validate catalog coherence, PNG specs, SVGs, and launcher XML files."""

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

    # Check generated flavors
    flavor_specs = [
        ("banners", (640, 360)),
        ("square", (512, 512)),
    ]
    for flavor, expected_size in flavor_specs:
        f_dir = ROOT / "app" / "src" / flavor
        drw_dir = f_dir / "res" / "drawable-nodpi"
        svg_dir = ROOT / "assets" / "svg" / flavor

        for xml_path in [
            f_dir / "res" / "xml" / "appfilter.xml",
            f_dir / "res" / "xml" / "drawable.xml",
            f_dir / "res" / "xml" / "theme_resources.xml",
            f_dir / "res" / "values" / "icon_pack.xml",
            f_dir / "assets" / "appfilter.xml",
        ]:
            if not xml_path.exists():
                errors.append(f"Missing XML: {xml_path}")
                continue
            try:
                ET.parse(xml_path)
            except ET.ParseError as exc:
                errors.append(f"Invalid XML {xml_path}: {exc}")

        for app in apps:
            png = drw_dir / f'{app["drawable"]}.png'
            svg = svg_dir / f'{app["drawable"]}.svg'
            if not png.exists():
                errors.append(f"[{flavor}] Missing PNG: {png.name}")
            else:
                with Image.open(png) as im:
                    if im.size != expected_size:
                        errors.append(f"[{flavor}] {png.name} size {im.size} != {expected_size}")
            if not svg.exists():
                errors.append(f"[{flavor}] Missing SVG: {svg.name}")

    # Check branding banners
    for folder, size in [
        ("drawable-xhdpi", (320, 180)),
        ("drawable-xxhdpi", (480, 270)),
        ("drawable-xxxhdpi", (640, 360)),
    ]:
        p = ROOT / "app" / "src" / "main" / "res" / folder / "tv_banner.png"
        if not p.exists():
            errors.append(f"Missing branding banner: {p}")
        else:
            with Image.open(p) as im:
                if im.size != size:
                    errors.append(f"Branding banner {p} size {im.size} != {size}")

    if errors:
        print(f"VALIDATION FAILED ({len(errors)} errors):")
        for e in errors:
            print(f"  - {e}")
        return 1

    print(
        f"VALIDATION PASSED: {len(apps)} apps, {len(seen_components)} component mappings, "
        f"banners (640x360) + square (512x512) PNGs/SVGs, XMLs & branding verified."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
