#!/bin/bash
# Regenerates every generated asset. Order matters: gen_assets cleans folders gen_items writes into.
set -e
cd "$(dirname "$0")/.."
python3 tools/gen_textures.py
python3 tools/gen_sounds.py
python3 tools/gen_entities.py
python3 tools/gen_assets.py
python3 tools/gen_items.py
