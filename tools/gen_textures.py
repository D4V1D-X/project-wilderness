"""Generates every texture used by Project Wilderness (plus LabPBR _n/_s maps).

Run from the repo root:  python3 tools/gen_textures.py
Outputs to src/main/resources/assets/{wilderness,minecraft}/textures/...
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(__file__))
from texlib import (fnoise, band_noise, worley, norm, ramp, to_img, normal_map, spec_map,
                    downsample_cutout, bleed_rgb, rng)

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets")
WB = os.path.join(ROOT, "wilderness", "textures", "block")
WP = os.path.join(ROOT, "wilderness", "textures", "particle")
WI = os.path.join(ROOT, "wilderness", "textures", "item")
MB = os.path.join(ROOT, "minecraft", "textures", "block")
for d in (WB, WP, WI, MB):
    os.makedirs(d, exist_ok=True)

BARK = 128
END = 64
LEAF = 64
GROUND = 128


def save(img, folder, name):
    img.save(os.path.join(folder, name + ".png"), optimize=True)


def save_pbr(folder, name, albedo, height, smooth, f0=10, por=30, nstrength=4.0, mask=None):
    save(albedo, folder, name)
    save(normal_map(height, nstrength, alpha_mask=mask), folder, name + "_n")
    save(spec_map(smooth, f0, por, alpha_mask=mask), folder, name + "_s")


# --------------------------------------------------------------------------------------
# BARK
# --------------------------------------------------------------------------------------

def bark_furrowed(seed, dark, mid, light, moss=0.0, furrow_freq=7, depth=1.0):
    """Oak / maple style: vertical ridges broken into irregular plates."""
    s = BARK
    ridges = band_noise(s, furrow_freq, 0.45, aniso=(1.0, 6.0), seed=seed)
    ridges = 1.0 - np.abs(ridges * 2 - 1)  # ridged
    breaks = band_noise(s, 10, 0.6, aniso=(1.0, 2.5), seed=seed + 1)
    detail = fnoise(s, 1.6, seed=seed + 2)
    f1, f2, _ = worley(s, 40, seed=seed + 3, aniso=(1.0, 3.0))
    cracks = np.clip((f2 - f1) * 3.0, 0, 1)
    h = norm(ridges ** 1.5 * 0.55 + breaks * 0.15 + detail * 0.15 + cracks * 0.25 * depth)
    col = ramp(h, [(0.0, dark), (0.45, mid), (1.0, light)])
    col *= (0.85 + 0.3 * fnoise(s, 2.2, seed=seed + 4))[..., None]
    if moss > 0:
        m = fnoise(s, 3.0, seed=seed + 5)
        m = np.clip((m - (1 - moss)) * 4, 0, 1) * (1 - h * 0.6)
        mossc = ramp(detail, [(0, (52, 70, 30)), (1, (96, 118, 52))])
        col = col * (1 - m[..., None]) + mossc * m[..., None]
    smooth = 0.08 + 0.12 * h
    return to_img(col), h, smooth


def bark_plated(seed, crack, plate_dark, plate_light, cells=26, aniso=2.2, flake=0.0):
    """Pine / spruce style: irregular scaly plates separated by narrow, deep fissures."""
    s = BARK
    f1, f2, cid = worley(s, cells, seed=seed, aniso=(1.0, aniso), warp=s * 0.18)
    edge = f2 - f1
    crackmask = 1.0 - np.clip(edge / 0.15, 0, 1) ** 0.6
    dome = np.clip(1.0 - f1 * 0.9, 0, 1)
    var = rng(seed).random(cells)[cid]
    detail = fnoise(s, 1.5, aniso=(1.0, 3.0), seed=seed + 1)
    flakes = band_noise(s, 26, 0.6, aniso=(1.0, 1.8), seed=seed + 2)
    layers = band_noise(s, 12, 0.5, aniso=(3.0, 1.0), seed=seed + 3)
    plate_val = np.clip(var * 0.35 + detail * 0.4 + flakes * 0.25 * (0.5 + flake * 0.5), 0, 1)
    plate_col = ramp(plate_val, [(0, plate_dark), (1, plate_light)])
    plate_col *= (0.72 + 0.28 * dome + 0.12 * (layers - 0.5))[..., None]
    crack_col = np.array(crack, dtype=np.float64)
    col = plate_col * (1 - crackmask[..., None]) + crack_col * crackmask[..., None]
    h = np.clip((1 - crackmask) * (0.45 + 0.3 * dome + 0.25 * flakes), 0, 1)
    return to_img(col), h, 0.10 + 0.1 * h


def bark_fibrous(seed, dark, mid, light, freq=14, stretch=14.0):
    """Cedar / redwood: long stringy vertical fibres with deep grooves."""
    s = BARK
    fib = band_noise(s, freq, 0.5, aniso=(1.0, stretch), seed=seed)
    fib = 1.0 - np.abs(fib * 2 - 1)
    fine = band_noise(s, freq * 3, 0.5, aniso=(1.0, stretch * 0.6), seed=seed + 1)
    wav = fnoise(s, 2.4, seed=seed + 2)
    h = norm(fib ** 2.0 * 0.6 + fine * 0.25 + wav * 0.15)
    col = ramp(h, [(0, dark), (0.5, mid), (1, light)])
    col *= (0.85 + 0.3 * fnoise(s, 2.0, aniso=(1, 4), seed=seed + 3))[..., None]
    return to_img(col), h, 0.07 + 0.1 * h


def bark_birch(seed):
    s = BARK
    base = fnoise(s, 2.0, seed=seed)
    col = ramp(base, [(0, (206, 202, 190)), (1, (238, 236, 228))])
    h = 0.55 + base * 0.1
    r = rng(seed)
    img = to_img(col)
    d = ImageDraw.Draw(img)
    hmap = Image.fromarray((h * 255).astype(np.uint8))
    hd = ImageDraw.Draw(hmap)
    # horizontal lenticels
    for _ in range(140):
        x = r.integers(0, s)
        y = r.integers(0, s)
        w = int(r.integers(4, 16))
        c = int(r.integers(30, 80))
        for ox in (-s, 0, s):
            d.line([(x + ox, y), (x + w + ox, y)], fill=(c, c - 5, c - 10, 255), width=1)
            hd.line([(x + ox, y), (x + w + ox, y)], fill=60, width=1)
    # dark diamond scars (branch scars)
    for _ in range(5):
        x = r.integers(0, s)
        y = r.integers(0, s)
        w = int(r.integers(5, 12))
        hh = int(r.integers(3, 6))
        for ox in (-s, 0, s):
            for oy in (-s, 0, s):
                poly = [(x + ox - w, y + oy), (x + ox, y + oy - hh), (x + ox + w, y + oy), (x + ox, y + oy + hh)]
                d.polygon(poly, fill=(28, 26, 24, 255))
                hd.polygon(poly, fill=20)
    # peeling curls: slightly warmer patches
    peel = fnoise(s, 3.5, aniso=(3.0, 1.0), seed=seed + 7)
    arr = np.array(img).astype(np.float64)
    pm = np.clip((peel - 0.72) * 6, 0, 1)
    arr[..., :3] = arr[..., :3] * (1 - pm[..., None]) + np.array([196, 160, 128]) * pm[..., None]
    h = np.array(hmap).astype(np.float64) / 255.0
    h = np.clip(h + pm * 0.15, 0, 1)
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8)), h, 0.25 + h * 0.15


def bark_dead(seed):
    s = BARK
    grain = band_noise(s, 18, 0.5, aniso=(1.0, 16.0), seed=seed)
    grain = 1 - np.abs(grain * 2 - 1)
    f1, f2, _ = worley(s, 12, seed=seed + 1, aniso=(1.0, 8.0))
    cracks = np.clip((f2 - f1) * 6, 0, 1)
    detail = fnoise(s, 1.8, seed=seed + 2)
    h = norm(grain * 0.5 + cracks * 0.35 + detail * 0.15)
    col = ramp(h, [(0, (48, 44, 40)), (0.35, (112, 106, 96)), (1, (176, 170, 158))])
    lich = fnoise(s, 3.0, seed=seed + 3)
    lm = np.clip((lich - 0.75) * 5, 0, 1)
    col = col * (1 - lm[..., None]) + np.array([140, 150, 110]) * lm[..., None]
    return to_img(col), h, 0.12 + h * 0.1


def wood_end(seed, heart, sap, bark):
    s = END
    yy, xx = np.mgrid[0:s, 0:s].astype(np.float64)
    cx = cy = (s - 1) / 2
    wob = fnoise(s, 2.5, seed=seed) * 2.0
    rr = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) + wob
    rings = 0.5 + 0.5 * np.sin(rr * 1.9)
    t = np.clip(rr / (s * 0.5), 0, 1)
    col = ramp(t, [(0, heart), (0.55, sap), (0.86, sap), (0.9, bark), (1, bark)])
    col *= (0.85 + 0.15 * rings)[..., None]
    cracks = fnoise(s, 1.2, seed=seed + 1)
    h = norm(rings * 0.6 + cracks * 0.4)
    h = np.where(t > 0.88, 0.7 + 0.3 * cracks, h)
    return to_img(col), h, 0.15 + 0.1 * h


def planks(seed, light, dark):
    s = 64
    grain = band_noise(s, 20, 0.5, aniso=(12.0, 1.0), seed=seed)
    knots = fnoise(s, 2.6, seed=seed + 1)
    col = ramp(grain * 0.7 + knots * 0.3, [(0, dark), (1, light)])
    h = np.full((s, s), 0.8) - grain * 0.1
    # 4 boards
    for i in range(4):
        y = i * 16
        col[y, :] *= 0.55
        h[y, :] = 0.2
        off = (i * 37 + seed) % 64
        col[y:y + 16, off] *= 0.7
        h[y:y + 16, off] = 0.35
        col[y:y + 16, :] *= 0.92 + 0.12 * ((seed * 13 + i * 7) % 5) / 5
    return to_img(col), h, 0.25 + 0.1 * grain


# --------------------------------------------------------------------------------------
# LEAVES (64x64 cutout, drawn supersampled on a wrapping canvas)
# --------------------------------------------------------------------------------------

def leaf_polygon(cx, cy, length, width, angle, kind, r):
    pts = []
    n = 28
    for i in range(n + 1):
        t = i / n
        if kind == "maple":
            th = t * 2 * math.pi
            rad = 0.55 + 0.45 * abs(math.cos(2.5 * th)) ** 0.6
            x, y = math.cos(th) * rad * width, math.sin(th) * rad * length * 0.9
            pts.append((x, y))
            continue
        if kind == "oak":
            th = t * 2 * math.pi
            lob = 1 + 0.22 * math.sin(th * 7)
            x, y = math.sin(th) * width * lob, -math.cos(th) * length * 0.5
            pts.append((x, y))
            continue
        # ovate with slight serration (birch / generic)
        th = t * 2 * math.pi
        ser = 1 + 0.06 * math.sin(th * 18)
        x = math.sin(th) * width * ser * (0.75 + 0.25 * math.cos(th))
        y = -math.cos(th) * length * 0.5
        pts.append((x, y))
    ca, sa = math.cos(angle), math.sin(angle)
    return [(cx + x * ca - y * sa, cy + x * sa + y * ca) for x, y in pts]


def leaves_broad(seed, kind, palette, count, size_range, stems=True):
    """Generates a dense but gappy cluster of individual broad leaves."""
    ss = 4
    big = LEAF * ss
    r = rng(seed)

    def fn(d, ss_, bg):
        # twigs first
        if stems:
            for _ in range(7):
                x, y = r.random() * big, r.random() * big
                a = r.random() * math.tau
                l = big * (0.2 + r.random() * 0.25)
                for ox in (0, big, 2 * big):
                    for oy in (0, big, 2 * big):
                        d.line([(x + ox, y + oy), (x + ox + math.cos(a) * l, y + oy + math.sin(a) * l)],
                               fill=(78, 60, 42, 255), width=ss * 1)
        items = []
        for _ in range(count):
            x, y = r.random() * big, r.random() * big
            L = (size_range[0] + r.random() * (size_range[1] - size_range[0])) * ss
            a = r.random() * math.tau
            c = palette[r.integers(0, len(palette))]
            shade = 0.75 + r.random() * 0.4
            col = tuple(int(min(255, ch * shade)) for ch in c) + (255,)
            items.append((x, y, L, a, col))
        for x, y, L, a, col in items:
            w = L * (0.42 if kind != "maple" else 0.5)
            vein = tuple(int(ch * 0.78) for ch in col[:3]) + (255,)
            for ox in (0, big, 2 * big):
                for oy in (0, big, 2 * big):
                    poly = leaf_polygon(x + ox, y + oy, L, w, a, kind, r)
                    d.polygon(poly, fill=col)
                    # midrib
                    ca, sa = math.cos(a), math.sin(a)
                    d.line([(x + ox + sa * L * 0.45, y + oy - ca * L * 0.45),
                            (x + ox - sa * L * 0.45, y + oy + ca * L * 0.45)], fill=vein, width=max(1, ss // 2))

    canvas = Image.new("RGBA", (big * 3, big * 3), (0, 0, 0, 0))
    fn(ImageDraw.Draw(canvas), ss, big)
    tile = canvas.crop((big, big, 2 * big, 2 * big))
    img = downsample_cutout(tile, LEAF)
    return bleed_rgb(img)


def leaves_needles(seed, palette, kind="pine"):
    ss = 4
    big = LEAF * ss
    r = rng(seed)
    canvas = Image.new("RGBA", (big * 3, big * 3), (0, 0, 0, 0))
    d = ImageDraw.Draw(canvas)
    twig = (70, 52, 38, 255)
    nclusters = {"pine": 22, "spruce": 30, "redwood": 26, "cedar": 26}[kind]
    for _ in range(nclusters):
        x0, y0 = r.random() * big, r.random() * big
        a = r.random() * math.tau
        L = big * (0.18 + r.random() * 0.2)
        c = palette[r.integers(0, len(palette))]
        for ox in (0, big, 2 * big):
            for oy in (0, big, 2 * big):
                x, y = x0 + ox, y0 + oy
                ex, ey = x + math.cos(a) * L, y + math.sin(a) * L
                d.line([(x, y), (ex, ey)], fill=twig, width=ss)
                steps = 14 if kind != "pine" else 6
                for i in range(steps):
                    t = (i + 0.5) / steps
                    px, py = x + (ex - x) * t, y + (ey - y) * t
                    shade = 0.8 + 0.35 * ((i * 7919 + int(x0)) % 11) / 11
                    col = tuple(int(min(255, ch * shade)) for ch in c) + (255,)
                    if kind == "pine":
                        # bundles of long needles fanning out
                        for k in range(7):
                            na = a + (k - 3) * 0.32 + 0.6 * (1 if i % 2 else -1)
                            nl = big * 0.11
                            d.line([(px, py), (px + math.cos(na) * nl, py + math.sin(na) * nl)], fill=col, width=ss)
                    elif kind == "spruce":
                        for side in (-1, 1):
                            for k in range(2):
                                na = a + side * (0.9 + k * 0.4)
                                nl = big * 0.05
                                d.line([(px, py), (px + math.cos(na) * nl, py + math.sin(na) * nl)], fill=col, width=ss)
                    elif kind == "redwood":
                        for side in (-1, 1):
                            na = a + side * 1.25
                            nl = big * 0.055 * (1.0 - abs(t - 0.5))
                            d.line([(px, py), (px + math.cos(na) * nl, py + math.sin(na) * nl)], fill=col, width=int(ss * 1.5))
                    else:  # cedar: flat scaly sprays with sub-branchlets
                        for side in (-1, 1):
                            na = a + side * 0.7
                            nl = big * 0.06
                            qx, qy = px + math.cos(na) * nl, py + math.sin(na) * nl
                            d.line([(px, py), (qx, qy)], fill=col, width=int(ss * 2))
                            d.ellipse([qx - ss, qy - ss, qx + ss, qy + ss], fill=col)
    tile = canvas.crop((big, big, 2 * big, 2 * big))
    return bleed_rgb(downsample_cutout(tile, LEAF))


def leaf_pbr(name, img, sss=180):
    arr = np.array(img).astype(np.float64)
    mask = arr[..., 3]
    lum = arr[..., :3].mean(axis=2) / 255.0
    save(img, WB, name)
    save(spec_map(0.35 + lum * 0.2, 12, sss, alpha_mask=mask), WB, name + "_s")
    save(normal_map(lum * 0.5 + 0.25, 2.0, alpha_mask=mask), WB, name + "_n")


# --------------------------------------------------------------------------------------
# GROUND
# --------------------------------------------------------------------------------------

def litter(seed, kind):
    """Forest floor litter: overlapping fallen leaves or pine needles over dark soil."""
    ss = 2
    big = GROUND * ss
    r = rng(seed)
    soil = ramp(fnoise(GROUND, 2.0, seed=seed), [(0, (40, 30, 22)), (1, (78, 60, 42))])
    canvas = Image.new("RGBA", (big * 3, big * 3), (0, 0, 0, 0))
    d = ImageDraw.Draw(canvas)
    if kind == "needles":
        pal = [(150, 92, 52), (122, 74, 42), (170, 112, 66), (98, 62, 40), (132, 98, 60)]
        for _ in range(1300):
            x, y = r.random() * big, r.random() * big
            a = r.random() * math.tau
            L = big * (0.04 + r.random() * 0.05)
            c = pal[r.integers(0, len(pal))]
            for ox in (0, big, 2 * big):
                for oy in (0, big, 2 * big):
                    d.line([(x + ox, y + oy), (x + ox + math.cos(a) * L, y + oy + math.sin(a) * L)],
                           fill=c + (255,), width=ss)
    else:
        pal = [(122, 74, 34), (150, 96, 40), (96, 62, 32), (164, 120, 52), (110, 84, 44), (140, 56, 30), (92, 88, 44)]
        for _ in range(260):
            x, y = r.random() * big, r.random() * big
            a = r.random() * math.tau
            L = big * (0.05 + r.random() * 0.05)
            kind_l = ["oak", "maple", "birch"][r.integers(0, 3)]
            c = pal[r.integers(0, len(pal))]
            shade = 0.7 + r.random() * 0.5
            col = tuple(int(min(255, ch * shade)) for ch in c) + (255,)
            for ox in (0, big, 2 * big):
                for oy in (0, big, 2 * big):
                    d.polygon(leaf_polygon(x + ox, y + oy, L, L * 0.45, a, kind_l, r), fill=col)
    tile = canvas.crop((big, big, 2 * big, 2 * big)).resize((GROUND, GROUND), Image.LANCZOS)
    arr = np.array(tile).astype(np.float64)
    a = arr[..., 3:4] / 255.0
    col = arr[..., :3] * a + soil * (1 - a)
    h = norm(a[..., 0] * 0.6 + fnoise(GROUND, 1.5, seed=seed + 1) * 0.4)
    return to_img(col), h, 0.1 + 0.15 * a[..., 0]


def moss(seed):
    s = GROUND
    base = fnoise(s, 1.6, seed=seed)
    clumps = band_noise(s, 22, 0.6, seed=seed + 1)
    h = norm(clumps * 0.7 + base * 0.3)
    col = ramp(h, [(0, (34, 52, 18)), (0.5, (70, 98, 32)), (1, (126, 150, 58))])
    return to_img(col), h, 0.2 + 0.1 * h


def stone_rock(seed, mossy=0.0):
    s = GROUND
    f1, f2, _ = worley(s, 9, seed=seed)
    cracks = np.clip((f2 - f1) * 4, 0, 1)
    detail = fnoise(s, 1.8, seed=seed + 1)
    strata = band_noise(s, 5, 0.6, aniso=(4.0, 1.0), seed=seed + 2)
    h = norm(cracks * 0.4 + detail * 0.4 + strata * 0.2)
    col = ramp(h, [(0, (62, 62, 60)), (0.5, (116, 114, 108)), (1, (156, 152, 144))])
    col *= (0.9 + 0.2 * fnoise(s, 2.5, seed=seed + 3))[..., None]
    if mossy > 0:
        m = fnoise(s, 2.6, seed=seed + 4)
        mm = np.clip((m - (1 - mossy)) * 5, 0, 1) * np.clip(h * 1.4, 0, 1)
        mc = ramp(detail, [(0, (50, 72, 26)), (1, (104, 128, 46))])
        col = col * (1 - mm[..., None]) + mc * mm[..., None]
    return to_img(col), h, 0.18 + 0.2 * (1 - h)


def dirt(seed, dark=(54, 40, 28), light=(110, 84, 58), pebbles=40):
    s = GROUND
    n = fnoise(s, 1.8, seed=seed)
    clumps = band_noise(s, 18, 0.6, seed=seed + 1)
    h = norm(n * 0.5 + clumps * 0.5)
    col = ramp(h, [(0, dark), (1, light)])
    img = to_img(col)
    hm = Image.fromarray((h * 200).astype(np.uint8))
    d, hd = ImageDraw.Draw(img), ImageDraw.Draw(hm)
    r = rng(seed + 9)
    for _ in range(pebbles):
        x, y = r.integers(0, s), r.integers(0, s)
        rad = r.integers(1, 4)
        g = int(r.integers(90, 150))
        for ox in (-s, 0, s):
            for oy in (-s, 0, s):
                d.ellipse([x + ox - rad, y + oy - rad * 0.8, x + ox + rad, y + oy + rad * 0.8], fill=(g, g - 6, g - 14, 255))
                hd.ellipse([x + ox - rad, y + oy - rad * 0.8, x + ox + rad, y + oy + rad * 0.8], fill=255)
    h = np.array(hm).astype(np.float64) / 255.0
    return img, h, 0.08 + 0.05 * h


def mud(seed):
    s = GROUND
    n = fnoise(s, 2.2, seed=seed)
    ripples = band_noise(s, 9, 0.5, seed=seed + 1)
    h = norm(n * 0.6 + ripples * 0.4)
    col = ramp(h, [(0, (40, 30, 22)), (1, (82, 64, 46))])
    wet = np.clip((0.45 - h) * 4, 0, 1)
    return to_img(col * (1 - 0.25 * wet[..., None])), h, 0.35 + 0.5 * wet


def grass_top_gray(seed):
    """Grayscale (biome-tinted) grass top made of many tiny blades seen from above."""
    ss = 2
    big = GROUND * ss
    r = rng(seed)
    base = fnoise(GROUND, 1.5, seed=seed)
    canvas = Image.new("L", (big * 3, big * 3), 0)
    d = ImageDraw.Draw(canvas)
    for _ in range(4200):
        x, y = r.random() * big, r.random() * big
        a = r.random() * math.tau
        L = big * (0.015 + r.random() * 0.03)
        v = int(120 + r.random() * 135)
        for ox in (0, big, 2 * big):
            for oy in (0, big, 2 * big):
                d.line([(x + ox, y + oy), (x + ox + math.cos(a) * L, y + oy + math.sin(a) * L)], fill=v, width=ss)
    tile = np.array(canvas.crop((big, big, 2 * big, 2 * big)).resize((GROUND, GROUND), Image.LANCZOS)).astype(np.float64) / 255.0
    soil = 0.28 + 0.12 * base
    cover = np.clip(tile * 1.4, 0, 1)
    lum = soil * (1 - cover) + tile * cover
    lum = lum * (0.82 + 0.3 * fnoise(GROUND, 2.6, seed=seed + 2))
    g = np.clip(lum * 210 + 30, 0, 255)
    rgb = np.dstack([g, g, g])
    return to_img(rgb), norm(lum), 0.15 + 0.1 * cover


def cross_plant(seed, kind, size=64):
    """Cutout sprites for cross/plane models: grass tufts, ferns, bushes, mushrooms..."""
    ss = 4
    big = size * ss
    r = rng(seed)
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if kind in ("grass", "grass_tall_bottom", "grass_tall_top", "grass_gray"):
        n = 70 if kind != "grass_tall_top" else 45
        for _ in range(n):
            x0 = big * (0.08 + 0.84 * r.random())
            hgt = big * (0.35 + 0.6 * r.random()) if kind != "grass_tall_top" else big * (0.2 + 0.75 * r.random())
            bend = (r.random() - 0.5) * big * 0.35
            v = int(140 + r.random() * 115)
            col = (v, v, v, 255)
            top = big - hgt
            pts = []
            for i in range(9):
                t = i / 8
                pts.append((x0 + bend * t * t, big - t * hgt))
            w = ss * (2.2 if kind != "grass_tall_top" else 1.8)
            for i in range(8):
                ww = max(1, int(w * (1 - i / 9)))
                d.line([pts[i], pts[i + 1]], fill=col, width=ww)
    elif kind == "fern":
        for k in range(7):
            ang = math.radians(-90 + (k - 3) * 24 + (r.random() - 0.5) * 10)
            L = big * (0.85 + 0.15 * r.random())
            bx, by = big / 2, big - 2
            pts = []
            for i in range(20):
                t = i / 19
                a = ang + t * 0.9 * (1 if math.cos(ang) > 0 else -1) * 0.6
                pts.append((bx + math.cos(a) * L * t, by + math.sin(a) * L * t + t * t * L * 0.18))
            stem = (60, 90, 30, 255)
            d.line(pts, fill=stem, width=ss)
            for i in range(1, 19):
                t = i / 19
                px, py = pts[i]
                nx, ny = pts[i + 1][0] - px, pts[i + 1][1] - py
                l = math.hypot(nx, ny) + 1e-6
                nx, ny = nx / l, ny / l
                pl = big * 0.13 * (1 - t) ** 0.7 + ss
                g = int(100 + 60 * r.random())
                col = (int(g * 0.5), int(g * 0.78), int(g * 0.36), 255)
                for side in (-1, 1):
                    qx, qy = px - ny * side * pl, py + nx * side * pl
                    d.polygon([(px, py), (qx + nx * ss * 2, qy + ny * ss * 2), (qx, qy), (px + nx * ss * 3, py + ny * ss * 3)], fill=col)
    elif kind == "mushroom_brown":
        for _ in range(3):
            x = big * (0.25 + 0.5 * r.random())
            h = big * (0.25 + 0.25 * r.random())
            cw = big * (0.12 + 0.1 * r.random())
            d.rectangle([x - ss * 3, big - h, x + ss * 3, big], fill=(214, 204, 182, 255))
            d.ellipse([x - cw, big - h - cw * 0.55, x + cw, big - h + cw * 0.45], fill=(122, 82, 50, 255))
            d.ellipse([x - cw * 0.7, big - h - cw * 0.5, x + cw * 0.4, big - h - cw * 0.1], fill=(150, 108, 70, 255))
    elif kind == "mushroom_red":
        for _ in range(2):
            x = big * (0.3 + 0.4 * r.random())
            h = big * (0.3 + 0.25 * r.random())
            cw = big * (0.16 + 0.08 * r.random())
            d.rectangle([x - ss * 4, big - h, x + ss * 4, big], fill=(232, 226, 210, 255))
            d.pieslice([x - cw, big - h - cw * 0.8, x + cw, big - h + cw * 0.8], 180, 360, fill=(178, 40, 30, 255))
            for _ in range(6):
                sx = x + (r.random() - 0.5) * cw * 1.4
                sy = big - h - r.random() * cw * 0.6
                d.ellipse([sx - ss * 2, sy - ss * 2, sx + ss * 2, sy + ss * 2], fill=(240, 236, 220, 255))
    elif kind == "chanterelle":
        for _ in range(5):
            x = big * (0.15 + 0.7 * r.random())
            h = big * (0.12 + 0.2 * r.random())
            cw = big * (0.07 + 0.06 * r.random())
            d.polygon([(x - ss * 3, big), (x + ss * 3, big), (x + cw, big - h), (x - cw, big - h)], fill=(226, 158, 40, 255))
            d.ellipse([x - cw, big - h - cw * 0.3, x + cw, big - h + cw * 0.3], fill=(240, 176, 52, 255))
    elif kind == "dead_bush":
        def br(x, y, a, L, depth):
            if depth == 0 or L < ss * 3:
                return
            ex, ey = x + math.cos(a) * L, y + math.sin(a) * L
            d.line([(x, y), (ex, ey)], fill=(112, 84, 56, 255), width=max(1, int(ss * depth * 0.6)))
            for s_ in (-1, 1):
                br(ex, ey, a + s_ * (0.3 + 0.4 * r.random()), L * 0.68, depth - 1)
        br(big / 2, big, -math.pi / 2, big * 0.33, 5)
    elif kind == "small_plant":
        for _ in range(9):
            ang = math.radians(-90 + (r.random() - 0.5) * 120)
            L = big * (0.2 + 0.3 * r.random())
            ex, ey = big / 2 + math.cos(ang) * L, big + math.sin(ang) * L
            d.line([(big / 2, big), (ex, ey)], fill=(70, 110, 40, 255), width=ss)
            g = int(110 + 70 * r.random())
            d.polygon(leaf_polygon(ex, ey, big * 0.16, big * 0.07, ang + math.pi / 2, "birch", r), fill=(int(g * 0.5), g, int(g * 0.3), 255))
    elif kind == "berry_bush":
        for _ in range(90):
            x, y = big * (0.05 + 0.9 * r.random()), big * (0.1 + 0.9 * r.random())
            g = int(70 + 70 * r.random())
            d.polygon(leaf_polygon(x, y, big * 0.09, big * 0.04, r.random() * math.tau, "birch", r), fill=(int(g * 0.45), g, int(g * 0.3), 255))
        for _ in range(14):
            x, y = big * (0.1 + 0.8 * r.random()), big * (0.3 + 0.65 * r.random())
            d.ellipse([x - ss * 3, y - ss * 3, x + ss * 3, y + ss * 3], fill=(40, 50, 140, 255))
    elif kind == "sapling":
        d.line([(big / 2, big), (big / 2, big * 0.25)], fill=(92, 66, 44, 255), width=ss * 3)
        for i in range(12):
            y = big * (0.25 + 0.6 * i / 12)
            for s_ in (-1, 1):
                d.polygon(leaf_polygon(big / 2 + s_ * big * 0.12, y, big * 0.15, big * 0.07, s_ * 1.2, "birch", r), fill=(70, 120, 40, 255))
    small = img.resize((size, size), Image.LANCZOS)
    arr = np.array(small)
    arr[..., 3] = np.where(arr[..., 3] > 100, 255, 0)
    return bleed_rgb(Image.fromarray(arr, "RGBA"))


def particle_leaf(kind, seed):
    ss = 8
    s = 8
    big = s * ss
    r = rng(seed)
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if kind == "needle":
        d.line([(big * 0.2, big * 0.8), (big * 0.8, big * 0.2)], fill=(255, 255, 255, 255), width=ss)
    else:
        d.polygon(leaf_polygon(big / 2, big / 2, big * 0.9, big * 0.42 if kind != "maple" else big * 0.48, r.random() * math.tau,
                               kind, r), fill=(255, 255, 255, 255))
    small = img.resize((s, s), Image.LANCZOS)
    arr = np.array(small)
    arr[..., 3] = np.where(arr[..., 3] > 90, 255, 0)
    # subtle shading so the gray leaf is not flat
    yy = np.linspace(0.8, 1.0, s)[:, None]
    arr[..., :3] = (arr[..., :3] * yy[..., None]).astype(np.uint8)
    return Image.fromarray(arr, "RGBA")


# --------------------------------------------------------------------------------------
# SPECIES TABLE
# --------------------------------------------------------------------------------------

SPECIES = {
    "oak": dict(bark=lambda: bark_furrowed(11, (46, 38, 30), (92, 78, 62), (138, 122, 100), moss=0.35),
                end=((158, 118, 72), (196, 160, 106), (70, 56, 42)), planks=((168, 130, 82), (118, 86, 52)),
                leaves=lambda: leaves_broad(101, "oak", [(58, 92, 28), (74, 110, 34), (48, 80, 26), (88, 120, 40)], 120, (8, 13))),
    "birch": dict(bark=lambda: bark_birch(12), end=((214, 196, 150), (228, 214, 172), (220, 216, 204)),
                  planks=((216, 200, 150), (180, 160, 112)),
                  leaves=lambda: leaves_broad(102, "birch", [(108, 140, 46), (128, 158, 56), (92, 126, 40), (150, 168, 64)], 150, (6, 9))),
    "maple": dict(bark=lambda: bark_furrowed(13, (60, 56, 52), (108, 102, 94), (150, 144, 134), moss=0.15, furrow_freq=10, depth=0.6),
                  end=((186, 150, 104), (214, 184, 136), (96, 90, 84)), planks=((206, 168, 120), (160, 124, 84)),
                  leaves=lambda: leaves_broad(103, "maple", [(70, 112, 30), (84, 126, 36), (60, 98, 28), (110, 130, 40), (150, 120, 40)], 95, (10, 15))),
    "pine": dict(bark=lambda: bark_plated(14, (34, 25, 20), (98, 66, 48), (146, 102, 72), cells=55, aniso=3.0, flake=0.8),
                 end=((202, 160, 102), (226, 196, 140), (110, 66, 42)), planks=((214, 176, 120), (170, 128, 80)),
                 leaves=lambda: leaves_needles(104, [(44, 76, 34), (54, 88, 38), (38, 66, 30), (62, 92, 44)], "pine")),
    "spruce": dict(bark=lambda: bark_plated(15, (36, 30, 27), (86, 70, 60), (122, 104, 92), cells=110, aniso=1.6, flake=1.0),
                   end=((176, 136, 90), (204, 170, 120), (70, 56, 48)), planks=((150, 108, 70), (104, 74, 46)),
                   leaves=lambda: leaves_needles(105, [(30, 58, 40), (38, 70, 48), (26, 50, 36), (44, 76, 58)], "spruce")),
    "cedar": dict(bark=lambda: bark_fibrous(16, (54, 36, 30), (124, 88, 70), (168, 136, 116), freq=11, stretch=12.0),
                  end=((176, 92, 60), (210, 150, 104), (110, 80, 64)), planks=((190, 112, 74), (142, 80, 52)),
                  leaves=lambda: leaves_needles(106, [(52, 84, 36), (62, 96, 42), (44, 72, 32)], "cedar")),
    "redwood": dict(bark=lambda: bark_fibrous(17, (58, 26, 18), (140, 72, 46), (186, 108, 72), freq=8, stretch=18.0),
                    end=((150, 60, 40), (196, 112, 76), (110, 54, 36)), planks=((168, 82, 56), (122, 56, 38)),
                    leaves=lambda: leaves_needles(107, [(40, 70, 34), (50, 84, 40), (34, 60, 30)], "redwood")),
    "dead": dict(bark=lambda: bark_dead(18), end=((150, 140, 124), (176, 166, 148), (110, 104, 96)),
                 planks=((156, 146, 130), (118, 110, 98)), leaves=None),
}


def main():
    for i, (sp, cfg) in enumerate(SPECIES.items()):
        img, h, sm = cfg["bark"]()
        save_pbr(WB, f"{sp}_bark", img, h, sm, por=40, nstrength=6.0)
        img, h, sm = wood_end(200 + i, *cfg["end"])
        save_pbr(WB, f"{sp}_log_top", img, h, sm, por=50, nstrength=2.5)
        img, h, sm = planks(300 + i, *cfg["planks"])
        save_pbr(WB, f"{sp}_planks", img, h, sm, por=20, nstrength=3.0)
        if cfg["leaves"]:
            leaf_pbr(f"{sp}_leaves", cfg["leaves"]())
        print("species", sp)

    # bush foliage (generic dense undergrowth)
    leaf_pbr("bush_leaves", leaves_broad(110, "birch", [(46, 80, 24), (58, 94, 30), (40, 70, 22), (70, 100, 34)], 220, (5, 8)))
    leaf_pbr("autumn_leaves", leaves_broad(111, "maple", [(196, 90, 30), (210, 140, 40), (170, 50, 28), (220, 170, 60)], 95, (10, 15)))

    # ground
    img, h, sm = litter(400, "leaves"); save_pbr(WB, "leaf_litter", img, h, sm, por=50, nstrength=5)
    img, h, sm = litter(401, "needles"); save_pbr(WB, "needle_litter", img, h, sm, por=50, nstrength=5)
    img, h, sm = moss(402); save_pbr(WB, "forest_moss", img, h, sm, por=60, nstrength=4)
    img, h, sm = dirt(403); save_pbr(WB, "forest_soil", img, h, sm, por=60, nstrength=4)
    img, h, sm = mud(404); save_pbr(WB, "mud", img, h, sm, por=10, nstrength=3)
    img, h, sm = stone_rock(405, 0.0); save_pbr(WB, "boulder", img, h, sm, por=0, nstrength=6)
    img, h, sm = stone_rock(406, 0.55); save_pbr(WB, "mossy_boulder", img, h, sm, por=20, nstrength=6)
    img, h, sm = dirt(407, (78, 74, 70), (140, 134, 126), pebbles=260); save_pbr(WB, "pebbles", img, h, sm, por=5, nstrength=6)

    plants = {
        "forest_grass": "grass", "fern_frond": "fern", "brown_mushrooms": "mushroom_brown",
        "fly_agaric": "mushroom_red", "chanterelles": "chanterelle", "dry_branches": "dead_bush",
        "wood_sorrel": "small_plant", "blueberry_bush": "berry_bush",
    }
    for i, (name, kind) in enumerate(plants.items()):
        img = cross_plant(500 + i, kind)
        save(img, WB, name)
        mask = np.array(img)[..., 3]
        save(spec_map(np.full(mask.shape, 0.3), 12, 160, alpha_mask=mask), WB, name + "_s")
    for sp in ("oak", "birch", "maple", "pine", "spruce", "cedar", "redwood"):
        save(cross_plant(600 + hash(sp) % 97, "sapling"), WB, f"{sp}_sapling")

    # particles
    for i, k in enumerate(["oak", "birch", "maple", "needle"]):
        for v in range(3):
            save(particle_leaf(k, 700 + i * 10 + v), WP, f"leaf_{k}_{v}")

    # ---------------- vanilla overrides (minecraft namespace) ----------------
    img, h, sm = grass_top_gray(800); save_pbr(MB, "grass_block_top", img, h, sm, por=40, nstrength=3)
    img, h, sm = dirt(801); save_pbr(MB, "dirt", img, h, sm, por=60, nstrength=4)
    # grass side: dirt with grayscale grass overlay fringe
    dimg, dh, _ = dirt(801)
    side = np.array(dimg).astype(np.float64)
    s = GROUND
    r = rng(802)
    fringe = np.zeros((s, s))
    for x in range(s):
        depth = int(s * (0.12 + 0.12 * r.random()))
        fringe[:depth, x] = 1
        if r.random() < 0.3:
            fringe[:depth + int(r.integers(2, 10)), x] = 1
    over = np.zeros((s, s, 4))
    gv = 150 + 80 * np.array(fnoise(s, 1.5, seed=803))
    over[..., 0] = over[..., 1] = over[..., 2] = gv
    over[..., 3] = fringe * 255
    save(Image.fromarray(over.astype(np.uint8), "RGBA"), MB, "grass_block_side_overlay")
    # base side (untinted overlay drawn on top by vanilla); keep the green part neutral brownish for fallback
    save(dimg, MB, "grass_block_side")
    save(normal_map(dh, 4), MB, "grass_block_side_n")
    img, h, sm = dirt(804, (60, 46, 32), (120, 96, 66), pebbles=160); save_pbr(MB, "coarse_dirt", img, h, sm, por=50, nstrength=5)
    img, h, sm = litter(805, "needles"); save_pbr(MB, "podzol_top", img, h, sm, por=50, nstrength=5)
    img, h, sm = stone_rock(806, 0.0); save_pbr(MB, "stone", img, h, sm, por=0, nstrength=5)
    img, h, sm = stone_rock(807, 0.6); save_pbr(MB, "mossy_cobblestone", img, h, sm, por=20, nstrength=6)
    img, h, sm = moss(808); save_pbr(MB, "moss_block", img, h, sm, por=60, nstrength=4)
    img, h, sm = mud(809); save_pbr(MB, "mud", img, h, sm, por=10, nstrength=3)

    # grass plants (grayscale - biome tinted by vanilla)
    save(cross_plant(810, "grass"), MB, "short_grass")
    save(cross_plant(811, "grass_tall_bottom"), MB, "tall_grass_bottom")
    save(cross_plant(812, "grass_tall_top"), MB, "tall_grass_top")
    fern = np.array(cross_plant(813, "fern")).astype(np.float64)
    lum = fern[..., :3].mean(axis=2, keepdims=True) * 1.6
    fern[..., :3] = np.clip(np.repeat(lum, 3, axis=2), 0, 255)
    save(Image.fromarray(fern.astype(np.uint8), "RGBA"), MB, "fern")

    # vanilla logs & leaves get the realistic look too (vanilla trees outside managed biomes)
    for van, sp in (("oak", "oak"), ("birch", "birch"), ("spruce", "spruce"), ("dark_oak", "maple")):
        cfg = SPECIES[sp]
        img, h, sm = cfg["bark"]()
        save_pbr(MB, f"{van}_log", img, h, sm, por=40, nstrength=6)
    print("done")


if __name__ == "__main__":
    main()
