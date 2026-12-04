"""Builds Project Wilderness grass from "Realistics grass 06" by POLYSCAN (CC BY 4.0, Sketchfab).

The source is one tussock of 1092 scanned blades (6 triangles each). The blades are extracted and
re-scattered into block-sized tufts (16 short variants, 6 two-block tall variants) with random
rotation, height and lean. Each tuft gets 4 LODs (36 / 14 / 5 / 0 blades for short grass) so the
section LOD system can thin grass with distance.

Usage: python3 tools/gen_grass_models.py path/to/realistics_grass_06.glb
"""
import io
import json
import math
import os
import struct
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from gen_fir_models import load_glb, accessor  # noqa: E402

RES = os.path.join(HERE, "..", "src", "main", "resources", "assets")
W = os.path.join(RES, "wilderness")
M = os.path.join(RES, "minecraft")

SHORT_VARIANTS = 16
TALL_VARIANTS = 6
SHORT_LODS = (36, 14, 5, 0)
TALL_LODS = (48, 20, 7, 0)


def extract_blades(js, B):
    prim = js["meshes"][0]["primitives"][0]
    P = accessor(js, B, prim["attributes"]["POSITION"])
    N = accessor(js, B, prim["attributes"]["NORMAL"])
    UV = accessor(js, B, prim["attributes"]["TEXCOORD_0"])
    I = accessor(js, B, prim["indices"]).reshape(-1, 3)
    # source is Z-up: convert to Y-up
    P = P[:, [0, 2, 1]] * np.array([1, 1, -1])
    N = N[:, [0, 2, 1]] * np.array([1, 1, -1])
    parent = list(range(len(P)))

    def find(a):
        while parent[a] != a:
            parent[a] = parent[parent[a]]
            a = parent[a]
        return a

    for t in I:
        a, b, c = (int(x) for x in t)
        ra = find(a)
        parent[find(b)] = ra
        parent[find(c)] = ra
    seen = {}
    for i, pos in enumerate(map(tuple, np.round(P, 4))):
        if pos in seen:
            parent[find(i)] = find(seen[pos])
        else:
            seen[pos] = i
    groups = {}
    for ti, t in enumerate(I):
        groups.setdefault(find(int(t[0])), []).append(ti)
    blades = []
    for tris in groups.values():
        idx = I[tris]
        pos = P[idx]  # (k,3,3)
        flat = pos.reshape(-1, 3)
        base_i = np.argmin(flat[:, 1])
        base = flat[base_i].copy()
        pos = pos - base
        flatp = pos.reshape(-1, 3)
        length = np.linalg.norm(flatp, axis=1).max()
        height = flatp[:, 1].max()
        # keep upright blades only; flat ones would read as horizontal fans in a 1-block tuft
        if length < 1e-3 or height / length < 0.6:
            continue
        blades.append(dict(pos=pos / length, nrm=N[idx], uv=UV[idx], h=height / length))
    return blades


def build_tuft(blades, rng, count, height_range, spread=0.92):
    """Returns a list of triangles (pos 3x3, nrm 3x3, uv 3x2) for one block tuft."""
    tris = []
    # sorted so that lower LODs are prefixes (stable look while thinning)
    for _ in range(count):
        b = blades[rng.integers(len(blades))]
        ang = rng.uniform(0, 2 * math.pi)
        c, s = math.cos(ang), math.sin(ang)
        rot = np.array([[c, 0, -s], [0, 1, 0], [s, 0, c]])
        h = rng.uniform(*height_range)
        lean = rng.uniform(0.75, 1.15)
        ox, oz = rng.uniform(0.5 - spread / 2, 0.5 + spread / 2, size=2)
        pos = b["pos"].reshape(-1, 3) * np.array([h * lean, h, h * lean]) @ rot.T + np.array([ox, 0.0, oz])
        nrm = b["nrm"].reshape(-1, 3) @ rot.T
        pos = pos.reshape(-1, 3, 3)
        nrm = nrm.reshape(-1, 3, 3)
        for k in range(len(pos)):
            tris.append((pos[k], nrm[k], b["uv"][k]))
    return tris


def write_mesh(path, tris):
    buf = io.BytesIO()
    buf.write(struct.pack(">4sHH", b"WFIR", 1, 1))
    buf.write(struct.pack(">I", len(tris)))
    for pos, nrm, uv in tris:
        buf.write(struct.pack(">B", 1))
        for j in range(3):
            buf.write(np.array(pos[j], dtype=">f2").tobytes())
            buf.write(np.array(uv[j], dtype=">f2").tobytes())
            buf.write(np.clip(np.round(nrm[j] / (np.linalg.norm(nrm[j]) + 1e-9) * 127), -127, 127).astype(np.int8).tobytes())
    with open(path, "wb") as f:
        f.write(buf.getvalue())


def write_json(p, o):
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w") as f:
        json.dump(o, f, indent=2)


def main(path):
    js, B = load_glb(path)
    blades = extract_blades(js, B)
    print("blades:", len(blades))
    os.makedirs(os.path.join(W, "meshes"), exist_ok=True)
    rng = np.random.default_rng(2026)
    for v in range(SHORT_VARIANTS):
        full = build_tuft(blades, rng, SHORT_LODS[0], (0.35, 0.85))
        per = 6  # triangles per blade
        for lod, n in enumerate(SHORT_LODS):
            write_mesh(os.path.join(W, "meshes", f"grass_{v}_lod{lod}.bin"), full[:n * per])
    for v in range(TALL_VARIANTS):
        full = build_tuft(blades, rng, TALL_LODS[0], (0.9, 1.85), spread=0.85)
        for lod, n in enumerate(TALL_LODS):
            write_mesh(os.path.join(W, "meshes", f"tall_grass_{v}_lod{lod}.bin"), full[:n * 6])

    # texture: crop the single blade, greyscale so the vanilla biome grass colour tints it
    tex = {}
    for i, t in enumerate(js["textures"]):
        im = js["images"][t["source"]]
        bv = js["bufferViews"][im["bufferView"]]
        tex[i] = Image.open(io.BytesIO(B[bv.get("byteOffset", 0):bv.get("byteOffset", 0) + bv["byteLength"]])).convert("RGBA")
    base = np.array(tex[0].resize((128, 512), Image.LANCZOS)).astype(np.float64)
    alpha = np.where(base[..., 3] > 0.6 * 255, 255, 0)
    lum = base[..., :3] @ np.array([0.3, 0.59, 0.11])
    # keep a little of the dry/brown base: blend 80% grey (tinted) with 20% original colour
    grey = np.clip(lum / 0.45, 0, 255)
    rgb = grey[..., None] * 0.82 + base[..., :3] * 0.18
    out = np.dstack([rgb, alpha]).astype(np.uint8)
    # bleed colour into transparent texels so mipmaps don't darken edges
    img = Image.fromarray(out, "RGBA")
    from texlib import bleed_rgb
    img = bleed_rgb(img, 8)
    os.makedirs(os.path.join(W, "textures", "block"), exist_ok=True)
    img.save(os.path.join(W, "textures", "block", "grass_blade.png"))
    spec = np.dstack([np.full(alpha.shape, 90.0), np.full(alpha.shape, 10.0), np.full(alpha.shape, 200.0), alpha]).astype(np.uint8)
    Image.fromarray(spec, "RGBA").save(os.path.join(W, "textures", "block", "grass_blade_s.png"))

    # vanilla grass now uses the scanned-blade tufts
    write_json(os.path.join(M, "blockstates", "short_grass.json"), {"variants": {"": [
        {"model": f"wilderness:block/grass_tuft_{v}", "y": r * 90} for v in range(SHORT_VARIANTS) for r in range(4)]}})
    write_json(os.path.join(M, "blockstates", "tall_grass.json"), {"variants": {
        "half=lower": [{"model": f"wilderness:block/tall_grass_tuft_{v}", "y": r * 90} for v in range(TALL_VARIANTS) for r in range(4)],
        "half=upper": {"model": "wilderness:block/empty"}}})
    write_json(os.path.join(W, "models", "block", "empty.json"), {"textures": {"particle": "wilderness:block/grass_blade"}, "elements": []})
    print("grass tufts written")


if __name__ == "__main__":
    main(sys.argv[1])
