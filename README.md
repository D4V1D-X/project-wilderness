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
| Trees | 7 species with their own growth algorithms (oak, birch, maple, pine, spruce, cedar, redwood) plus dead snags, fallen trunks, young trees and saplings. Tapered trunks and branches (1–7 px radius) instead of 1×1 columns, multi-block lobed trunks for giants, root flares, broken stubs, overhanging foliage clusters. |
| 3D firs | 9 full-mesh fir trees (large, medium, small) with LOD0–LOD2, from LOLIPOP's CC BY 4.0 pack. Sliced per block so they are culled, lit and shadowed like terrain; trunk-only collision; sway in the wind. |
| Forests | Replaces vanilla trees in 17 overworld biomes. Density noise creates thickets, open woodland and clearings; species form groves with soft transitions. Fallen logs, mossy half-buried boulders. |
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
- Minecraft is still a voxel engine: terrain stays block-based, and canopies of the procedural species are made of
  (soft, overhanging) leaf blocks. The 3D fir models show how far real meshes can go; more species can be added the same way.
- Distant trees use the same geometry as near ones (there is no per-distance LOD inside chunk meshes); the
  3D Tree Detail setting picks one LOD globally. Distant Horizons is a good companion for far terrain.
- Not yet implemented: building/snapping system, custom first-person animations, birds/fish/squirrel entities
  (vanilla rabbits, foxes, wolves and fish still spawn).

## Credits
See [CREDITS.md](CREDITS.md). 3D fir trees: "Realistic fir trees pack (LODS, gameready)" by LOLIPOP, CC BY 4.0.
