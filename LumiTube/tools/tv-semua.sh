#!/bin/bash
bash tools/smoke-resmi-tv.sh "$1"; mkdir -p resmi; cp shots/* resmi/; bash tools/smoke-tv.sh "$1"; for f in resmi/*; do cp "$f" "shots/r-$(basename "$f")"; done
