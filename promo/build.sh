#!/bin/sh
set -eu
cd "$(dirname "$0")"
python3 score.py
ffmpeg -hide_banner -loglevel error -y -i score.wav -af 'loudnorm=I=-16:TP=-2.5:LRA=8' -ar 48000 music.wav
node tools/render.mjs --input scene.html --output ../local-video-feed-10s.mp4 --width 1920 --height 1080 --duration 10 --fps 30 --audio music.wav --overwrite
python3 tools/inspect_video.py ../local-video-feed-10s.mp4 --duration 10 --fps 30 --width 1920 --height 1080 --require-audio --max-true-peak -1.5 --report ../check.json --contact-sheet ../contact-sheet.jpg
