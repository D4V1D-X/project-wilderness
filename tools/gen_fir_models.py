"""Converts "Realistic fir trees pack (LODS, gameready)" by LOLIPOP (CC BY 4.0, Sketchfab) into
Project Wilderness assets.

Each tree/LOD is transformed to Y-up block units, scaled to Minecraft proportions, and sliced into
1-block-high layers by triangle centroid. Every layer becomes the model of one trunk-column block,
so chunk culling, lighting and shadows stay correct for 15-block-tall meshes.

Usage: python3 tools/gen_fir_models.py path/to/realistic_fir_trees_pack_lods_gameready.glb
Outputs:
  assets/wilderness/meshes/fir_<tree>_lod<l>.bin    (binary slice meshes, read by FirModelPlugin)
  assets/wilderness/textures/block/fir_bark*.png, fir_branches*.png (+ LabPBR _n/_s)
  assets/wilderness/blockstates/fir_tree_<tree>.json
  src/main/java/.../tree/FirTreeData.java           (slice counts + trunk radii for collision)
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
ROOT = os.path.join(HERE, "..")
RES = os.path.join(ROOT, "src", "main", "resources", "assets", "wilderness")
JAVA = os.path.join(ROOT, "src", "main", "java", "com", "projectwilderness", "tree", "FirTreeData.java")

# tree index -> (node name, size class, scale to blocks)
TREES = [
    ("Large tree_1", "large", 1.6), ("Large tree_2", "large", 1.6), ("Large tree_3", "large", 1.6),
    ("Medium tree_1", "medium", 1.5), ("Medium tree_2", "medium", 1.5), ("Medium tree_3", "medium", 1.5),
    ("Small tree_1", "small", 1.3), ("Small tree_2", "small", 1.3), ("Small tree_3", "small", 1.3),
]
LODS = 4  # LOD3 = billboard cards with a per-tree texture
SINK = 0.15  # push the trunk slightly into the ground


def load_glb(path):
    d = open(path, "rb").read()
    jl, _ = struct.unpack("<II", d[12:20])
    js = json.loads(d[20:20 + jl])
    off = 20 + jl
    bl, _ = struct.unpack("<II", d[off:off + 8])
    return js, d[off + 8:off + 8 + bl]


def accessor(js, B, i):
    a = js["accessors"][i]
    bv = js["bufferViews"][a["bufferView"]]
    comp = {5126: "<f4", 5125: "<u4", 5123: "<u2", 5121: "u1"}[a["componentType"]]
    nc = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}[a["type"]]
    offset = bv.get("byteOffset", 0) + a.get("byteOffset", 0)
    stride = bv.get("byteStride", 0)
    itemsize = np.dtype(comp).itemsize * nc
    if stride and stride != itemsize:
        raw = np.frombuffer(B, dtype=np.uint8, count=stride * a["count"], offset=offset).reshape(a["count"], stride)[:, :itemsize]
        arr = np.frombuffer(raw.tobytes(), dtype=comp)
    else:
        arr = np.frombuffer(B, dtype=comp, count=a["count"] * nc, offset=offset)
    return arr.reshape(-1, nc).astype(np.float64) if nc > 1 else arr.astype(np.int64)


def node_matrix(n):
    if "matrix" in n:
        return np.array(n["matrix"], dtype=np.float64).reshape(4, 4).T
    m = np.eye(4)
    if "scale" in n:
        m = np.diag(list(n["scale"]) + [1.0]) @ m
    if "rotation" in n:
        x, y, z, w = n["rotation"]
        r = np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                      [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                      [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])
        rm = np.eye(4)
        rm[:3, :3] = r
        m = rm @ m
    if "translation" in n:
        t = np.eye(4)
        t[:3, 3] = n["translation"]
        m = t @ m
    return m


def collect(js, B):
    """Returns {node name: world matrix} and a list of (node index, world matrix) for meshes."""
    world = {}
    parents = {}
    for i, n in enumerate(js["nodes"]):
        for c in n.get("children", []):
            parents[c] = i

    def wm(i):
        if i in world:
            return world[i]
        m = node_matrix(js["nodes"][i])
        if i in parents:
            m = wm(parents[i]) @ m
        world[i] = m
        return m

    for i in range(len(js["nodes"])):
        wm(i)
    return world, parents


def tree_meshes(js, world, parents, tree_name, lod):
    """(material, positions, normals, uvs, indices) for one tree at one LOD (bark + branches)."""
    out = []
    for i, n in enumerate(js["nodes"]):
        if "mesh" not in n or f"_LOD{lod}_" not in n["name"]:
            continue
        # walk up to find the tree root name
        p = i
        while p in parents and js["nodes"][p]["name"] != tree_name:
            p = parents[p]
        if js["nodes"][p]["name"] != tree_name:
            continue
        out.append((i, world[i]))
    return out


def clip_axis(poly, axis, k, keep_below):
    """Sutherland-Hodgman clip of a polygon (list of attribute vectors) against uv[axis] = k."""
    out = []
    n = len(poly)
    for i in range(n):
        a, b = poly[i], poly[(i + 1) % n]
        da, db = a[3 + axis] - k, b[3 + axis] - k
        ina, inb = (da <= 0) if keep_below else (da >= 0), (db <= 0) if keep_below else (db >= 0)
        if ina:
            out.append(a)
        if ina != inb:
            t = da / (da - db)
            out.append(a + (b - a) * t)
    return out


def split_uv_tiles(attrs):
    """Split one triangle (3 x [x,y,z,u,v,nx,ny,nz]) so every piece lies in a single UV tile,
    then shift each piece's UVs into [0,1]. Returns a list of triangles."""
    polys = [list(attrs)]
    for axis in (0, 1):
        nxt = []
        for poly in polys:
            vals = [q[3 + axis] for q in poly]
            lo, hi = math.floor(min(vals) + 1e-6), math.ceil(max(vals) - 1e-6)
            rest = poly
            for k in range(lo + 1, hi):
                below = clip_axis(rest, axis, k, True)
                rest = clip_axis(rest, axis, k, False)
                if len(below) >= 3:
                    nxt.append(below)
                if len(rest) < 3:
                    break
            if len(rest) >= 3:
                nxt.append(rest)
        polys = nxt
    tris = []
    for poly in polys:
        poly = [q.copy() for q in poly]
        cu = math.floor(np.mean([q[3] for q in poly]))
        cv = math.floor(np.mean([q[4] for q in poly]))
        for q in poly:
            q[3] = min(1.0, max(0.0, q[3] - cu))
            q[4] = min(1.0, max(0.0, q[4] - cv))
        for i in range(1, len(poly) - 1):
            tris.append(np.array([poly[0], poly[i], poly[i + 1]]))
    return tris


def main(path):
    js, B = load_glb(path)
    world, parents = collect(js, B)
    os.makedirs(os.path.join(RES, "meshes"), exist_ok=True)
    os.makedirs(os.path.join(RES, "blockstates"), exist_ok=True)
    os.makedirs(os.path.join(RES, "textures", "block"), exist_ok=True)
    mat_names = [m["name"] for m in js["materials"]]
    java_slices = []
    java_radii = []
    java_sizes = []
    billboard_mats = {}

    for ti, (name, size, scale) in enumerate(TREES):
        slices_for_tree = None
        radii = None
        for lod in range(LODS):
            tris = []  # (mat, p0,p1,p2, n0..., uv0...)
            all_pos = []
            parts = tree_meshes(js, world, parents, name, lod)
            if not parts:
                raise SystemExit(f"no meshes for {name} LOD{lod}")
            mesh_data = []
            for ni, m in parts:
                node = js["nodes"][ni]
                for prim in js["meshes"][node["mesh"]]["primitives"]:
                    mat = mat_names[prim["material"]]
                    pos = accessor(js, B, prim["attributes"]["POSITION"])
                    nor = accessor(js, B, prim["attributes"]["NORMAL"])
                    uv = accessor(js, B, prim["attributes"]["TEXCOORD_0"])
                    idx = accessor(js, B, prim["indices"]).reshape(-1, 3)
                    hp = np.c_[pos, np.ones(len(pos))] @ m.T
                    pw = hp[:, :3]
                    nm = np.linalg.inv(m[:3, :3]).T
                    nw = nor @ nm.T
                    nw /= np.linalg.norm(nw, axis=1, keepdims=True) + 1e-9
                    mesh_data.append((mat, pw, nw, uv, idx))
                    all_pos.append(pw)
            P = np.concatenate(all_pos)
            # base: lowest bark vertices define the trunk centre
            ymin = P[:, 1].min()
            barks = [pw for mat, pw, *_ in mesh_data if mat == "Bark_Mat"]
            ref = np.concatenate(barks) if barks else P
            low = ref[ref[:, 1] < ymin + 0.3]
            cx, cz = low[:, 0].mean(), low[:, 2].mean()
            # each LOD sits at its own spot in the source scene: centre every LOD on its own trunk
            bx, by, bz = cx, ymin, cz
            buf = io.BytesIO()
            slices = {}
            for mat, pw, nw, uv, idx in mesh_data:
                q = (pw - np.array([bx, by, bz])) * scale
                q[:, 1] -= SINK
                q[:, 0] += 0.5
                q[:, 2] += 0.5
                matid = 0 if mat == "Bark_Mat" else (2 if mat.endswith("Billboard_Mat") else 1)
                if matid == 2:
                    billboard_mats[ti] = mat
                for tri in idx:
                    attrs = np.c_[q[tri], uv[tri], nw[tri]]
                    pieces = split_uv_tiles(attrs) if matid == 0 else [attrs]
                    for pc in pieces:
                        v = pc[:, 0:3]
                        cy = v[:, 1].mean()
                        k = max(0, int(math.floor(cy)))
                        slices.setdefault(k, []).append((matid, v - np.array([0, k, 0]), pc[:, 5:8], pc[:, 3:5]))
            nslices = max(slices) + 1
            if lod == 0:
                slices_for_tree = nslices
                # trunk radius per slice (for collision), from LOD0 bark
                radii = []
                for k in range(nslices):
                    pts = [v for (mid, v, _, _) in slices.get(k, []) if mid == 0]
                    if pts:
                        a = np.concatenate(pts)
                        r = np.sqrt((a[:, 0] - 0.5) ** 2 + (a[:, 2] - 0.5) ** 2)
                        radii.append(float(min(0.42, max(0.08, np.percentile(r, 8)))))
                    else:
                        radii.append(0.0)
            nslices = max(nslices, slices_for_tree)
            buf.write(struct.pack(">4sHH", b"WFIR", 1, nslices))
            count = 0
            for k in range(nslices):
                lst = slices.get(k, [])
                buf.write(struct.pack(">I", len(lst)))
                for matid, v, n, uv in lst:
                    buf.write(struct.pack(">B", matid))
                    for j in range(3):
                        buf.write(np.array(v[j], dtype=">f2").tobytes())
                        buf.write(np.array(uv[j], dtype=">f2").tobytes())
                        nn = np.clip(np.round(n[j] * 127), -127, 127).astype(np.int8)
                        buf.write(nn.tobytes())
                    count += 1
            with open(os.path.join(RES, "meshes", f"fir_{ti}_lod{lod}.bin"), "wb") as f:
                f.write(buf.getvalue())
            print(f"tree {ti} ({name}) LOD{lod}: {count} tris, {nslices} slices, height {P[:, 1].max() - ymin:.2f}m x{scale}")
        java_slices.append(slices_for_tree)
        java_radii.append(radii)
        java_sizes.append(size)
        # blockstate: one model per slice, resolved at runtime by FirModelPlugin
        write_json(os.path.join(RES, "blockstates", f"fir_tree_{ti}.json"), {
            "variants": {f"rot={r},slice={k}": {"model": f"wilderness:block/fir_tree_{ti}_s{k}", "y": r * 90}
                         for k in range(16) for r in range(4)}})

    # ---- textures ----
    tex = {}
    for i, t in enumerate(js["textures"]):
        im = js["images"][t["source"]]
        bv = js["bufferViews"][im["bufferView"]]
        tex[i] = Image.open(io.BytesIO(B[bv.get("byteOffset", 0):bv.get("byteOffset", 0) + bv["byteLength"]]))
    mats = {m["name"]: m for m in js["materials"]}

    def export(matname, out, size, sss):
        m = mats[matname]
        base = tex[m["pbrMetallicRoughness"]["baseColorTexture"]["index"]].convert("RGBA").resize(size, Image.LANCZOS)
        a = np.array(base)
        if matname == "Bark_Mat":
            a[..., 3] = 255
        else:
            a[..., 3] = np.where(a[..., 3] > 110, 255, 0)
        mask = a[..., 3]
        Image.fromarray(a, "RGBA").save(os.path.join(RES, "textures", "block", out + ".png"), optimize=True)
        if "normalTexture" in m:
            nrm = np.array(tex[m["normalTexture"]["index"]].convert("RGB").resize(size, Image.LANCZOS)).astype(np.float64)
        else:
            nrm = np.dstack([np.full(mask.shape, 128.0), np.full(mask.shape, 128.0), np.full(mask.shape, 255.0)])
        mrt = m["pbrMetallicRoughness"].get("metallicRoughnessTexture")
        if mrt is not None:
            rough = np.array(tex[mrt["index"]].convert("RGB").resize(size, Image.LANCZOS)).astype(np.float64)[..., 1] / 255.0
        else:
            rough = np.full(mask.shape, 0.85)
        # LabPBR: RG normal, B = AO, A = height (use roughness-inverted luminance as a mild height)
        lum = a[..., :3].mean(axis=2) / 255.0
        n_out = np.dstack([nrm[..., 0], nrm[..., 1], np.full(mask.shape, 255.0), np.where(mask > 0, 40 + lum * 215, 0)])
        Image.fromarray(n_out.astype(np.uint8), "RGBA").save(os.path.join(RES, "textures", "block", out + "_n.png"), optimize=True)
        s_out = np.dstack([(1 - rough) * 255, np.full(mask.shape, 10.0), np.full(mask.shape, float(sss)), np.where(mask > 0, 255, 0)])
        Image.fromarray(s_out.astype(np.uint8), "RGBA").save(os.path.join(RES, "textures", "block", out + "_s.png"), optimize=True)

    for ti, mat in billboard_mats.items():
        export(mat, f"fir_billboard_{ti}", (256, 512) if TREES[ti][1] == "large" else (256, 256), 170)
    export("Bark_Mat", "fir_bark", (512, 1024), 40)
    export("Brunches_Mat", "fir_branches", (2048, 2048), 190)

    # ---- Java data ----
    with open(JAVA, "w") as f:
        f.write("package com.projectwilderness.tree;\n\n")
        f.write("/** Generated by tools/gen_fir_models.py from the fir tree pack by LOLIPOP (CC BY 4.0). */\n")
        f.write("public final class FirTreeData {\n    private FirTreeData() {\n    }\n\n")
        f.write(f"    public static final int TREES = {len(TREES)};\n")
        f.write("    public static final int LODS = 4;\n")
        f.write("    /** Number of 1-block slices per tree. */\n")
        f.write("    public static final int[] SLICES = {" + ", ".join(str(s) for s in java_slices) + "};\n")
        f.write("    /** 0 = large, 1 = medium, 2 = small */\n")
        f.write("    public static final int[] SIZE = {" + ", ".join({"large": "0", "medium": "1", "small": "2"}[s] for s in java_sizes) + "};\n")
        f.write("    /** Trunk radius (blocks) per slice, for collision. */\n")
        f.write("    public static final float[][] TRUNK_RADIUS = {\n")
        for r in java_radii:
            f.write("            {" + ", ".join(f"{x:.3f}f" for x in r) + "},\n")
        f.write("    };\n}\n")
    print("wrote", JAVA)


def write_json(p, o):
    with open(p, "w") as f:
        json.dump(o, f, indent=2)


if __name__ == "__main__":
    main(sys.argv[1])
