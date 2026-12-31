"""Minimal flat-modern geometric glyph renderer.

Each glyph is defined as a list of simple vector primitives on a 100x100 grid,
so the exact same geometry renders both crisp supersampled PNGs (via Pillow)
and clean standalone SVGs.
"""

from __future__ import annotations

import math
from typing import Any

from PIL import ImageDraw


def _hex_to_rgb(h: str) -> tuple[int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def _hex_to_rgba(h: str, a: int = 255) -> tuple[int, int, int, int]:
    r, g, b = _hex_to_rgb(h)
    return (r, g, b, a)


def _rounded_rect_pts(x0: float, y0: float, x1: float, y1: float, r: float):
    return (x0, y0, x1, y1, r)


def get_glyph_ops(name: str) -> list[dict[str, Any]]:
    """Return vector primitives for a named glyph on a 100x100 canvas.

    Primitive types:
      - circle: cx, cy, r, fill|stroke, sw
      - rect: x, y, w, h, rx, fill|stroke, sw
      - poly: pts [(x,y),...], fill|stroke, sw, closed
      - line: x1, y1, x2, y2, sw, color_role
      - arc: cx, cy, r, start, end, sw, color_role (angles in degrees, 0=3 o'clock clockwise)
      - path_thick_curve: pts, sw, color_role
    Color roles:
      - 'accent' (app accent color)
      - 'light' (soft white / #F1F5F9)
      - 'accent_soft' (accent at 30% alpha)
      - 'cutout' (matches badge bg to punch crisp negative space)
    """
    ops: dict[str, list[dict[str, Any]]] = {
        "play_rounded": [
            {"t": "rect", "x": 14, "y": 24, "w": 72, "h": 52, "rx": 14, "stroke": "accent", "sw": 7},
            {"t": "poly", "pts": [(43, 38), (64, 50), (43, 62)], "fill": "accent"},
        ],
        "monogram_n": [
            {"t": "rect", "x": 27, "y": 18, "w": 12, "h": 64, "rx": 3, "fill": "accent_soft"},
            {"t": "rect", "x": 61, "y": 18, "w": 12, "h": 64, "rx": 3, "fill": "accent_soft"},
            {"t": "poly", "pts": [(27, 18), (39, 18), (73, 82), (61, 82)], "fill": "accent"},
        ],
        "smile_play": [
            {"t": "poly", "pts": [(40, 20), (65, 35), (40, 50)], "fill": "accent"},
            {"t": "arc", "cx": 50, "cy": 42, "r": 32, "start": 38, "end": 144, "sw": 7, "stroke": "accent"},
            {"t": "poly", "pts": [(71, 56), (81, 54), (79, 65)], "fill": "accent"},
        ],
        "arc_plus": [
            {"t": "arc", "cx": 46, "cy": 58, "r": 29, "start": 200, "end": 345, "sw": 6.5, "stroke": "accent"},
            {"t": "line", "x1": 65, "y1": 55, "x2": 85, "y2": 55, "sw": 7, "stroke": "light"},
            {"t": "line", "x1": 75, "y1": 45, "x2": 75, "y2": 65, "sw": 7, "stroke": "light"},
            {"t": "circle", "cx": 37, "cy": 57, "r": 14, "stroke": "accent", "sw": 6.5},
        ],
        "cinema_circle": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 32, "stroke": "accent", "sw": 7},
            {"t": "circle", "cx": 50, "cy": 50, "r": 14, "stroke": "light", "sw": 6},
            {"t": "circle", "cx": 50, "cy": 50, "r": 5, "fill": "accent"},
        ],
        "tv_minimal": [
            {"t": "rect", "x": 16, "y": 24, "w": 68, "h": 46, "rx": 10, "stroke": "accent", "sw": 6.5},
            {"t": "line", "x1": 35, "y1": 80, "x2": 65, "y2": 80, "sw": 6.5, "stroke": "accent"},
            {"t": "poly", "pts": [(45, 38), (60, 47), (45, 56)], "fill": "light"},
        ],
        "monogram_h": [
            {"t": "line", "x1": 28, "y1": 22, "x2": 28, "y2": 78, "sw": 11, "stroke": "accent"},
            {"t": "line", "x1": 72, "y1": 46, "x2": 72, "y2": 78, "sw": 11, "stroke": "accent"},
            {"t": "arc", "cx": 50, "cy": 50, "r": 22, "start": 180, "end": 360, "sw": 11, "stroke": "accent"},
        ],
        "dot_fan": [
            {"t": "circle", "cx": 26, "cy": 38, "r": 7.5, "fill": "accent"},
            {"t": "circle", "cx": 42, "cy": 24, "r": 7.5, "fill": "light"},
            {"t": "circle", "cx": 60, "cy": 24, "r": 7.5, "fill": "accent"},
            {"t": "circle", "cx": 74, "cy": 38, "r": 7.5, "fill": "light"},
            {"t": "circle", "cx": 50, "cy": 58, "r": 16, "stroke": "accent", "sw": 6.5},
            {"t": "circle", "cx": 50, "cy": 58, "r": 5, "fill": "accent"},
        ],
        "peak_stars": [
            {"t": "poly", "pts": [(22, 72), (50, 28), (78, 72)], "stroke": "accent", "sw": 6.5, "closed": True},
            {"t": "arc", "cx": 50, "cy": 54, "r": 34, "start": 195, "end": 345, "sw": 4.5, "stroke": "light"},
            {"t": "circle", "cx": 50, "cy": 58, "r": 4.5, "fill": "accent"},
        ],
        "orbit_ring": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 31, "stroke": "accent", "sw": 7},
            {"t": "circle", "cx": 56, "cy": 54, "r": 13, "fill": "accent"},
            {"t": "circle", "cx": 64, "cy": 46, "r": 5, "fill": "cutout"},
        ],
        "chat_bubble": [
            {"t": "poly", "pts": [(20, 20), (80, 20), (80, 62), (56, 62), (40, 78), (40, 62), (20, 62)], "stroke": "accent", "sw": 6.5, "closed": True},
            {"t": "line", "x1": 42, "y1": 34, "x2": 42, "y2": 49, "sw": 7, "stroke": "light"},
            {"t": "line", "x1": 58, "y1": 34, "x2": 58, "y2": 49, "sw": 7, "stroke": "light"},
        ],
        "double_pill": [
            {"t": "rect", "x": 16, "y": 32, "w": 32, "h": 36, "rx": 16, "stroke": "accent", "sw": 7},
            {"t": "rect", "x": 52, "y": 24, "w": 32, "h": 52, "rx": 16, "fill": "accent_soft", "stroke": "accent", "sw": 7},
        ],
        "chevron_play": [
            {"t": "poly", "pts": [(30, 20), (49, 20), (74, 50), (49, 80), (30, 80), (55, 50)], "fill": "accent"},
        ],
        "prism_nested": [
            {"t": "poly", "pts": [(50, 18), (82, 74), (18, 74)], "stroke": "accent", "sw": 6.5, "closed": True},
            {"t": "poly", "pts": [(50, 42), (65, 67), (35, 67)], "fill": "accent"},
        ],
        "diamond_play": [
            {"t": "poly", "pts": [(50, 14), (86, 50), (50, 86), (14, 50)], "stroke": "accent", "sw": 6.5, "closed": True},
            {"t": "poly", "pts": [(43, 36), (65, 50), (43, 64)], "fill": "accent"},
        ],
        "diamond_split": [
            {"t": "poly", "pts": [(50, 15), (85, 50), (50, 85), (15, 50)], "stroke": "accent", "sw": 6.5, "closed": True},
            {"t": "line", "x1": 34, "y1": 34, "x2": 66, "y2": 66, "sw": 6.5, "stroke": "light"},
            {"t": "line", "x1": 66, "y1": 34, "x2": 34, "y2": 66, "sw": 6.5, "stroke": "accent"},
        ],
        "cone_stripes": [
            {"t": "poly", "pts": [(50, 16), (78, 78), (22, 78)], "stroke": "accent", "sw": 6.5, "closed": True},
            {"t": "line", "x1": 35, "y1": 49, "x2": 65, "y2": 49, "sw": 6.5, "stroke": "light"},
            {"t": "line", "x1": 28, "y1": 65, "x2": 72, "y2": 65, "sw": 6.5, "stroke": "light"},
        ],
        "diamond_frame": [
            {"t": "poly", "pts": [(50, 14), (84, 50), (50, 86), (16, 50)], "stroke": "accent", "sw": 7, "closed": True},
            {"t": "rect", "x": 38, "y": 38, "w": 24, "h": 24, "rx": 5, "fill": "accent_soft", "stroke": "light", "sw": 5.5},
        ],
        "play_ring": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 32, "stroke": "accent", "sw": 6.5},
            {"t": "poly", "pts": [(42, 35), (66, 50), (42, 65)], "fill": "light"},
        ],
        "film_frame": [
            {"t": "rect", "x": 16, "y": 24, "w": 68, "h": 52, "rx": 10, "stroke": "accent", "sw": 6.5},
            {"t": "line", "x1": 31, "y1": 24, "x2": 31, "y2": 76, "sw": 5, "stroke": "accent"},
            {"t": "line", "x1": 69, "y1": 24, "x2": 69, "y2": 76, "sw": 5, "stroke": "accent"},
            {"t": "poly", "pts": [(45, 40), (60, 50), (45, 60)], "fill": "light"},
        ],
        "antenna_grid": [
            {"t": "rect", "x": 16, "y": 28, "w": 68, "h": 46, "rx": 10, "stroke": "accent", "sw": 6.5},
            {"t": "line", "x1": 30, "y1": 43, "x2": 70, "y2": 43, "sw": 5.5, "stroke": "light"},
            {"t": "line", "x1": 30, "y1": 57, "x2": 56, "y2": 57, "sw": 5.5, "stroke": "accent"},
            {"t": "circle", "cx": 68, "cy": 57, "r": 4, "fill": "light"},
        ],
        "minimal_triangle": [
            {"t": "poly", "pts": [(32, 20), (78, 50), (32, 80)], "stroke": "accent", "sw": 7, "closed": True},
            {"t": "circle", "cx": 46, "cy": 50, "r": 5, "fill": "light"},
        ],
        "gear_minimal": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 21, "stroke": "accent", "sw": 7},
            {"t": "circle", "cx": 50, "cy": 50, "r": 7, "fill": "light"},
            *[
                {
                    "t": "line",
                    "x1": 50 + 22 * math.cos(math.radians(a)),
                    "y1": 50 + 22 * math.sin(math.radians(a)),
                    "x2": 50 + 34 * math.cos(math.radians(a)),
                    "y2": 50 + 34 * math.sin(math.radians(a)),
                    "sw": 7.5,
                    "stroke": "accent",
                }
                for a in range(0, 360, 45)
            ],
        ],
        "store_prism": [
            {"t": "poly", "pts": [(26, 20), (80, 50), (26, 80)], "stroke": "accent", "sw": 6.5, "closed": True},
            {"t": "line", "x1": 28, "y1": 22, "x2": 60, "y2": 60, "sw": 5, "stroke": "light"},
            {"t": "line", "x1": 28, "y1": 78, "x2": 60, "y2": 40, "sw": 5, "stroke": "light"},
        ],
        "folder_tab": [
            {"t": "poly", "pts": [(16, 30), (40, 30), (48, 38), (84, 38), (84, 76), (16, 76)], "stroke": "accent", "sw": 6.5, "closed": True},
            {"t": "line", "x1": 28, "y1": 56, "x2": 72, "y2": 56, "sw": 5.5, "stroke": "light"},
        ],
        "globe_wire": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 31, "stroke": "accent", "sw": 6.5},
            {"t": "line", "x1": 19, "y1": 50, "x2": 81, "y2": 50, "sw": 5.5, "stroke": "accent"},
            {"t": "rect", "x": 36, "y": 19, "w": 28, "h": 62, "rx": 14, "stroke": "light", "sw": 5},
        ],
        "cast_wave": [
            {"t": "rect", "x": 18, "y": 24, "w": 64, "h": 52, "rx": 10, "stroke": "accent", "sw": 6.5},
            {"t": "arc", "cx": 24, "cy": 70, "r": 18, "start": 270, "end": 360, "sw": 6, "stroke": "light"},
            {"t": "arc", "cx": 24, "cy": 70, "r": 31, "start": 270, "end": 360, "sw": 6, "stroke": "accent"},
            {"t": "circle", "cx": 24, "cy": 70, "r": 4.5, "fill": "light"},
        ],
        "arrow_down_box": [
            {"t": "line", "x1": 50, "y1": 20, "x2": 50, "y2": 62, "sw": 7.5, "stroke": "accent"},
            {"t": "poly", "pts": [(32, 46), (50, 64), (68, 46)], "stroke": "accent", "sw": 7.5, "closed": False},
            {"t": "line", "x1": 24, "y1": 78, "x2": 76, "y2": 78, "sw": 7.5, "stroke": "light"},
        ],
        "swap_arrows": [
            {"t": "line", "x1": 22, "y1": 36, "x2": 76, "y2": 36, "sw": 7, "stroke": "accent"},
            {"t": "poly", "pts": [(64, 24), (78, 36), (64, 48)], "stroke": "accent", "sw": 7, "closed": False},
            {"t": "line", "x1": 78, "y1": 64, "x2": 24, "y2": 64, "sw": 7, "stroke": "light"},
            {"t": "poly", "pts": [(36, 52), (22, 64), (36, 76)], "stroke": "light", "sw": 7, "closed": False},
        ],
        "radar_rings": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 32, "stroke": "accent", "sw": 5.5},
            {"t": "circle", "cx": 50, "cy": 50, "r": 19, "stroke": "light", "sw": 5.5},
            {"t": "circle", "cx": 50, "cy": 50, "r": 6.5, "fill": "accent"},
        ],
        "dot_grid": [
            {"t": "circle", "cx": 26, "cy": 26, "r": 7.5, "fill": "accent"},
            {"t": "circle", "cx": 50, "cy": 26, "r": 7.5, "fill": "accent"},
            {"t": "circle", "cx": 74, "cy": 26, "r": 7.5, "fill": "accent"},
            {"t": "circle", "cx": 26, "cy": 50, "r": 7.5, "fill": "accent_soft"},
            {"t": "circle", "cx": 50, "cy": 50, "r": 7.5, "fill": "light"},
            {"t": "circle", "cx": 74, "cy": 50, "r": 7.5, "fill": "accent_soft"},
            {"t": "circle", "cx": 26, "cy": 74, "r": 7.5, "fill": "accent_soft"},
            {"t": "circle", "cx": 50, "cy": 74, "r": 7.5, "fill": "light"},
            {"t": "circle", "cx": 74, "cy": 74, "r": 7.5, "fill": "accent_soft"},
        ],
        "horizon_sun": [
            {"t": "arc", "cx": 50, "cy": 58, "r": 22, "start": 180, "end": 360, "sw": 6.5, "stroke": "accent"},
            {"t": "line", "x1": 18, "y1": 58, "x2": 82, "y2": 58, "sw": 6.5, "stroke": "light"},
            {"t": "line", "x1": 28, "y1": 71, "x2": 72, "y2": 71, "sw": 5.5, "stroke": "accent"},
            {"t": "line", "x1": 40, "y1": 82, "x2": 60, "y2": 82, "sw": 4.5, "stroke": "accent_soft"},
        ],
        "signal_tv": [
            {"t": "line", "x1": 36, "y1": 18, "x2": 50, "y2": 32, "sw": 6, "stroke": "light"},
            {"t": "line", "x1": 64, "y1": 18, "x2": 50, "y2": 32, "sw": 6, "stroke": "light"},
            {"t": "rect", "x": 18, "y": 32, "w": 64, "h": 48, "rx": 10, "stroke": "accent", "sw": 6.5},
            {"t": "circle", "cx": 36, "cy": 56, "r": 5, "fill": "light"},
            {"t": "line", "x1": 49, "y1": 56, "x2": 68, "y2": 56, "sw": 6, "stroke": "accent"},
        ],
        "sound_arcs": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 33, "stroke": "accent", "sw": 6.5},
            {"t": "arc", "cx": 50, "cy": 72, "r": 33, "start": 232, "end": 308, "sw": 6, "stroke": "light"},
            {"t": "arc", "cx": 50, "cy": 72, "r": 22, "start": 234, "end": 306, "sw": 5.5, "stroke": "accent"},
            {"t": "arc", "cx": 50, "cy": 72, "r": 11.5, "start": 236, "end": 304, "sw": 5, "stroke": "light"},
        ],
        "disc_play": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 32, "stroke": "accent", "sw": 6.5},
            {"t": "circle", "cx": 50, "cy": 50, "r": 20, "stroke": "light", "sw": 4},
            {"t": "poly", "pts": [(45, 41), (61, 50), (45, 59)], "fill": "accent"},
        ],
        "diamond_cluster": [
            {"t": "poly", "pts": [(26, 30), (36, 40), (26, 50), (16, 40)], "fill": "accent"},
            {"t": "poly", "pts": [(50, 30), (60, 40), (50, 50), (40, 40)], "fill": "light"},
            {"t": "poly", "pts": [(74, 30), (84, 40), (74, 50), (64, 40)], "fill": "accent"},
            {"t": "poly", "pts": [(50, 54), (60, 64), (50, 74), (40, 64)], "fill": "accent"},
        ],
        "music_beam": [
            {"t": "line", "x1": 38, "y1": 28, "x2": 38, "y2": 68, "sw": 6.5, "stroke": "accent"},
            {"t": "line", "x1": 68, "y1": 22, "x2": 68, "y2": 62, "sw": 6.5, "stroke": "accent"},
            {"t": "line", "x1": 38, "y1": 28, "x2": 68, "y2": 22, "sw": 8, "stroke": "light"},
            {"t": "circle", "cx": 30, "cy": 70, "r": 9.5, "fill": "accent"},
            {"t": "circle", "cx": 60, "cy": 64, "r": 9.5, "fill": "accent"},
        ],
        "equalizer_cloud": [
            {"t": "line", "x1": 22, "y1": 52, "x2": 22, "y2": 68, "sw": 6.5, "stroke": "accent"},
            {"t": "line", "x1": 35, "y1": 40, "x2": 35, "y2": 68, "sw": 6.5, "stroke": "accent"},
            {"t": "line", "x1": 48, "y1": 30, "x2": 48, "y2": 68, "sw": 6.5, "stroke": "light"},
            {"t": "line", "x1": 61, "y1": 36, "x2": 61, "y2": 68, "sw": 6.5, "stroke": "accent"},
            {"t": "line", "x1": 74, "y1": 46, "x2": 74, "y2": 68, "sw": 6.5, "stroke": "light"},
        ],
        "crank_link": [
            {"t": "circle", "cx": 68, "cy": 32, "r": 14, "stroke": "accent", "sw": 6.5},
            {"t": "circle", "cx": 68, "cy": 32, "r": 5, "fill": "light"},
            {"t": "circle", "cx": 28, "cy": 66, "r": 9, "fill": "accent"},
            {"t": "line", "x1": 34, "y1": 60, "x2": 58, "y2": 40, "sw": 8, "stroke": "light"},
        ],
        "gamepad_flat": [
            {"t": "rect", "x": 14, "y": 30, "w": 72, "h": 42, "rx": 18, "stroke": "accent", "sw": 6.5},
            {"t": "line", "x1": 30, "y1": 51, "x2": 44, "y2": 51, "sw": 5.5, "stroke": "light"},
            {"t": "line", "x1": 37, "y1": 44, "x2": 37, "y2": 58, "sw": 5.5, "stroke": "light"},
            {"t": "circle", "cx": 64, "cy": 47, "r": 4.2, "fill": "accent"},
            {"t": "circle", "cx": 72, "cy": 55, "r": 4.2, "fill": "light"},
        ],
        "crescent_glow": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 29, "fill": "accent"},
            {"t": "circle", "cx": 62, "cy": 40, "r": 23, "fill": "cutout"},
            {"t": "circle", "cx": 70, "cy": 30, "r": 4, "fill": "light"},
        ],
        "spiral_eye": [
            {"t": "rect", "x": 16, "y": 28, "w": 68, "h": 44, "rx": 22, "stroke": "accent", "sw": 6.5},
            {"t": "circle", "cx": 50, "cy": 50, "r": 12, "stroke": "light", "sw": 6},
            {"t": "circle", "cx": 50, "cy": 50, "r": 4.5, "fill": "accent"},
        ],
        "dpad_cross": [
            {"t": "rect", "x": 38, "y": 16, "w": 24, "h": 68, "rx": 6, "stroke": "accent", "sw": 6},
            {"t": "rect", "x": 16, "y": 38, "w": 68, "h": 24, "rx": 6, "stroke": "accent", "sw": 6},
            {"t": "circle", "cx": 50, "cy": 50, "r": 6, "fill": "light"},
        ],
        "spark_star": [
            {"t": "poly", "pts": [(50, 14), (59, 41), (86, 50), (59, 59), (50, 86), (41, 59), (14, 50), (41, 41)], "fill": "accent"},
            {"t": "circle", "cx": 50, "cy": 50, "r": 7, "fill": "light"},
        ],
        "layers_diagonal": [
            {"t": "poly", "pts": [(22, 36), (50, 20), (78, 36), (50, 52)], "fill": "accent"},
            {"t": "poly", "pts": [(22, 52), (50, 68), (78, 52)], "stroke": "light", "sw": 6.5, "closed": False},
            {"t": "poly", "pts": [(22, 66), (50, 82), (78, 66)], "stroke": "accent", "sw": 6.5, "closed": False},
        ],
        "monogram_z": [
            {"t": "line", "x1": 24, "y1": 24, "x2": 76, "y2": 24, "sw": 8.5, "stroke": "accent"},
            {"t": "line", "x1": 74, "y1": 25, "x2": 26, "y2": 75, "sw": 8.5, "stroke": "light"},
            {"t": "line", "x1": 24, "y1": 76, "x2": 76, "y2": 76, "sw": 8.5, "stroke": "accent"},
        ],
        "play_circle_bold": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 31, "fill": "accent"},
            {"t": "poly", "pts": [(43, 35), (67, 50), (43, 65)], "fill": "cutout"},
        ],
        "sun_rays": [
            {"t": "circle", "cx": 50, "cy": 50, "r": 16, "fill": "accent"},
            *[
                {
                    "t": "line",
                    "x1": 50 + 25 * math.cos(math.radians(a)),
                    "y1": 50 + 25 * math.sin(math.radians(a)),
                    "x2": 50 + 35 * math.cos(math.radians(a)),
                    "y2": 50 + 35 * math.sin(math.radians(a)),
                    "sw": 6.5,
                    "stroke": "light" if i % 2 else "accent",
                }
                for i, a in enumerate(range(0, 360, 45))
            ],
        ],
        "tv_plus": [
            {"t": "rect", "x": 16, "y": 26, "w": 68, "h": 48, "rx": 12, "stroke": "accent", "sw": 6.5},
            {"t": "line", "x1": 39, "y1": 50, "x2": 61, "y2": 50, "sw": 7, "stroke": "light"},
            {"t": "line", "x1": 50, "y1": 39, "x2": 50, "y2": 61, "sw": 7, "stroke": "light"},
        ],
        "monogram_a": [
            {"t": "poly", "pts": [(24, 76), (50, 22), (76, 76)], "stroke": "accent", "sw": 8, "closed": False},
            {"t": "line", "x1": 35, "y1": 57, "x2": 65, "y2": 57, "sw": 7, "stroke": "light"},
        ],
        "quote_play": [
            {"t": "rect", "x": 18, "y": 24, "w": 64, "h": 52, "rx": 16, "stroke": "accent", "sw": 6.5},
            {"t": "circle", "cx": 40, "cy": 50, "r": 6.5, "fill": "light"},
            {"t": "circle", "cx": 60, "cy": 50, "r": 6.5, "fill": "accent"},
        ],
        "globe_plus": [
            {"t": "circle", "cx": 45, "cy": 50, "r": 27, "stroke": "accent", "sw": 6.5},
            {"t": "line", "x1": 18, "y1": 50, "x2": 72, "y2": 50, "sw": 5, "stroke": "accent_soft"},
            {"t": "line", "x1": 67, "y1": 32, "x2": 87, "y2": 32, "sw": 7, "stroke": "light"},
            {"t": "line", "x1": 77, "y1": 22, "x2": 77, "y2": 42, "sw": 7, "stroke": "light"},
        ],
        "wave_pulse": [
            {"t": "poly", "pts": [(14, 52), (29, 52), (38, 28), (52, 72), (62, 42), (71, 52), (86, 52)], "stroke": "accent", "sw": 7, "closed": False},
        ],
        "window_quad": [
            {"t": "rect", "x": 18, "y": 18, "w": 28, "h": 28, "rx": 5, "fill": "accent"},
            {"t": "rect", "x": 54, "y": 18, "w": 28, "h": 28, "rx": 5, "fill": "light"},
            {"t": "rect", "x": 18, "y": 54, "w": 28, "h": 28, "rx": 5, "fill": "light"},
            {"t": "rect", "x": 54, "y": 54, "w": 28, "h": 28, "rx": 5, "fill": "accent"},
        ],
        "monogram_m": [
            {"t": "poly", "pts": [(18, 76), (18, 24), (50, 58), (82, 24), (82, 76)], "stroke": "accent", "sw": 8.5, "closed": False},
            {"t": "circle", "cx": 50, "cy": 28, "r": 5, "fill": "light"},
        ],
        "bt_rune": [
            {"t": "line", "x1": 48, "y1": 16, "x2": 48, "y2": 84, "sw": 6.5, "stroke": "light"},
            {"t": "poly", "pts": [(28, 34), (70, 66), (48, 84)], "stroke": "accent", "sw": 6.5, "closed": False},
            {"t": "poly", "pts": [(28, 66), (70, 34), (48, 16)], "stroke": "accent", "sw": 6.5, "closed": False},
        ],
        "fast_bolt": [
            {"t": "poly", "pts": [(56, 16), (26, 54), (49, 54), (42, 84), (74, 44), (51, 44)], "fill": "accent"},
        ],
        "race_flag": [
            {"t": "line", "x1": 24, "y1": 18, "x2": 24, "y2": 82, "sw": 6.5, "stroke": "light"},
            {"t": "rect", "x": 30, "y": 20, "w": 24, "h": 18, "rx": 2, "fill": "accent"},
            {"t": "rect", "x": 54, "y": 20, "w": 24, "h": 18, "rx": 2, "fill": "light"},
            {"t": "rect", "x": 30, "y": 38, "w": 24, "h": 18, "rx": 2, "fill": "light"},
            {"t": "rect", "x": 54, "y": 38, "w": 24, "h": 18, "rx": 2, "fill": "accent"},
        ],
    }
    if name not in ops:
        raise KeyError(f"Unknown glyph: {name}")
    return ops[name]


def _resolve_color(role: str, accent: str, light: str, cutout: str, as_svg: bool = False):
    if role == "accent":
        return accent if as_svg else _hex_to_rgba(accent, 255)
    if role == "accent_soft":
        if as_svg:
            r, g, b = _hex_to_rgb(accent)
            return f"rgba({r},{g},{b},0.28)"
        return _hex_to_rgba(accent, 72)
    if role == "light":
        return light if as_svg else _hex_to_rgba(light, 255)
    if role == "cutout":
        return cutout if as_svg else _hex_to_rgba(cutout, 255)
    return accent if as_svg else _hex_to_rgba(accent, 255)


def draw_glyph_pil(
    draw: ImageDraw.ImageDraw,
    glyph_name: str,
    ox: float,
    oy: float,
    size: float,
    accent: str,
    light: str = "#F1F5F9",
    cutout: str = "#141821",
) -> None:
    """Draw a glyph onto a Pillow ImageDraw surface at (ox, oy) with box `size`."""
    s = size / 100.0

    def tx(x: float) -> float:
        return ox + x * s

    def ty(y: float) -> float:
        return oy + y * s

    def tsw(sw: float) -> int:
        return max(1, int(round(sw * s)))

    for op in get_glyph_ops(glyph_name):
        t = op["t"]
        fill = _resolve_color(op["fill"], accent, light, cutout) if "fill" in op else None
        stroke = _resolve_color(op["stroke"], accent, light, cutout) if "stroke" in op else None
        sw = tsw(op.get("sw", 6))

        if t == "circle":
            cx, cy, r = op["cx"], op["cy"], op["r"]
            box = [tx(cx - r), ty(cy - r), tx(cx + r), ty(cy + r)]
            draw.ellipse(box, fill=fill, outline=stroke, width=sw if stroke else 0)

        elif t == "rect":
            x, y, w, h, rx = op["x"], op["y"], op["w"], op["h"], op.get("rx", 0)
            box = [tx(x), ty(y), tx(x + w), ty(y + h)]
            draw.rounded_rectangle(box, radius=rx * s, fill=fill, outline=stroke, width=sw if stroke else 0)

        elif t == "poly":
            pts = [(tx(px), ty(py)) for px, py in op["pts"]]
            if fill is not None:
                draw.polygon(pts, fill=fill)
            if stroke is not None:
                closed = op.get("closed", True)
                path = pts + [pts[0]] if closed else pts
                draw.line(path, fill=stroke, width=sw, joint="curve")
                for px, py in pts:
                    r_cap = sw / 2.0
                    draw.ellipse([px - r_cap, py - r_cap, px + r_cap, py + r_cap], fill=stroke)

        elif t == "line":
            x1, y1, x2, y2 = tx(op["x1"]), ty(op["y1"]), tx(op["x2"]), ty(op["y2"])
            draw.line([(x1, y1), (x2, y2)], fill=stroke, width=sw)
            r_cap = sw / 2.0
            draw.ellipse([x1 - r_cap, y1 - r_cap, x1 + r_cap, y1 + r_cap], fill=stroke)
            draw.ellipse([x2 - r_cap, y2 - r_cap, x2 + r_cap, y2 + r_cap], fill=stroke)

        elif t == "arc":
            cx, cy, r = op["cx"], op["cy"], op["r"]
            start, end = op["start"], op["end"]
            box = [tx(cx - r), ty(cy - r), tx(cx + r), ty(cy + r)]
            draw.arc(box, start=start, end=end, fill=stroke, width=sw)
            # Round end caps positioned at center of stroke
            r_mid = r - op.get("sw", 6) / 2.0
            for ang in (start, end):
                px = tx(cx + r_mid * math.cos(math.radians(ang)))
                py = ty(cy + r_mid * math.sin(math.radians(ang)))
                r_cap = sw / 2.0
                draw.ellipse([px - r_cap, py - r_cap, px + r_cap, py + r_cap], fill=stroke)


def glyph_to_svg(
    glyph_name: str,
    ox: float,
    oy: float,
    size: float,
    accent: str,
    light: str = "#F1F5F9",
    cutout: str = "#141821",
) -> str:
    """Return an SVG <g> element representing the glyph."""
    s = size / 100.0
    lines = [f'<g transform="translate({ox:.2f},{oy:.2f}) scale({s:.4f})">']
    for op in get_glyph_ops(glyph_name):
        t = op["t"]
        fill = _resolve_color(op["fill"], accent, light, cutout, as_svg=True) if "fill" in op else "none"
        stroke = _resolve_color(op["stroke"], accent, light, cutout, as_svg=True) if "stroke" in op else "none"
        sw = op.get("sw", 6)

        if t == "circle":
            lines.append(
                f'  <circle cx="{op["cx"]}" cy="{op["cy"]}" r="{op["r"]}" '
                f'fill="{fill}" stroke="{stroke}" stroke-width="{sw if stroke != "none" else 0}"/>'
            )
        elif t == "rect":
            lines.append(
                f'  <rect x="{op["x"]}" y="{op["y"]}" width="{op["w"]}" height="{op["h"]}" rx="{op.get("rx", 0)}" '
                f'fill="{fill}" stroke="{stroke}" stroke-width="{sw if stroke != "none" else 0}"/>'
            )
        elif t == "poly":
            pts_str = " ".join(f"{px},{py}" for px, py in op["pts"])
            tag = "polygon" if op.get("closed", True) else "polyline"
            lines.append(
                f'  <{tag} points="{pts_str}" fill="{fill}" stroke="{stroke}" '
                f'stroke-width="{sw if stroke != "none" else 0}" stroke-linejoin="round" stroke-linecap="round"/>'
            )
        elif t == "line":
            lines.append(
                f'  <line x1="{op["x1"]}" y1="{op["y1"]}" x2="{op["x2"]}" y2="{op["y2"]}" '
                f'stroke="{stroke}" stroke-width="{sw}" stroke-linecap="round"/>'
            )
        elif t == "arc":
            cx, cy, r = op["cx"], op["cy"], op["r"]
            start, end = op["start"], op["end"]
            r_mid = r - sw / 2.0
            sx = cx + r_mid * math.cos(math.radians(start))
            sy = cy + r_mid * math.sin(math.radians(start))
            ex = cx + r_mid * math.cos(math.radians(end))
            ey = cy + r_mid * math.sin(math.radians(end))
            sweep = (end - start) % 360
            large = 1 if sweep > 180 else 0
            lines.append(
                f'  <path d="M {sx:.2f} {sy:.2f} A {r_mid:.2f} {r_mid:.2f} 0 {large} 1 {ex:.2f} {ey:.2f}" '
                f'fill="none" stroke="{stroke}" stroke-width="{sw}" stroke-linecap="round"/>'
            )
    lines.append("</g>")
    return "\n".join(lines)
