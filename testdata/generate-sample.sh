#!/bin/sh
set -eu
# Entirely synthetic media; no user video or third-party copyrighted footage.
output=${1:-work/media}
mkdir -p "$output"
ffmpeg -hide_banner -loglevel error -y -f lavfi -i 'testsrc2=size=320x180:rate=15' -f lavfi -i 'sine=frequency=440:sample_rate=44100' -t 7 -c:v mpeg4 -q:v 8 -c:a aac -movflags +faststart "$output/sample.mp4"
cat > "$output/sample.en.srt" <<'SUB'
1
00:00:00,000 --> 00:00:03,000
Local Video Feed synthetic sample

2
00:00:03,000 --> 00:00:07,000
Original file. Virtual segments. No transcoding.
SUB
