#!/bin/bash
# Regenerates every generated asset. Order matters: gen_assets cleans folders gen_items writes into.
set -e
cd "$(dirname "$0")/.."
python3 tools/gen_textures.py
python3 tools/gen_sounds.py
python3 tools/gen_entities.py
python3 tools/gen_assets.py
python3 tools/gen_items.py
# 3D fir trees (needs the CC BY 4.0 LOLIPOP pack as .glb; outputs are committed so this is optional)
if [ -n "$FIR_GLB" ]; then python3 tools/gen_fir_models.py "$FIR_GLB"; fi
# scanned grass tufts (CC BY 4.0 POLYSCAN pack as .glb; outputs are committed so this is optional)
if [ -n "$GRASS_GLB" ]; then python3 tools/gen_grass_models.py "$GRASS_GLB"; fi
