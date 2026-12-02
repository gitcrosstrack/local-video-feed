#!/bin/sh
set -eu
cd "$(dirname "$0")"

OUT_MP4="${1:-../docs/media/promo.mp4}"
REPORT_JSON="${2:-../docs/media/video-check.json}"
SHEET_JPG="${3:-../work/promo-8s-contact-sheet.jpg}"

python3 score.py
ffmpeg -hide_banner -loglevel error -y -i score.wav \
  -af 'loudnorm=I=-14:TP=-2.2:LRA=7,alimiter=limit=-2.0dB:level=false' \
  -ar 48000 music.wav

node tools/render.mjs \
  --input scene.html \
  --canvas-selector '#film' \
  --output "$OUT_MP4" \
  --width 1920 \
  --height 1080 \
  --duration 8 \
  --fps 60 \
  --audio music.wav \
  --overwrite

python3 tools/inspect_video.py "$OUT_MP4" \
  --duration 8 \
  --fps 60 \
  --width 1920 \
  --height 1080 \
  --require-audio \
  --max-true-peak -1.5 \
  --report "$REPORT_JSON" \
  --contact-sheet "$SHEET_JPG"
