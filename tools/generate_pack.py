#!/usr/bin/env python3
"""Generate unified single-APK Slate TV Icon Pack (v3.0.0) assets.

Bundles BOTH clean transparent 16:9 banners (<name>.png, 640x360) AND
transparent 1:1 square icons (<name>_icon.png, 512x512) inside app/src/main/,
plus standard appfilter.xml (banners default), appfilter_banners.xml,
appfilter_icons.xml, tv_iconpack.xml (dual-format), drawable.xml, SVGs, and branding.

Usage:
  python3 tools/generate_pack.py [--style transparent|slate|tinted]
"""

from __future__ import annotations

import argparse
import html
import json
from pathlib import Path
from typing import Any

from PIL import Image, ImageDraw, ImageFont

from glyphs import draw_glyph_pil, glyph_to_svg

ROOT = Path(__file__).resolve().parent.parent
CATALOG_PATH = ROOT / "tools" / "catalog.json"

FONT_BOLD_CANDIDATES = [
    "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/truetype/freefont/FreeSansBold.ttf",
]
FONT_REG_CANDIDATES = [
    "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
    "/usr/share/fonts/truetype/freefont/FreeSans.ttf",
]


def _load_font(candidates: list[str], size: int) -> ImageFont.FreeTypeFont:
    for path in candidates:
        if Path(path).exists():
            return ImageFont.truetype(path, size=size)
    return ImageFont.load_default()


def _hex_rgb(h: str) -> tuple[int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def _blend_hex(base: str, accent: str, ratio: float) -> str:
    br, bg, bb = _hex_rgb(base)
    ar, ag, ab = _hex_rgb(accent)
    r = int(round(br * (1 - ratio) + ar * ratio))
    g = int(round(bg * (1 - ratio) + ag * ratio))
    b = int(round(bb * (1 - ratio) + ab * ratio))
    return f"#{r:02X}{g:02X}{b:02X}"


def _colors_for_style(style: str, palette: dict[str, str], accent: str) -> dict[str, str | None]:
    if style == "transparent":
        return {
            "bg": None,
            "badge": None,
            "border": None,
            "cutout": "#0D1117",
            "text": palette["text_primary"],
            "muted": accent,
        }
    if style == "tinted":
        bg = _blend_hex("#10131A", accent, 0.16)
        badge = _blend_hex("#10131A", accent, 0.25)
        border = _blend_hex("#1D2432", accent, 0.28)
        return {
            "bg": bg,
            "badge": badge,
            "border": border,
            "cutout": badge,
            "text": palette["text_primary"],
            "muted": _blend_hex("#94A3B8", accent, 0.45),
        }
    return {
        "bg": palette["bg_slate"],
        "badge": palette["bg_surface"],
        "border": palette["border"],
        "cutout": palette["bg_surface"],
        "text": palette["text_primary"],
        "muted": palette["text_muted"],
    }


def render_banner(app: dict[str, Any], palette: dict[str, str], style: str) -> tuple[Image.Image, str]:
    """Render a crisp 640x360 (16:9) banner via 2x supersampling.

    In 'transparent' mode (default), renders a clean floating glyph with NO dark
    box, NO border, and NO baked-in text so it looks sharp on both Home screens
    and frosted-glass All Apps drawers (zero double text).
    """
    W, H = 640, 360
    SS = 2
    w, h = W * SS, H * SS
    accent = app["color"]
    c = _colors_for_style(style, palette, accent)

    img = Image.new("RGBA", (w, h), (0, 0, 0, 0) if c["bg"] is None else (*_hex_rgb(c["bg"]), 255))
    draw = ImageDraw.Draw(img)

    if style == "transparent":
        # Big crisp centered glyph (no box, no border, no duplicate label text)
        g_size = 248 * SS
        gx = (w - g_size) / 2
        gy = (h - g_size) / 2
        draw_glyph_pil(
            draw,
            app["glyph"],
            gx,
            gy,
            g_size,
            accent=accent,
            light=palette["text_primary"],
            cutout="#0F141D",
        )
        svg_glyph = glyph_to_svg(
            app["glyph"],
            (W - 248) / 2,
            (H - 248) / 2,
            248,
            accent=accent,
            light=palette["text_primary"],
            cutout="#0F141D",
        )
        svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">\n  {svg_glyph}\n</svg>\n'
    else:
        bar_w = int(w * 0.18)
        draw.rounded_rectangle(
            [(w - bar_w) // 2, 0, (w + bar_w) // 2, 5 * SS],
            radius=2.5 * SS,
            fill=(*_hex_rgb(accent), 220),
        )
        draw.rounded_rectangle(
            [18 * SS, 18 * SS, w - 18 * SS, h - 18 * SS],
            radius=22 * SS,
            outline=(*_hex_rgb(c["border"]), 140),
            width=2 * SS,
        )
        glyph_box = 132 * SS
        glyph_x = (w - glyph_box) / 2
        glyph_y = 58 * SS
        pad = 16 * SS
        draw.rounded_rectangle(
            [glyph_x - pad, glyph_y - pad, glyph_x + glyph_box + pad, glyph_y + glyph_box + pad],
            radius=28 * SS,
            fill=(*_hex_rgb(c["badge"]), 255),
            outline=(*_hex_rgb(accent), 65),
            width=2 * SS,
        )
        glyph_inner = 114 * SS
        gx_in = (w - glyph_inner) / 2
        gy_in = glyph_y + (glyph_box - glyph_inner) / 2
        draw_glyph_pil(draw, app["glyph"], gx_in, gy_in, glyph_inner, accent=accent, light=palette["text_primary"], cutout=c["cutout"])
        title_font = _load_font(FONT_BOLD_CANDIDATES, 42 * SS)
        title = app["name"]
        bbox = draw.textbbox((0, 0), title, font=title_font)
        draw.text(((w - (bbox[2] - bbox[0])) / 2, 232 * SS), title, font=title_font, fill=(*_hex_rgb(c["text"]), 255))
        tag_font = _load_font(FONT_REG_CANDIDATES, 15 * SS)
        tag = "  ".join(list(app["tag"].upper())) if len(app["tag"]) <= 12 else app["tag"].upper()
        tbbox = draw.textbbox((0, 0), tag, font=tag_font)
        draw.text(((w - (tbbox[2] - tbbox[0])) / 2, 288 * SS), tag, font=tag_font, fill=(*_hex_rgb(c["muted"]), 215))

        svg_glyph = glyph_to_svg(app["glyph"], 263, 67, 114, accent=accent, light=palette["text_primary"], cutout=c["cutout"])
        svg = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">
  <rect width="{W}" height="{H}" fill="{c['bg']}"/>
  <rect x="18" y="18" width="{W - 36}" height="{H - 36}" rx="22" fill="none" stroke="{c['border']}" stroke-opacity="0.55" stroke-width="1.5"/>
  <rect x="{(W - 115) // 2}" y="0" width="115" height="5" rx="2.5" fill="{accent}"/>
  <rect x="238" y="42" width="164" height="164" rx="28" fill="{c['badge']}" stroke="{accent}" stroke-opacity="0.28" stroke-width="1.5"/>
  {svg_glyph}
  <text x="{W // 2}" y="268" text-anchor="middle" font-family="Liberation Sans, DejaVu Sans, sans-serif" font-weight="700" font-size="42" fill="{c['text']}">{html.escape(title)}</text>
  <text x="{W // 2}" y="302" text-anchor="middle" font-family="Liberation Sans, DejaVu Sans, sans-serif" font-size="15" letter-spacing="3.5" fill="{c['muted']}">{html.escape(app['tag'].upper())}</text>
</svg>
"""

    return img.resize((W, H), Image.Resampling.LANCZOS), svg


def render_square(app: dict[str, Any], palette: dict[str, str], style: str) -> tuple[Image.Image, str]:
    """Render a crisp 512x512 (1:1) transparent square icon via 2x supersampling."""
    S = 512
    SS = 2
    s = S * SS
    accent = app["color"]
    c = _colors_for_style(style, palette, accent)

    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)

    if style == "transparent":
        g_size = 400 * SS
        gx = (s - g_size) / 2
        gy = (s - g_size) / 2
        draw_glyph_pil(draw, app["glyph"], gx, gy, g_size, accent=accent, light=palette["text_primary"], cutout="#0F141D")
        svg_glyph = glyph_to_svg(app["glyph"], 56, 56, 400, accent=accent, light=palette["text_primary"], cutout="#0F141D")
        svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {S} {S}" width="{S}" height="{S}">\n  {svg_glyph}\n</svg>\n'
    else:
        margin = 16 * SS
        draw.rounded_rectangle(
            [margin, margin, s - margin, s - margin],
            radius=96 * SS,
            fill=(*_hex_rgb(c["bg"]), 255),
            outline=(*_hex_rgb(c["border"]), 175),
            width=3 * SS,
        )
        dot_r = 7 * SS
        draw.ellipse([s // 2 - dot_r, 56 * SS - dot_r, s // 2 + dot_r, 56 * SS + dot_r], fill=(*_hex_rgb(accent), 220))
        pad = 96 * SS
        draw.rounded_rectangle(
            [pad, pad + 8 * SS, s - pad, s - pad + 8 * SS],
            radius=64 * SS,
            fill=(*_hex_rgb(c["badge"]), 255),
            outline=(*_hex_rgb(accent), 65),
            width=int(round(2.5 * SS)),
        )
        g_size = 248 * SS
        gx = (s - g_size) / 2
        gy = (s - g_size) / 2 + 8 * SS
        draw_glyph_pil(draw, app["glyph"], gx, gy, g_size, accent=accent, light=palette["text_primary"], cutout=c["cutout"])
        svg_glyph = glyph_to_svg(app["glyph"], 132, 140, 248, accent=accent, light=palette["text_primary"], cutout=c["cutout"])
        svg = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {S} {S}" width="{S}" height="{S}">
  <rect x="16" y="16" width="{S - 32}" height="{S - 32}" rx="96" fill="{c['bg']}" stroke="{c['border']}" stroke-width="2.5"/>
  <circle cx="256" cy="56" r="7" fill="{accent}"/>
  <rect x="96" y="104" width="320" height="320" rx="64" fill="{c['badge']}" stroke="{accent}" stroke-opacity="0.26" stroke-width="2"/>
  {svg_glyph}
</svg>
"""

    return img.resize((S, S), Image.Resampling.LANCZOS), svg


def render_branding(accent: str = "#38BDF8") -> None:
    """Generate launcher icons and Android TV Leanback banners for both Manager & Pack APKs."""
    app_res = ROOT / "app" / "src" / "main" / "res"
    pack_res = ROOT / "pack" / "src" / "main" / "res"
    targets = [app_res, pack_res]

    W, H, SS = 640, 360, 2
    w, h = W * SS, H * SS
    banner = Image.new("RGBA", (w, h), (*_hex_rgb("#0F141D"), 255))
    d = ImageDraw.Draw(banner)
    d.rounded_rectangle([24 * SS, 24 * SS, w - 24 * SS, h - 24 * SS], radius=24 * SS, outline=(*_hex_rgb("#263044"), 180), width=2 * SS)
    tiles = [(78, 108, "#38BDF8"), (146, 108, "#818CF8"), (78, 176, "#2DD4BF"), (146, 176, "#F43F5E")]
    for tx, ty, col in tiles:
        d.rounded_rectangle([tx * SS, ty * SS, (tx + 54) * SS, (ty + 54) * SS], radius=13 * SS, fill=(*_hex_rgb(col), 235))
    f_title = _load_font(FONT_BOLD_CANDIDATES, 54 * SS)
    f_sub = _load_font(FONT_REG_CANDIDATES, 22 * SS)
    d.text((238 * SS, 114 * SS), "Slate TV", font=f_title, fill=(*_hex_rgb("#F8FAFC"), 255))
    d.text((240 * SS, 186 * SS), "MINIMAL ICON PACK", font=f_sub, fill=(*_hex_rgb("#94A3B8"), 255))
    d.rounded_rectangle([240 * SS, 228 * SS, 342 * SS, 234 * SS], radius=3 * SS, fill=(*_hex_rgb(accent), 255))

    for res_root in targets:
        for folder, (tw, th) in [
            ("drawable-xhdpi", (320, 180)),
            ("drawable-xxhdpi", (480, 270)),
            ("drawable-xxxhdpi", (640, 360)),
        ]:
            out_dir = res_root / folder
            out_dir.mkdir(parents=True, exist_ok=True)
            banner.resize((tw, th), Image.Resampling.LANCZOS).save(out_dir / "tv_banner.png", "PNG", optimize=True)

    S, SS = 432, 2
    s = S * SS
    fg = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    fd = ImageDraw.Draw(fg)
    sq, gap = 84 * SS, 20 * SS
    ox = (s - (sq * 2 + gap)) // 2
    oy = ox
    for i, j, col in [(0, 0, "#38BDF8"), (1, 0, "#818CF8"), (0, 1, "#2DD4BF"), (1, 1, "#F43F5E")]:
        x, y = ox + i * (sq + gap), oy + j * (sq + gap)
        fd.rounded_rectangle([x, y, x + sq, y + sq], radius=22 * SS, fill=(*_hex_rgb(col), 255))
    fg_img = fg.resize((432, 432), Image.Resampling.LANCZOS)

    full = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    ImageDraw.Draw(full).rounded_rectangle([0, 0, s, s], radius=96 * SS, fill=(*_hex_rgb("#0F141D"), 255))
    full.alpha_composite(fg)
    adaptive_xml = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/brand_bg"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
</adaptive-icon>
"""
    for res_root in targets:
        (res_root / "drawable-nodpi").mkdir(parents=True, exist_ok=True)
        fg_img.save(res_root / "drawable-nodpi" / "ic_launcher_foreground.png", "PNG", optimize=True)
        for folder, px in [("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96), ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]:
            out_dir = res_root / folder
            out_dir.mkdir(parents=True, exist_ok=True)
            resized = full.resize((px, px), Image.Resampling.LANCZOS)
            resized.save(out_dir / "ic_launcher.png", "PNG", optimize=True)
            resized.save(out_dir / "ic_launcher_round.png", "PNG", optimize=True)
        anydpi = res_root / "mipmap-anydpi-v26"
        anydpi.mkdir(parents=True, exist_ok=True)
        (anydpi / "ic_launcher.xml").write_text(adaptive_xml, encoding="utf-8")
        (anydpi / "ic_launcher_round.xml").write_text(adaptive_xml, encoding="utf-8")


def write_launcher_xmls(catalog: dict[str, Any]) -> None:
    pack_dir = ROOT / "pack" / "src" / "main"
    res_xml = pack_dir / "res" / "xml"
    res_values = pack_dir / "res" / "values"
    assets_dir = pack_dir / "assets"
    res_xml.mkdir(parents=True, exist_ok=True)
    res_values.mkdir(parents=True, exist_ok=True)
    assets_dir.mkdir(parents=True, exist_ok=True)

    apps = catalog["apps"]
    categories = catalog["categories"]
    cat_by_id = {c["id"]: c["label"] for c in categories}
    pack_name = catalog["pack_name"]

    # 1. Standard appfilter.xml -> defaults to 16:9 Banners (<drawable>.png)
    def build_appfilter(suffix: str, title: str) -> str:
        lines = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>", f"    <!-- {html.escape(title)} -->"]
        for app in apps:
            lines.append(f'    <!-- {html.escape(app["name"])} -->')
            for comp in app["components"]:
                lines.append(f'    <item component="ComponentInfo{{{html.escape(comp)}}}" drawable="{html.escape(app["drawable"] + suffix)}" />')
        lines.append("</resources>")
        return "\n".join(lines) + "\n"

    banners_filter = build_appfilter("", f"{pack_name} — 16:9 Banners (default)")
    icons_filter = build_appfilter("_icon", f"{pack_name} — 1:1 Square Icons")

    (res_xml / "appfilter.xml").write_text(banners_filter, encoding="utf-8")
    (assets_dir / "appfilter.xml").write_text(banners_filter, encoding="utf-8")
    (res_xml / "appfilter_banners.xml").write_text(banners_filter, encoding="utf-8")
    (res_xml / "appfilter_icons.xml").write_text(icons_filter, encoding="utf-8")

    # 2. Combined dual-format tv_iconpack.xml (for smart launchers reading both simultaneously)
    dual = ['<?xml version="1.0" encoding="utf-8"?>', f'<tv-iconpack version="1" name="{html.escape(pack_name)}" defaultFormat="banner">']
    for app in apps:
        for comp in app["components"]:
            dual.append(
                f'    <item component="ComponentInfo{{{html.escape(comp)}}}" '
                f'banner="{html.escape(app["drawable"])}" icon="{html.escape(app["drawable"] + "_icon")}" />'
            )
    dual.append("</tv-iconpack>")
    (res_xml / "tv_iconpack.xml").write_text("\n".join(dual) + "\n", encoding="utf-8")

    # 3. drawable.xml lists BOTH banners and square icons for manual pickers
    dlines = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>", "    <version>3</version>"]
    for cat in categories:
        dlines.append(f'    <category title="{html.escape(cat["label"])} (Banners)" />')
        for app in apps:
            if app["category"] == cat["id"]:
                dlines.append(f'    <item drawable="{html.escape(app["drawable"])}" />')
    for cat in categories:
        dlines.append(f'    <category title="{html.escape(cat["label"])} (Icons)" />')
        for app in apps:
            if app["category"] == cat["id"]:
                dlines.append(f'    <item drawable="{html.escape(app["drawable"] + "_icon")}" />')
    dlines.append("</resources>")
    (res_xml / "drawable.xml").write_text("\n".join(dlines) + "\n", encoding="utf-8")

    # 4. theme_resources.xml
    tlines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        '<Theme version="3">',
        f'    <Label value="{html.escape(pack_name)}" />',
        '    <Wallpaper image="tv_banner" />',
        '    <ThemePreview image="tv_banner" />',
    ]
    for app in apps:
        for comp in app["components"]:
            tlines.append(f'    <AppIcon name="{html.escape(comp)}" image="{html.escape(app["drawable"])}" />')
    tlines.append("</Theme>")
    (res_xml / "theme_resources.xml").write_text("\n".join(tlines) + "\n", encoding="utf-8")

    # 5. res/values/icon_pack.xml
    vlines = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>", '    <string-array name="icon_pack" translatable="false">']
    for app in apps:
        vlines.append(f'        <item>{html.escape(app["drawable"])}</item>')
        vlines.append(f'        <item>{html.escape(app["drawable"] + "_icon")}</item>')
    vlines.append("    </string-array>")
    vlines.append('    <string-array name="theme_categories" translatable="false">')
    for cat in categories:
        vlines.append(f'        <item>{html.escape(cat["label"])}</item>')
    vlines.append("    </string-array>")
    vlines.append("</resources>")
    (res_values / "icon_pack.xml").write_text("\n".join(vlines) + "\n", encoding="utf-8")

    # 6. Runtime catalog JSON for companion app UI & ContentProvider
    runtime = {
        "pack_name": pack_name,
        "version": catalog["version"],
        "default_format": "banner",
        "categories": categories,
        "apps": [
            {
                "name": app["name"],
                "drawable": app["drawable"],
                "icon_drawable": app["drawable"] + "_icon",
                "category": app["category"],
                "category_label": cat_by_id[app["category"]],
                "color": app["color"],
                "tag": app["tag"],
                "components": app["components"],
            }
            for app in apps
        ],
    }
    (assets_dir / "catalog_runtime.json").write_text(json.dumps(runtime, indent=2) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate unified Slate TV Icon Pack (v3.0.0) assets.")
    parser.add_argument("--style", choices=["transparent", "slate", "tinted"], default="transparent")
    args = parser.parse_args()

    catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    palette = catalog["palette"]
    apps = catalog["apps"]

    render_branding()

    drw_dir = ROOT / "pack" / "src" / "main" / "res" / "drawable-nodpi"
    b_svg = ROOT / "assets" / "svg" / "banners"
    i_svg = ROOT / "assets" / "svg" / "square"
    drw_dir.mkdir(parents=True, exist_ok=True)
    b_svg.mkdir(parents=True, exist_ok=True)
    i_svg.mkdir(parents=True, exist_ok=True)

    for app in apps:
        b_img, b_svg_txt = render_banner(app, palette, args.style)
        b_img.save(drw_dir / f'{app["drawable"]}.png', "PNG", optimize=True)
        (b_svg / f'{app["drawable"]}.svg').write_text(b_svg_txt, encoding="utf-8")

        s_img, s_svg_txt = render_square(app, palette, args.style)
        s_img.save(drw_dir / f'{app["drawable"]}_icon.png', "PNG", optimize=True)
        (i_svg / f'{app["drawable"]}.svg').write_text(s_svg_txt, encoding="utf-8")

    write_launcher_xmls(catalog)
    print(f"Generated {len(apps)} banners (640x360) + {len(apps)} icons (512x512) [style={args.style}] -> {drw_dir}")


if __name__ == "__main__":
    main()
