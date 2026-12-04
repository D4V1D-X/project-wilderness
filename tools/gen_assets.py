"""Generates blockstates, models, item models, loot tables, tags, recipes, worldgen JSON and lang.

Run from the repo root:  python3 tools/gen_assets.py
"""
import json
import os
import shutil

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
A = os.path.join(ROOT, "assets", "wilderness")
AM = os.path.join(ROOT, "assets", "minecraft")
D = os.path.join(ROOT, "data", "wilderness")
DM = os.path.join(ROOT, "data", "minecraft")

SPECIES = ["oak", "birch", "maple", "pine", "spruce", "cedar", "redwood", "dead"]
FOLIAGE = [s for s in SPECIES if s != "dead"]
DIRS = ["north", "east", "south", "west", "up", "down"]

LANG = {"itemGroup.wilderness": "Project Wilderness"}


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)


def title(name):
    return " ".join(w.capitalize() for w in name.split("_"))


def clean():
    for p in [os.path.join(A, "blockstates"), os.path.join(A, "models"), os.path.join(D, "loot_table"),
              os.path.join(D, "recipe"), os.path.join(D, "worldgen"), os.path.join(DM, "tags")]:
        shutil.rmtree(p, ignore_errors=True)


# --------------------------------------------------------------------------------------------
# Model builders
# --------------------------------------------------------------------------------------------

def face(tex, uv=None, cull=None, tint=None):
    f = {"texture": tex}
    if uv:
        f["uv"] = uv
    if cull:
        f["cullface"] = cull
    if tint is not None:
        f["tintindex"] = tint
    return f


def branch_templates():
    """Square-section branch pieces for radius 1..7 px: a core cube and one arm per direction."""
    for r in range(1, 8):
        lo, hi = 8 - r, 8 + r
        core = {"parent": "minecraft:block/block", "textures": {"particle": "#bark"},
                "elements": [{"from": [lo, lo, lo], "to": [hi, hi, hi],
                              "faces": {d: face("#bark") for d in DIRS}}]}
        write(f"{A}/models/block/template/branch_core_r{r}.json", core)
        arms = {
            "up": ([lo, hi, lo], [hi, 16, hi], ["north", "east", "south", "west"]),
            "down": ([lo, 0, lo], [hi, lo, hi], ["north", "east", "south", "west"]),
            "north": ([lo, lo, 0], [hi, hi, lo], ["east", "west", "up", "down"]),
            "south": ([lo, lo, hi], [hi, hi, 16], ["east", "west", "up", "down"]),
            "west": ([0, lo, lo], [lo, hi, hi], ["north", "south", "up", "down"]),
            "east": ([hi, lo, lo], [16, hi, hi], ["north", "south", "up", "down"]),
        }
        for d, (f, t, faces) in arms.items():
            el = {"from": f, "to": t, "faces": {fd: face("#bark") for fd in faces}}
            write(f"{A}/models/block/template/branch_arm_{d}_r{r}.json",
                  {"parent": "minecraft:block/block", "textures": {"particle": "#bark"}, "elements": [el]})


def leaf_templates():
    """Leaf clusters: a gappy shell plus crossed planes that overhang the block by 3px so canopies look soft."""
    def plane(axis_angle, y0=0, y1=16, ext=4, tilt=None):
        el = {"from": [-ext, y0, 8], "to": [16 + ext, y1, 8],
              "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": axis_angle, "rescale": False},
              "shade": True,
              "faces": {"north": face("#leaves", [0, 0, 16, 16]), "south": face("#leaves", [0, 0, 16, 16])}}
        if tilt is not None:
            el["rotation"] = {"origin": [8, 8, 8], "axis": "x", "angle": tilt, "rescale": False}
            el["from"] = [-ext, 8, -ext]
            el["to"] = [16 + ext, 8, 16 + ext]
            el["faces"] = {"up": face("#leaves", [0, 0, 16, 16]), "down": face("#leaves", [0, 0, 16, 16])}
        return el

    shell = {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {d: face("#leaves") for d in DIRS}}
    variants = {
        # no cube shell: only crossed and tilted leaf cards, so foliage never reads as a cube
        "leaf_cluster_a": [plane(45), plane(-45), plane(22.5, 1, 15), plane(0, tilt=22.5), plane(0, tilt=-22.5)],
        "leaf_cluster_b": [plane(22.5, -2, 17), plane(-45, 0, 18), plane(-22.5, 2, 16), plane(0, tilt=-22.5), plane(0, tilt=22.5, ext=5)],
        "leaf_cluster_c": [plane(45, 1, 19), plane(-45, -3, 15), plane(0, 0, 16), plane(0, tilt=22.5, ext=4), plane(0, tilt=-22.5, ext=3)],
    }
    for name, els in variants.items():
        write(f"{A}/models/block/template/{name}.json",
              {"parent": "minecraft:block/block", "ambientocclusion": True,
               "textures": {"particle": "#leaves"}, "elements": els})
    # dense undergrowth bush: planes only, slightly lower than a block
    bush = [plane(45, 0, 14, 2), plane(-45, 0, 15, 2), plane(0, 0, 13, 1),
            {"from": [-2, 6, -2], "to": [18, 6, 18], "rotation": {"origin": [8, 8, 8], "axis": "z", "angle": 22.5, "rescale": False},
             "faces": {"up": face("#leaves", [0, 0, 16, 16]), "down": face("#leaves", [0, 0, 16, 16])}}]
    write(f"{A}/models/block/template/bush.json",
          {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"particle": "#leaves"}, "elements": bush})


def rock_models():
    rock = {"parent": "minecraft:block/block", "textures": {"particle": "wilderness:block/mossy_boulder", "rock": "wilderness:block/boulder",
                                                         "moss": "wilderness:block/mossy_boulder"},
            "elements": [
                {"from": [3, 0, 4], "to": [12, 4, 12], "faces": {"north": face("#rock"), "south": face("#rock"), "east": face("#rock"),
                                                                 "west": face("#rock"), "up": face("#moss"), "down": face("#rock")}},
                {"from": [5, 3, 5], "to": [10, 6, 10], "rotation": {"origin": [8, 4, 8], "axis": "y", "angle": 22.5},
                 "faces": {"north": face("#rock"), "south": face("#rock"), "east": face("#rock"), "west": face("#rock"),
                           "up": face("#moss")}},
                {"from": [10, 0, 2], "to": [14, 2, 6], "faces": {"north": face("#rock"), "south": face("#rock"), "east": face("#rock"),
                                                                "west": face("#rock"), "up": face("#rock")}},
            ]}
    write(f"{A}/models/block/small_rock.json", rock)
    pebbles = {"parent": "minecraft:block/block", "textures": {"particle": "wilderness:block/boulder", "p": "wilderness:block/boulder"},
               "elements": []}
    import random
    rnd = random.Random(5)
    for _ in range(9):
        x, z = rnd.randint(1, 13), rnd.randint(1, 13)
        w, d, h = rnd.randint(1, 3), rnd.randint(1, 3), rnd.choice([1, 1, 2])
        pebbles["elements"].append({"from": [x, 0, z], "to": [x + w, h, z + d], "faces": {k: face("#p") for k in DIRS if k != "down"}})
    write(f"{A}/models/block/pebbles.json", pebbles)
    # dry fallen twigs lying on the ground
    twigs = {"parent": "minecraft:block/block", "textures": {"particle": "wilderness:block/dead_bark", "b": "wilderness:block/dead_bark"},
             "elements": [
                 {"from": [1, 0, 7], "to": [15, 1, 8], "rotation": {"origin": [8, 0, 8], "axis": "y", "angle": 22.5},
                  "faces": {k: face("#b") for k in DIRS}},
                 {"from": [3, 0, 3], "to": [4, 1, 13], "rotation": {"origin": [8, 0, 8], "axis": "y", "angle": -22.5},
                  "faces": {k: face("#b") for k in DIRS}},
                 {"from": [6, 0, 10], "to": [13, 1, 11], "rotation": {"origin": [8, 0, 8], "axis": "y", "angle": 45},
                  "faces": {k: face("#b") for k in DIRS}},
                 {"from": [9, 1, 5], "to": [14, 2, 6], "faces": {k: face("#b") for k in DIRS}},
             ]}
    write(f"{A}/models/block/dry_branches.json", twigs)


# --------------------------------------------------------------------------------------------
# Blocks
# --------------------------------------------------------------------------------------------

def item_block(name, model=None):
    write(f"{A}/models/item/{name}.json", {"parent": model or f"wilderness:block/{name}"})


def item_flat(name, tex):
    write(f"{A}/models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": tex}})


def drop_self(name):
    write(f"{D}/loot_table/blocks/{name}.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"wilderness:{name}"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def shears_or_silk():
    return {"condition": "minecraft:any_of", "terms": [
        {"condition": "minecraft:match_tool", "predicate": {"items": "minecraft:shears"}},
        {"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [
            {"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]}


def species_blocks(sp):
    bark = f"wilderness:block/{sp}_bark"
    # ---- log ----
    write(f"{A}/models/block/{sp}_log.json", {"parent": "minecraft:block/cube_column",
                                               "textures": {"end": f"wilderness:block/{sp}_log_top", "side": bark}})
    write(f"{A}/models/block/{sp}_log_horizontal.json", {"parent": "minecraft:block/cube_column_horizontal",
                                                          "textures": {"end": f"wilderness:block/{sp}_log_top", "side": bark}})
    write(f"{A}/blockstates/{sp}_log.json", {"variants": {
        "axis=y": {"model": f"wilderness:block/{sp}_log"},
        "axis=z": {"model": f"wilderness:block/{sp}_log_horizontal", "x": 90},
        "axis=x": {"model": f"wilderness:block/{sp}_log_horizontal", "x": 90, "y": 90}}})
    item_block(f"{sp}_log")
    drop_self(f"{sp}_log")
    LANG[f"block.wilderness.{sp}_log"] = f"{title(sp)} Log"

    # ---- branch (multipart) ----
    parts = []
    for r in range(1, 8):
        write(f"{A}/models/block/{sp}_branch/core_r{r}.json",
              {"parent": f"wilderness:block/template/branch_core_r{r}", "textures": {"bark": bark}})
        parts.append({"when": {"radius": str(r)}, "apply": {"model": f"wilderness:block/{sp}_branch/core_r{r}"}})
        for d in DIRS:
            write(f"{A}/models/block/{sp}_branch/arm_{d}_r{r}.json",
                  {"parent": f"wilderness:block/template/branch_arm_{d}_r{r}", "textures": {"bark": bark}})
            parts.append({"when": {"radius": str(r), d: "true"}, "apply": {"model": f"wilderness:block/{sp}_branch/arm_{d}_r{r}"}})
    write(f"{A}/blockstates/{sp}_branch.json", {"multipart": parts})
    write(f"{A}/models/item/{sp}_branch.json", {"parent": f"wilderness:block/{sp}_branch/core_r5"})
    write(f"{D}/loot_table/blocks/{sp}_branch.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
                   "entries": [{"type": "minecraft:alternatives", "children": [
                       {"type": "minecraft:item", "name": f"wilderness:{sp}_log", "conditions": [
                           {"condition": "minecraft:block_state_property", "block": f"wilderness:{sp}_branch",
                            "properties": {"radius": {"min": "5", "max": "7"}}}]},
                       {"type": "minecraft:item", "name": "minecraft:stick",
                        "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}}]}]}]}]})
    LANG[f"block.wilderness.{sp}_branch"] = f"{title(sp)} Branch"

    # ---- planks ----
    write(f"{A}/models/block/{sp}_planks.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"wilderness:block/{sp}_planks"}})
    write(f"{A}/blockstates/{sp}_planks.json", {"variants": {"": {"model": f"wilderness:block/{sp}_planks"}}})
    item_block(f"{sp}_planks")
    drop_self(f"{sp}_planks")
    LANG[f"block.wilderness.{sp}_planks"] = f"{title(sp)} Planks"
    write(f"{D}/recipe/{sp}_planks.json", {"type": "minecraft:crafting_shapeless", "category": "building", "group": "planks",
                                            "ingredients": [{"item": f"wilderness:{sp}_log"}],
                                            "result": {"id": f"wilderness:{sp}_planks", "count": 4}})

    if sp in FOLIAGE:
        # ---- leaves ----
        tex = f"wilderness:block/{sp}_leaves"
        for v in "abc":
            write(f"{A}/models/block/{sp}_leaves_{v}.json", {"parent": f"wilderness:block/template/leaf_cluster_{v}",
                                                              "textures": {"leaves": tex}})
        variants = []
        for v in "abc":
            for y in (0, 90, 180, 270):
                variants.append({"model": f"wilderness:block/{sp}_leaves_{v}", "y": y})
        write(f"{A}/blockstates/{sp}_leaves.json", {"variants": {"": variants}})
        write(f"{A}/models/item/{sp}_leaves.json", {"parent": f"wilderness:block/{sp}_leaves_a"})
        write(f"{D}/loot_table/blocks/{sp}_leaves.json", {
            "type": "minecraft:block",
            "pools": [
                {"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
                    {"type": "minecraft:item", "name": f"wilderness:{sp}_leaves", "conditions": [shears_or_silk()]},
                    {"type": "minecraft:item", "name": f"wilderness:{sp}_sapling", "conditions": [
                        {"condition": "minecraft:survives_explosion"},
                        {"condition": "minecraft:table_bonus", "enchantment": "minecraft:fortune",
                         "chances": [0.05, 0.0625, 0.083333336, 0.1]}]}]}]},
                {"rolls": 1, "conditions": [{"condition": "minecraft:inverted", "term": shears_or_silk()}],
                 "entries": [{"type": "minecraft:item", "name": "minecraft:stick",
                              "conditions": [{"condition": "minecraft:table_bonus", "enchantment": "minecraft:fortune",
                                              "chances": [0.02, 0.022222223, 0.025, 0.033333335, 0.1]}]}]}]})
        LANG[f"block.wilderness.{sp}_leaves"] = f"{title(sp)} Foliage"
        # ---- sapling ----
        write(f"{A}/models/block/{sp}_sapling.json", {"parent": "minecraft:block/cross", "textures": {"cross": f"wilderness:block/{sp}_sapling"}})
        write(f"{A}/blockstates/{sp}_sapling.json", {"variants": {f"stage={i}": {"model": f"wilderness:block/{sp}_sapling"} for i in range(3)}})
        item_flat(f"{sp}_sapling", f"wilderness:block/{sp}_sapling")
        drop_self(f"{sp}_sapling")
        LANG[f"block.wilderness.{sp}_sapling"] = f"{title(sp)} Sapling"


def simple_cube(name, tex=None, lang=None, random_rot=True):
    tex = tex or f"wilderness:block/{name}"
    write(f"{A}/models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": tex}})
    if random_rot:
        write(f"{A}/blockstates/{name}.json", {"variants": {"": [{"model": f"wilderness:block/{name}", "y": y} for y in (0, 90, 180, 270)]}})
    else:
        write(f"{A}/blockstates/{name}.json", {"variants": {"": {"model": f"wilderness:block/{name}"}}})
    item_block(name)
    drop_self(name)
    LANG[f"block.wilderness.{name}"] = lang or title(name)


def floor_block(name, top, lang):
    write(f"{A}/models/block/{name}.json", {"parent": "minecraft:block/cube_bottom_top",
                                             "textures": {"top": f"wilderness:block/{top}", "bottom": "minecraft:block/dirt",
                                                          "side": "minecraft:block/dirt"}})
    write(f"{A}/blockstates/{name}.json", {"variants": {"": [{"model": f"wilderness:block/{name}", "y": y} for y in (0, 90, 180, 270)]}})
    item_block(name)
    LANG[f"block.wilderness.{name}"] = lang
    # drops dirt unless silk touch, like podzol
    write(f"{D}/loot_table/blocks/{name}.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
                   "entries": [{"type": "minecraft:alternatives", "children": [
                       {"type": "minecraft:item", "name": f"wilderness:{name}", "conditions": [
                           {"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [
                               {"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]},
                       {"type": "minecraft:item", "name": "minecraft:dirt"}]}]}]})


def carpet(name, tex, lang):
    write(f"{A}/models/block/{name}.json", {"parent": "minecraft:block/carpet", "textures": {"wool": f"wilderness:block/{tex}"}})
    write(f"{A}/blockstates/{name}.json", {"variants": {"": [{"model": f"wilderness:block/{name}", "y": y} for y in (0, 90, 180, 270)]}})
    item_block(name)
    drop_self(name)
    LANG[f"block.wilderness.{name}"] = lang


def plant(name, tex=None, model=None, lang=None, item_tex=None):
    if model is None:
        write(f"{A}/models/block/{name}.json", {"parent": "minecraft:block/cross", "textures": {"cross": f"wilderness:block/{tex or name}"}})
    write(f"{A}/blockstates/{name}.json", {"variants": {"": [{"model": model or f"wilderness:block/{name}", "y": y} for y in (0, 90, 180, 270)]}})
    if item_tex:
        item_flat(name, item_tex)
    else:
        item_flat(name, f"wilderness:block/{tex or name}")
    drop_self(name)
    LANG[f"block.wilderness.{name}"] = lang or title(name)


def ground_blocks():
    floor_block("leaf_litter", "leaf_litter", "Leaf Litter")
    floor_block("needle_litter", "needle_litter", "Pine Needle Litter")
    floor_block("forest_soil", "forest_soil", "Forest Soil")
    floor_block("forest_moss", "forest_moss", "Forest Moss")
    floor_block("muddy_soil", "mud", "Muddy Soil")
    simple_cube("boulder", lang="Boulder Stone")
    simple_cube("mossy_boulder", lang="Mossy Boulder Stone")
    carpet("leaf_litter_layer", "leaf_litter", "Fallen Leaves")
    carpet("needle_litter_layer", "needle_litter", "Fallen Needles")
    carpet("moss_layer", "forest_moss", "Moss Layer")
    write(f"{A}/blockstates/pebbles.json", {"variants": {"": [{"model": "wilderness:block/pebbles", "y": y} for y in (0, 90, 180, 270)]}})
    item_flat("pebbles", "wilderness:block/pebbles")
    drop_self("pebbles")
    LANG["block.wilderness.pebbles"] = "Pebbles"

    # big fern: 4 crossed planes for a fuller frond
    fern_el = []
    for ang in (45, -45, 22.5, -22.5):
        fern_el.append({"from": [-2, 0, 8], "to": [18, 15, 8], "shade": False,
                        "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": ang, "rescale": False},
                        "faces": {"north": face("#cross", [0, 1, 16, 16]), "south": face("#cross", [0, 1, 16, 16])}})
    write(f"{A}/models/block/fern_frond.json", {"parent": "minecraft:block/block", "ambientocclusion": False,
                                                 "textures": {"particle": "wilderness:block/fern_frond", "cross": "wilderness:block/fern_frond"},
                                                 "elements": fern_el})
    plant("fern_frond", model="wilderness:block/fern_frond", lang="Forest Fern")
    write(f"{A}/models/block/undergrowth_bush.json", {"parent": "wilderness:block/template/bush", "textures": {"leaves": "wilderness:block/bush_leaves"}})
    plant("undergrowth_bush", model="wilderness:block/undergrowth_bush", lang="Undergrowth", item_tex="wilderness:block/bush_leaves")
    plant("blueberry_bush")
    plant("brown_mushrooms")
    plant("fly_agaric", lang="Fly Agaric")
    plant("chanterelles")
    plant("wood_sorrel")
    plant("dry_branches", model="wilderness:block/dry_branches", item_tex="wilderness:block/dry_branches")
    plant("small_rock", model="wilderness:block/small_rock", item_tex="wilderness:block/boulder")


def vanilla_overrides():
    """Fuller vanilla grass: 4 tinted planes instead of 2."""
    els = []
    for ang, h in ((45, 16), (-45, 14), (22.5, 12), (-22.5, 15)):
        els.append({"from": [0.8, 0, 8], "to": [15.2, h, 8], "shade": False,
                    "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": ang, "rescale": True},
                    "faces": {"north": face("#cross", [0, 16 - h, 16, 16], tint=0), "south": face("#cross", [0, 16 - h, 16, 16], tint=0)}})
    write(f"{AM}/models/block/short_grass.json", {"parent": "minecraft:block/block", "ambientocclusion": False,
                                                   "textures": {"particle": "minecraft:block/short_grass", "cross": "minecraft:block/short_grass"},
                                                   "elements": els})


# --------------------------------------------------------------------------------------------
# Tags, worldgen, particles
# --------------------------------------------------------------------------------------------

def tags():
    logs = [f"wilderness:{s}_log" for s in SPECIES]
    branches = [f"wilderness:{s}_branch" for s in SPECIES]
    planks = [f"wilderness:{s}_planks" for s in SPECIES]
    leaves = [f"wilderness:{s}_leaves" for s in FOLIAGE]
    saplings = [f"wilderness:{s}_sapling" for s in FOLIAGE]
    floors = ["wilderness:leaf_litter", "wilderness:needle_litter", "wilderness:forest_soil", "wilderness:forest_moss", "wilderness:muddy_soil"]
    plants = ["wilderness:fern_frond", "wilderness:undergrowth_bush", "wilderness:blueberry_bush", "wilderness:brown_mushrooms",
              "wilderness:fly_agaric", "wilderness:chanterelles", "wilderness:wood_sorrel", "wilderness:dry_branches",
              "wilderness:small_rock", "wilderness:leaf_litter_layer", "wilderness:needle_litter_layer", "wilderness:moss_layer",
              "wilderness:pebbles"]

    def t(kind, name, values):
        write(f"{DM}/tags/{kind}/{name}.json", {"replace": False, "values": values})

    t("block", "logs", logs + branches)
    t("block", "logs_that_burn", logs + branches)
    t("block", "overworld_natural_logs", logs)
    t("block", "planks", planks)
    t("block", "leaves", leaves)
    t("block", "saplings", saplings)
    t("block", "dirt", floors)
    t("block", "replaceable_by_trees", plants)
    t("block", "mineable/axe", logs + branches + planks + ["wilderness:dry_branches"])
    t("block", "mineable/hoe", leaves + ["wilderness:undergrowth_bush"])
    t("block", "mineable/shovel", floors + ["wilderness:leaf_litter_layer", "wilderness:needle_litter_layer", "wilderness:moss_layer",
                                            "wilderness:pebbles"])
    t("block", "mineable/pickaxe", ["wilderness:boulder", "wilderness:mossy_boulder", "wilderness:small_rock"])
    t("block", "sword_efficient", leaves + plants[:8])
    t("item", "logs", logs)
    t("item", "logs_that_burn", logs)
    t("item", "planks", planks)
    t("item", "leaves", leaves)
    t("item", "saplings", saplings)


def worldgen():
    for name in ("forest_trees", "forest_debris", "forest_floor"):
        write(f"{D}/worldgen/configured_feature/{name}.json", {"type": f"wilderness:{name}", "config": {}})
        write(f"{D}/worldgen/placed_feature/{name}.json", {"feature": f"wilderness:{name}", "placement": []})


def particles():
    for k in ("oak", "birch", "maple"):
        write(f"{A}/particles/leaf_{k}.json", {"textures": [f"wilderness:leaf_{k}_{v}" for v in range(3)]})
    write(f"{A}/particles/needle.json", {"textures": [f"wilderness:leaf_needle_{v}" for v in range(3)]})
    write(f"{A}/particles/wood_chip.json", {"textures": [f"wilderness:leaf_needle_{v}" for v in range(3)]})


def main():
    clean()
    branch_templates()
    leaf_templates()
    rock_models()
    for sp in SPECIES:
        species_blocks(sp)
    ground_blocks()
    vanilla_overrides()
    for i in range(9):
        write(f"{A}/blockstates/fir_tree_{i}.json", {"variants": {f"rot={r},slice={k}": {"model": f"wilderness:block/fir_tree_{i}_s{k}", "y": r * 90}
                                                                  for k in range(16) for r in range(4)}})
    tags()
    worldgen()
    particles()
    extra = os.path.join(os.path.dirname(__file__), "lang_extra.json")
    if os.path.exists(extra):
        LANG.update(json.load(open(extra)))
    write(f"{A}/lang/en_us.json", dict(sorted(LANG.items())))
    print("assets generated:", len(LANG), "lang entries")


if __name__ == "__main__":
    main()
