"""16x16 item icons, item models, entity/item loot tables, recipes and translations for gameplay content."""
import json, os
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
A = os.path.join(ROOT, "assets", "wilderness")
D = os.path.join(ROOT, "data", "wilderness")
DM = os.path.join(ROOT, "data", "minecraft")


def write(p, o):
    os.makedirs(os.path.dirname(p), exist_ok=True)
    json.dump(o, open(p, "w"), indent=2)


def icon(name, draw):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    draw(ImageDraw.Draw(im))
    os.makedirs(f"{A}/textures/item", exist_ok=True)
    im.save(f"{A}/textures/item/{name}.png")
    write(f"{A}/models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"wilderness:item/{name}"}})


def canteen(d):
    d.ellipse([3, 4, 12, 14], fill=(110, 76, 44), outline=(60, 40, 24))
    d.rectangle([6, 1, 9, 4], fill=(150, 150, 150), outline=(80, 80, 80))
    d.line([(4, 6), (11, 6)], fill=(140, 100, 60))
    d.point([(5, 9), (5, 10)], fill=(150, 110, 70))


def bandage(d):
    d.ellipse([2, 4, 13, 13], fill=(232, 226, 210), outline=(150, 140, 120))
    d.ellipse([6, 7, 9, 10], fill=(200, 190, 170))
    d.line([(10, 9), (15, 12)], fill=(232, 226, 210), width=2)


def berries(d):
    for x, y in ((5, 7), (9, 6), (7, 10), (11, 10), (4, 11)):
        d.ellipse([x - 2, y - 2, x + 2, y + 2], fill=(52, 66, 150), outline=(28, 34, 90))
        d.point((x - 1, y - 1), fill=(140, 160, 220))
    d.line([(8, 1), (8, 5)], fill=(60, 110, 40))
    d.polygon([(8, 2), (12, 1), (11, 4)], fill=(70, 130, 50))


def meat(raw):
    def f(d):
        c = (196, 70, 66) if raw else (140, 76, 44)
        e = (240, 214, 200) if raw else (190, 140, 100)
        d.polygon([(2, 9), (5, 4), (11, 3), (14, 7), (12, 12), (6, 14)], fill=c, outline=(90, 30, 28) if raw else (70, 40, 20))
        d.line([(4, 9), (11, 6)], fill=e)
        d.line([(5, 11), (12, 9)], fill=e)
    return f


def bearmeat(raw):
    def f(d):
        c = (170, 50, 50) if raw else (120, 64, 36)
        d.ellipse([2, 3, 14, 13], fill=c, outline=(80, 24, 24) if raw else (60, 34, 18))
        d.ellipse([5, 6, 9, 9], fill=(235, 220, 205) if raw else (180, 130, 90))
    return f


def hide(d):
    d.polygon([(3, 3), (7, 2), (12, 3), (14, 8), (12, 14), (7, 13), (2, 14), (4, 8)], fill=(150, 108, 70), outline=(90, 60, 36))
    d.line([(5, 6), (11, 10)], fill=(176, 134, 92))


icon("canteen", canteen)
icon("bandage", bandage)
icon("blueberries", berries)
icon("raw_venison", meat(True))
icon("cooked_venison", meat(False))
icon("raw_bear_meat", bearmeat(True))
icon("cooked_bear_meat", bearmeat(False))
icon("animal_hide", hide)
for egg in ("deer_spawn_egg", "bear_spawn_egg"):
    write(f"{A}/models/item/{egg}.json", {"parent": "minecraft:item/template_spawn_egg"})


def entity_loot(name, entries):
    write(f"{D}/loot_table/entities/{name}.json", {"type": "minecraft:entity", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": item, "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}},
            {"function": "minecraft:furnace_smelt", "conditions": [{"condition": "minecraft:entity_properties", "entity": "this",
                                                                  "predicate": {"flags": {"is_on_fire": True}}}]}]}]}
        for item, lo, hi in entries]})


entity_loot("deer", [("wilderness:raw_venison", 1, 3), ("wilderness:animal_hide", 0, 1)])
entity_loot("bear", [("wilderness:raw_bear_meat", 2, 4), ("wilderness:animal_hide", 1, 2)])

# blueberry bush drops berries
write(f"{D}/loot_table/blocks/blueberry_bush.json", {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "wilderness:blueberries",
                              "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 3}}]}]}]})

for raw, cooked in (("raw_venison", "cooked_venison"), ("raw_bear_meat", "cooked_bear_meat")):
    for kind, t in (("smelting", 200), ("smoking", 100), ("campfire_cooking", 600)):
        write(f"{D}/recipe/{cooked}_from_{kind}.json", {"type": f"minecraft:{kind}", "category": "food",
                                                         "ingredient": {"item": f"wilderness:{raw}"},
                                                         "result": {"id": f"wilderness:{cooked}"}, "experience": 0.35, "cookingtime": t})
write(f"{D}/recipe/bandage.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
                                    "ingredients": [{"item": "minecraft:paper"}, {"item": "minecraft:paper"}, {"item": "minecraft:string"}],
                                    "result": {"id": "wilderness:bandage", "count": 2}})
write(f"{D}/recipe/canteen.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": [" S ", "L L", " L "],
                                    "key": {"S": {"item": "minecraft:string"}, "L": {"item": "minecraft:leather"}},
                                    "result": {"id": "wilderness:canteen", "count": 1}})
write(f"{D}/recipe/leather_from_hide.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
                                              "ingredients": [{"item": "wilderness:animal_hide"}], "result": {"id": "minecraft:leather", "count": 1}})
for i in range(9):
    write(f"{D}/loot_table/blocks/fir_tree_{i}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:alternatives", "children": [
            {"type": "minecraft:item", "name": "wilderness:spruce_log", "conditions": [
                {"condition": "minecraft:block_state_property", "block": f"wilderness:fir_tree_{i}", "properties": {"slice": {"min": "0", "max": "8"}}}]},
            {"type": "minecraft:item", "name": "minecraft:stick", "functions": [
                {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 3}}]}]}]}]})
write(f"{DM}/tags/block/mineable/axe.json", {"replace": False, "values": [f"wilderness:fir_tree_{i}" for i in range(9)] + json.load(open(f"{DM}/tags/block/mineable/axe.json"))["values"]})
write(f"{DM}/tags/block/animals_spawnable_on.json", {"replace": False, "values": [
    "wilderness:leaf_litter", "wilderness:needle_litter", "wilderness:forest_soil", "wilderness:forest_moss"]})

lang = {
    "item.wilderness.canteen": "Canteen", "item.wilderness.canteen.sips": "%s / %s sips",
    "item.wilderness.bandage": "Bandage", "item.wilderness.blueberries": "Blueberries",
    "item.wilderness.raw_venison": "Raw Venison", "item.wilderness.cooked_venison": "Cooked Venison",
    "item.wilderness.raw_bear_meat": "Raw Bear Meat", "item.wilderness.cooked_bear_meat": "Cooked Bear Meat",
    "item.wilderness.animal_hide": "Animal Hide", "item.wilderness.deer_spawn_egg": "Deer Spawn Egg",
    "item.wilderness.bear_spawn_egg": "Bear Spawn Egg",
    "entity.wilderness.deer": "Deer", "entity.wilderness.bear": "Brown Bear", "entity.wilderness.falling_tree": "Falling Tree",
    "hud.wilderness.bleeding": "Bleeding",
    "key.wilderness.settings": "Wilderness Settings", "key.categories.wilderness": "Project Wilderness",
    "screen.wilderness.settings": "Project Wilderness Settings",
    "screen.wilderness.note": "World generation settings apply to newly generated chunks. Shader quality: Video Settings > Shader Packs.",
    "option.wilderness.preset": "Preset",
    "preset.wilderness.low": "Low", "preset.wilderness.medium": "Medium", "preset.wilderness.high": "High",
    "preset.wilderness.ultra": "Ultra", "preset.wilderness.cinematic": "Cinematic", "preset.wilderness.custom": "Custom",
    "option.wilderness.tree_density": "Tree Density", "option.wilderness.ground_cover": "Ground Cover",
    "option.wilderness.leaf_particles": "Falling Leaves", "option.wilderness.fog_strength": "Fog",
    "option.wilderness.ambient_volume": "Ambient Sounds", "option.wilderness.replace_vanilla_trees": "Realistic Forests",
    "option.wilderness.install_shaders": "Install Shader Pack", "option.wilderness.tree_felling": "Tree Felling",
    "option.wilderness.survival": "Survival System", "option.wilderness.thirst": "Thirst",
    "option.wilderness.temperature": "Body Temperature", "option.wilderness.fatigue": "Fatigue",
    "option.wilderness.injuries": "Bleeding Injuries", "option.wilderness.survival_hud": "Survival HUD",
    "option.wilderness.wildlife": "Wildlife Spawns",
    "option.wilderness.tree_quality": "3D Tree Detail", "option.wilderness.tree_quality.0": "Ultra (LOD0)",
    "option.wilderness.tree_quality.1": "High (LOD1)", "option.wilderness.tree_quality.2": "Low (LOD2)",
    "option.wilderness.fir_share": "3D Fir Trees",
    "block.wilderness.fir_tree_0": "Large Fir", "block.wilderness.fir_tree_1": "Large Fir", "block.wilderness.fir_tree_2": "Large Fir",
    "block.wilderness.fir_tree_3": "Fir", "block.wilderness.fir_tree_4": "Fir", "block.wilderness.fir_tree_5": "Fir",
    "block.wilderness.fir_tree_6": "Young Fir", "block.wilderness.fir_tree_7": "Young Fir", "block.wilderness.fir_tree_8": "Young Fir",
    "subtitles.wilderness.bird": "Bird sings", "subtitles.wilderness.owl": "Owl hoots", "subtitles.wilderness.tree_creak": "Tree creaks",
    "subtitles.wilderness.branch_snap": "Branch snaps", "subtitles.wilderness.chop": "Axe chops", "subtitles.wilderness.tree_fall": "Tree crashes down",
    "subtitles.wilderness.deer": "Deer calls", "subtitles.wilderness.deer_hurt": "Deer hurts", "subtitles.wilderness.bear": "Bear growls",
    "subtitles.wilderness.bear_roar": "Bear roars", "subtitles.wilderness.drink": "Drinking",
}
json.dump(lang, open(os.path.join(os.path.dirname(__file__), "lang_extra.json"), "w"), indent=2)
lp = f"{A}/lang/en_us.json"
merged = json.load(open(lp)) if os.path.exists(lp) else {}
merged.update(lang)
json.dump(dict(sorted(merged.items())), open(lp, "w"), indent=2)
print("items ok")
