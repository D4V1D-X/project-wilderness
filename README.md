# Project Wilderness

An environmental realism overhaul for **Minecraft Java 1.21.1 (Fabric)**, inspired by *Sons of the Forest*:
procedural realistic trees, full 3D fir models, dense natural forests, a forest floor full of life, a bundled
shader pack with real shadows and volumetric light, tree felling, wildlife, survival needs and a forest soundscape.

## Install

1. Minecraft **1.21.1** with **Fabric Loader 0.16+** and **Fabric API**.
2. For the lighting: **Sodium** + **Iris** (1.21.1). On first launch the mod installs and selects its own
   shader pack, *Wilderness Shaders*. Without Iris you still get every other feature, with vanilla lighting.
3. Put `project-wilderness-<version>.jar` in `mods/`. **Create a new world** (forests are generated with new chunks).

Download the latest JAR from the repository's **Actions** tab (artifact `project-wilderness`) or from a Release.

## Features

| Area | What you get |
|---|---|
| Trees | Every tree in the world is a full 3D model: 9 fir trees (large, medium, small) from LOLIPOP's CC BY 4.0 pack, each randomly rotated (36 looks). Small firs are the bushes. No cube foliage anywhere. Sliced per block so they are culled, lit and shadowed like terrain; trunk-only collision; branches sway in the wind. |
| Tree LOD | Real distance-based detail: each chunk section is meshed at LOD0 (near) → LOD1 → LOD2 → LOD3 billboards (far) and re-meshed when you move into another distance band. "Tree Detail Distance" (Low/High/Ultra) scales the bands. |
| Forests | Replaces vanilla trees in every tree-bearing overworld biome. Density noise creates thickets, open woodland and clearings. More model packs (oak, birch, bushes...) can be added through `tools/gen_fir_models.py`. |
| Grass | All grass is made of real scanned blades (POLYSCAN, CC BY 4.0): 16 short and 6 tall tuft variants, biome-tinted, swaying with the wind; thinned with distance (36 → 14 → 5 blades, none beyond ~70 blocks). |
| Ground | Leaf/needle litter, moss, soil and mud blocks; ferns, undergrowth, blueberry bushes, mushrooms, wood sorrel, twigs, pebbles, rocks; fuller 4-plane grass; 128 px textures with LabPBR normal/specular maps throughout. |
| Lighting (shader pack) | Soft filtered sun shadows, contact shadows, SSAO, leaf/grass subsurface scattering, volumetric sun shafts, analytic sky with sunsets, stars and procedural clouds, height/distance/morning fog, wet surfaces and puddles in rain, water waves, Fresnel reflections, screen-space reflections, sun glints, underwater fog, waving vegetation, bloom, auto-exposure, filmic tonemapping. Presets: LOW, MEDIUM, HIGH, ULTRA, CINEMATIC. |
| Felling | Chop the trunk with an axe and the whole tree topples away from you (synced in multiplayer), lands as a fallen log, scatters sticks/saplings and crushes what it hits. Sneak to chop single blocks. Player-built log structures are never felled. |
| Wildlife | Deer (does and antlered stags: graze, sleep at night, flee; sneak to approach) and brown bears (rear up and roar as a warning, then charge). Venison, bear meat, hides. |
| Survival | Thirst (drink from water with an empty hand, canteens, bottles), body temperature (biome, altitude, time, rain, wetness, fires, clothing), fatigue (sleep clears it), bleeding injuries (bandages). HUD bars and screen-edge cues. |
| Audio | Wind in the trees, rain on leaves, night insects, positional birdsong, owls, creaking trunks and snapping branches, all adapting to canopy density, weather and time. Tree chop/creak/crash, animal sounds. All synthesised by `tools/gen_sounds.py`. |
| Settings | Press **O** in game: presets, tree density, ground cover, falling leaves, fog, ambient volume, 3D tree detail (LOD), 3D fir share, and toggles for every gameplay system. Shader quality lives in Iris' shader options (same preset names). |

## Recommended settings on an RTX 5070-class GPU
Mod preset **ULTRA**, shader profile **ULTRA** (or **CINEMATIC** for screenshots), render distance 16–20.
For older GPUs: mod **MEDIUM**, shader **LOW/MEDIUM**.

## Building

```
./gradlew build            # JAR in build/libs/
./gradlew runClient        # dev client
tools/generate_all.sh      # regenerate procedural textures, sounds, models, data
FIR_GLB=path/to/pack.glb tools/generate_all.sh   # also re-convert the fir pack
```

Every push to `main` is built by GitHub Actions, which also starts a headless server that generates forest
biomes and checks the output, then a software-rendered client with Iris that captures screenshots
(published with the JAR on the `ci-output` branch).

## Honest limitations
- Minecraft is still a voxel engine: terrain stays block-based. Trees and bushes are meshes, but until more model
  packs are added every biome (including jungle and savanna) grows firs.
- The procedural tree species (oak, birch, maple, ...) are still in the code and creative tab but no longer generate.
- Not yet implemented: building/snapping system, custom first-person animations, birds/fish/squirrel entities
  (vanilla rabbits, foxes, wolves and fish still spawn).

## Credits
See [CREDITS.md](CREDITS.md). 3D fir trees: "Realistic fir trees pack (LODS, gameready)" by LOLIPOP, CC BY 4.0.
