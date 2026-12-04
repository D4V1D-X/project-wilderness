"""Generates entity model geometry (Java LayerDefinitions) and matching fur textures from one spec,
so UV layout and geometry can never drift apart.

Run from the repo root: python3 tools/gen_entities.py
"""
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from texlib import fnoise, rng

ROOT = os.path.join(os.path.dirname(__file__), "..")
TEX = os.path.join(ROOT, "src", "main", "resources", "assets", "wilderness", "textures", "entity")
JAVA = os.path.join(ROOT, "src", "client", "java", "com", "projectwilderness", "client", "model")
os.makedirs(TEX, exist_ok=True)
os.makedirs(JAVA, exist_ok=True)

# part: (name, parent, pivot(x,y,z), rotation(x,y,z), [cubes: (origin(x,y,z), size(w,h,d), colour_key)])
DEER = {
    "tex": (128, 64),
    "parts": [
        ("body", "root", (0, 10, 0), (0, 0, 0), [((-3.5, -3.5, -8.5), (7, 8, 17), "coat")]),
        ("neck", "body", (0, -2, -7), (0.55, 0, 0), [((-1.5, -9, -2.5), (3, 10, 4), "coat")]),
        ("head", "neck", (0, -8.5, 0), (-0.55, 0, 0), [((-2, -3, -5), (4, 4, 6), "coat"), ((-1.5, -1.6, -8), (3, 2.6, 3), "snout")]),
        ("ear_left", "head", (1.8, -2.6, -1), (0, 0, -0.6), [((0, -0.5, -0.5), (3, 1, 2), "coat")]),
        ("ear_right", "head", (-1.8, -2.6, -1), (0, 0, 0.6), [((-3, -0.5, -0.5), (3, 1, 2), "coat")]),
        ("antler_left", "head", (1.2, -2.8, -0.5), (-0.3, 0, 0.35), [((-0.5, -6, -0.5), (1, 6, 1), "antler"), ((-0.5, -4, -3), (1, 1, 3), "antler"),
                                                                      ((-0.5, -7, 0.5), (1, 1, 2), "antler")]),
        ("antler_right", "head", (-1.2, -2.8, -0.5), (-0.3, 0, -0.35), [((-0.5, -6, -0.5), (1, 6, 1), "antler"), ((-0.5, -4, -3), (1, 1, 3), "antler"),
                                                                         ((-0.5, -7, 0.5), (1, 1, 2), "antler")]),
        ("tail", "body", (0, -3, 8.5), (0.6, 0, 0), [((-1, 0, -0.5), (2, 4, 1), "tail")]),
        ("leg_front_left", "root", (2, 13, -6), (0, 0, 0), [((-1, 0, -1), (2, 11, 2), "leg")]),
        ("leg_front_right", "root", (-2, 13, -6), (0, 0, 0), [((-1, 0, -1), (2, 11, 2), "leg")]),
        ("leg_back_left", "root", (2, 13, 6.5), (0, 0, 0), [((-1, 0, -1.5), (2, 11, 3), "leg")]),
        ("leg_back_right", "root", (-2, 13, 6.5), (0, 0, 0), [((-1, 0, -1.5), (2, 11, 3), "leg")]),
    ],
    "colors": {"coat": ((150, 102, 62), (118, 78, 46), (205, 180, 150)), "snout": ((90, 66, 50), (60, 44, 36), (150, 130, 110)),
               "antler": ((196, 178, 150), (160, 140, 112), (210, 196, 170)), "tail": ((140, 96, 58), (110, 74, 44), (240, 236, 228)),
               "leg": ((122, 84, 52), (96, 66, 42), (150, 120, 96))},
}

BEAR = {
    "tex": (128, 128),
    "parts": [
        ("body", "root", (0, 9, 0), (0, 0, 0), [((-6, -5, -11), (12, 11, 22), "fur"), ((-5, -7, -9), (10, 3, 8), "fur")]),
        ("head", "body", (0, -2, -11), (0, 0, 0), [((-4, -4, -7), (8, 8, 7), "fur"), ((-2.5, 0, -10), (5, 3.5, 3), "snout"),
                                                    ((-3.8, -6, -3), (2.5, 2.5, 1), "fur"), ((1.3, -6, -3), (2.5, 2.5, 1), "fur")]),
        ("leg_front_left", "root", (3.5, 13, -7), (0, 0, 0), [((-2, 0, -2), (4.5, 11, 4.5), "leg")]),
        ("leg_front_right", "root", (-3.5, 13, -7), (0, 0, 0), [((-2.5, 0, -2), (4.5, 11, 4.5), "leg")]),
        ("leg_back_left", "root", (3.5, 13, 8), (0, 0, 0), [((-2, 0, -2), (4.5, 11, 4.5), "leg")]),
        ("leg_back_right", "root", (-3.5, 13, 8), (0, 0, 0), [((-2.5, 0, -2), (4.5, 11, 4.5), "leg")]),
    ],
    "colors": {"fur": ((84, 58, 38), (58, 40, 28), (102, 74, 50)), "snout": ((120, 96, 72), (80, 62, 48), (140, 116, 90)),
               "leg": ((64, 44, 30), (44, 30, 22), (76, 54, 38))},
}


def cube_area(size):
    w, h, d = [int(np.ceil(v)) for v in size]
    return 2 * (w + d), h + d


def pack(spec):
    """Simple shelf packer: assigns texOffs to every cube."""
    W, H = spec["tex"]
    x = y = shelf = 0
    out = []
    for name, parent, pivot, rot, cubes in spec["parts"]:
        offs = []
        for (o, s, ck) in cubes:
            aw, ah = cube_area(s)
            if x + aw > W:
                x, y = 0, y + shelf
                shelf = 0
            if y + ah > H:
                raise SystemExit(f"texture too small for {name}")
            offs.append((x, y))
            x += aw
            shelf = max(shelf, ah)
        out.append(offs)
    return out


def paint(spec, offsets, path, seed):
    W, H = spec["tex"]
    img = np.zeros((H, W, 4), dtype=np.float64)
    fur = fnoise(max(W, H), 1.2, aniso=(1.0, 2.5), seed=seed)[:H, :W]
    fine = fnoise(max(W, H), 0.6, seed=seed + 1)[:H, :W]
    for (name, parent, pivot, rot, cubes), offs in zip(spec["parts"], offsets):
        for (o, s, ck), (u, v) in zip(cubes, offs):
            w, h, d = [int(np.ceil(val)) for val in s]
            base, dark, belly = [np.array(c, dtype=np.float64) for c in spec["colors"][ck]]
            # box UV layout: top (u+d, v) w x d, bottom (u+d+w, v) w x d; sides row at v+d: east d, north w, west d, south w
            faces = {
                "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
                "east": (u, v + d, d, h), "north": (u + d, v + d, w, h), "west": (u + d + w, v + d, d, h), "south": (u + 2 * d + w, v + d, w, h),
            }
            for fname, (fx, fy, fw, fh) in faces.items():
                if fw <= 0 or fh <= 0:
                    continue
                for yy in range(fh):
                    t = yy / max(1, fh - 1)
                    if fname == "top":
                        col = dark * 0.6 + base * 0.4
                    elif fname == "bottom":
                        col = belly
                    else:
                        # darker spine at the top of each side, lighter belly near the bottom
                        col = dark * (1 - t) * 0.5 + base * 0.5 + (belly - base) * max(0, t - 0.65) * 1.6 if ck != "leg" else base * (1 - t * 0.35) + dark * t * 0.35
                    for xx in range(fw):
                        px, py = fx + xx, fy + yy
                        if 0 <= px < W and 0 <= py < H:
                            n = 0.82 + 0.3 * fur[py, px] + 0.12 * (fine[py, px] - 0.5)
                            img[py, px, :3] = np.clip(col * n, 0, 255)
                            img[py, px, 3] = 255
            if ck == "tail":
                # white underside of the deer tail
                fx, fy, fw, fh = faces["north"]
                img[fy:fy + fh, fx:fx + fw, :3] = [236, 232, 224]
    # eyes and nose for heads
    Image.fromarray(img.astype(np.uint8), "RGBA").save(path)


def fmt(v):
    return f"{v:.3f}f"


def java_model(cls, spec, offsets, animate):
    lines = []
    lines.append("package com.projectwilderness.client.model;\n")
    lines.append("import net.minecraft.client.model.HierarchicalModel;")
    lines.append("import net.minecraft.client.model.geom.ModelPart;")
    lines.append("import net.minecraft.client.model.geom.PartPose;")
    lines.append("import net.minecraft.client.model.geom.builders.CubeListBuilder;")
    lines.append("import net.minecraft.client.model.geom.builders.LayerDefinition;")
    lines.append("import net.minecraft.client.model.geom.builders.MeshDefinition;")
    lines.append("import net.minecraft.client.model.geom.builders.PartDefinition;")
    lines.append("import net.minecraft.util.Mth;")
    lines.append(f"import com.projectwilderness.entity.{cls}Entity;\n")
    lines.append(f"/** Generated by tools/gen_entities.py - geometry and UVs match textures/entity/{cls.lower()}.png. */")
    lines.append(f"public class {cls}Model extends HierarchicalModel<{cls}Entity> {{")
    lines.append("    private final ModelPart root;")
    for name, *_ in spec["parts"]:
        lines.append(f"    final ModelPart {camel(name)};")
    lines.append("")
    lines.append(f"    public {cls}Model(ModelPart root) {{")
    lines.append("        this.root = root;")
    paths = {"root": "root"}
    for name, parent, *_ in spec["parts"]:
        paths[name] = f"{paths[parent]}.getChild(\"{name}\")"
        lines.append(f"        this.{camel(name)} = {paths[name]};")
    lines.append("    }\n")
    lines.append("    public static LayerDefinition createBodyLayer() {")
    lines.append("        MeshDefinition mesh = new MeshDefinition();")
    lines.append("        PartDefinition root = mesh.getRoot();")
    for (name, parent, pivot, rot, cubes), offs in zip(spec["parts"], offsets):
        b = "CubeListBuilder.create()"
        for (o, s, ck), (u, v) in zip(cubes, offs):
            b += f".texOffs({u}, {v}).addBox({fmt(o[0])}, {fmt(o[1])}, {fmt(o[2])}, {fmt(s[0])}, {fmt(s[1])}, {fmt(s[2])})"
        pv = f"PartPose.offsetAndRotation({fmt(pivot[0])}, {fmt(pivot[1])}, {fmt(pivot[2])}, {fmt(rot[0])}, {fmt(rot[1])}, {fmt(rot[2])})"
        lines.append(f"        PartDefinition {camel(name)} = {camel(parent) if parent != 'root' else 'root'}.addOrReplaceChild(\"{name}\", {b}, {pv});")
    W, H = spec["tex"]
    lines.append(f"        return LayerDefinition.create(mesh, {W}, {H});")
    lines.append("    }\n")
    lines.append("    @Override")
    lines.append("    public ModelPart root() {")
    lines.append("        return root;")
    lines.append("    }\n")
    lines.append(animate)
    lines.append("}")
    with open(os.path.join(JAVA, f"{cls}Model.java"), "w") as f:
        f.write("\n".join(lines) + "\n")


def camel(n):
    p = n.split("_")
    return p[0] + "".join(x.capitalize() for x in p[1:])


DEER_ANIM = """    @Override
    public void setupAnim(DeerEntity e, float limbSwing, float limbSwingAmount, float age, float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        boolean stag = e.isStag();
        antlerLeft.visible = stag;
        antlerRight.visible = stag;
        float sleep = e.sleepAmount(age - e.tickCount);
        float graze = e.grazeAmount(age - e.tickCount);
        // gait: diagonal pairs, longer stride when running
        float speed = 0.75f;
        float swing = Mth.cos(limbSwing * speed) * 1.1f * limbSwingAmount;
        float swing2 = Mth.cos(limbSwing * speed + Mth.PI) * 1.1f * limbSwingAmount;
        legFrontLeft.xRot = swing;
        legBackRight.xRot = swing * 0.9f;
        legFrontRight.xRot = swing2;
        legBackLeft.xRot = swing2 * 0.9f;
        body.y += Mth.abs(Mth.sin(limbSwing * speed)) * -0.8f * limbSwingAmount;
        // breathing
        body.y += Mth.sin(age * 0.08f) * 0.12f;
        // head look + graze
        neck.yRot = netHeadYaw * Mth.DEG_TO_RAD * 0.5f;
        head.xRot += headPitch * Mth.DEG_TO_RAD * 0.5f;
        neck.xRot += graze * 1.45f;
        head.xRot += graze * 0.3f;
        // ears flick now and then, tail swishes
        float flick = Mth.sin(age * 0.6f) > 0.97f ? 0.5f : 0f;
        earLeft.zRot -= flick;
        earRight.zRot += Mth.sin(age * 0.53f + 1.7f) > 0.97f ? 0.5f : 0f;
        tail.xRot += Mth.sin(age * 0.35f) * 0.15f + limbSwingAmount * 0.7f;
        // lying down
        if (sleep > 0f) {
            body.y += 7.5f * sleep;
            neck.y += 7.5f * sleep;
            neck.xRot -= 0.4f * sleep;
            for (ModelPart leg : new ModelPart[]{legFrontLeft, legFrontRight, legBackLeft, legBackRight}) {
                leg.y += 8.5f * sleep;
                leg.xRot = Mth.lerp(sleep, leg.xRot, leg == legFrontLeft || leg == legFrontRight ? -1.5f : 1.5f);
            }
        }
    }
"""

BEAR_ANIM = """    @Override
    public void setupAnim(BearEntity e, float limbSwing, float limbSwingAmount, float age, float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        float speed = 0.55f;
        float swing = Mth.cos(limbSwing * speed) * 0.9f * limbSwingAmount;
        float swing2 = Mth.cos(limbSwing * speed + Mth.PI) * 0.9f * limbSwingAmount;
        legFrontLeft.xRot = swing;
        legBackRight.xRot = swing;
        legFrontRight.xRot = swing2;
        legBackLeft.xRot = swing2;
        // heavy rolling gait
        body.zRot = Mth.sin(limbSwing * speed) * 0.06f * limbSwingAmount;
        body.y += Mth.sin(age * 0.06f) * 0.15f;
        head.yRot = netHeadYaw * Mth.DEG_TO_RAD * 0.7f;
        head.xRot = headPitch * Mth.DEG_TO_RAD * 0.6f + Mth.sin(age * 0.05f) * 0.05f;
        float rear = e.rearAmount(age - e.tickCount);
        if (rear > 0f) {
            // stands up on the hind legs when threatening
            body.xRot = -1.0f * rear;
            body.y -= 6f * rear;
            body.z += 4f * rear;
            legFrontLeft.y -= 10f * rear;
            legFrontRight.y -= 10f * rear;
            legFrontLeft.z += 8f * rear;
            legFrontRight.z += 8f * rear;
            legFrontLeft.xRot = -0.9f * rear + Mth.sin(age * 0.4f) * 0.2f * rear;
            legFrontRight.xRot = -0.9f * rear - Mth.sin(age * 0.4f) * 0.2f * rear;
            head.xRot += 0.9f * rear;
        }
        float sleep = e.sleepAmount(age - e.tickCount);
        if (sleep > 0f) {
            body.y += 6f * sleep;
            for (ModelPart leg : new ModelPart[]{legFrontLeft, legFrontRight, legBackLeft, legBackRight}) {
                leg.y += 7f * sleep;
                leg.xRot = Mth.lerp(sleep, leg.xRot, leg == legFrontLeft || leg == legFrontRight ? -1.45f : 1.45f);
            }
            head.xRot += 0.35f * sleep;
        }
    }
"""


def main():
    for cls, spec, anim, seed in (("Deer", DEER, DEER_ANIM, 11), ("Bear", BEAR, BEAR_ANIM, 12)):
        offs = pack(spec)
        paint(spec, offs, os.path.join(TEX, cls.lower() + ".png"), seed)
        java_model(cls, spec, offs, anim)
        print("generated", cls)


if __name__ == "__main__":
    main()
