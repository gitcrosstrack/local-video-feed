#!/usr/bin/env python3
"""Decode and inspect an MP4; produce a JSON report and optional contact sheet."""
import argparse
import json
import math
import os
import re
import subprocess
from fractions import Fraction
from pathlib import Path


def run(args):
    return subprocess.run(args, capture_output=True, text=True)


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('video')
    p.add_argument('--duration', type=float)
    p.add_argument('--fps', type=float)
    p.add_argument('--width', type=int)
    p.add_argument('--height', type=int)
    p.add_argument('--require-audio', action='store_true')
    p.add_argument('--max-true-peak', type=float, help='Fail if encoded audio exceeds this dBTP ceiling')
    p.add_argument('--report', required=True)
    p.add_argument('--contact-sheet')
    a = p.parse_args()
    video = Path(a.video).resolve()
    report_path = Path(a.report).resolve()
    sheet = Path(a.contact_sheet).resolve() if a.contact_sheet else None
    if report_path == video or sheet == video or sheet == report_path:
        p.error('input, report and contact sheet must be different paths')
    if not video.is_file():
        p.error('video file missing')
    for name in ('duration', 'fps', 'width', 'height'):
        value = getattr(a, name)
        if value is not None and (not math.isfinite(value) or value <= 0):
            p.error(f'--{name} must be positive')
    if a.max_true_peak is not None and not math.isfinite(a.max_true_peak):
        p.error('--max-true-peak must be finite')
    failures, warnings = [], []
    probe = run(['ffprobe', '-v', 'error', '-count_frames', '-show_streams', '-show_format', '-of', 'json', str(video)])
    if probe.returncode:
        p.error(probe.stderr)
    info = json.loads(probe.stdout)
    streams = info.get('streams', [])
    v = next((s for s in streams if s.get('codec_type') == 'video'), None)
    audio = next((s for s in streams if s.get('codec_type') == 'audio'), None)
    if not v:
        p.error('no video stream')
    try:
        fps = float(Fraction(v.get('avg_frame_rate', '0/1')))
        duration = float(v.get('duration', info['format'].get('duration', '0')))
        frames = int(v.get('nb_read_frames', v.get('nb_frames', '0')))
    except (ValueError, ZeroDivisionError):
        p.error('invalid frame rate/duration/frame count from ffprobe')
    if fps <= 0 or duration <= 0 or frames <= 0:
        p.error('invalid or empty video')
    if v.get('codec_name') != 'h264': failures.append('video codec is not h264')
    if v.get('pix_fmt') != 'yuv420p': failures.append('pixel format is not yuv420p')
    for key in ('width', 'height'):
        if getattr(a, key) is not None and v.get(key) != getattr(a, key):
            failures.append(f'{key}: expected {getattr(a, key)}, got {v.get(key)}')
    if a.fps is not None and abs(fps - a.fps) > 0.01:
        failures.append(f'fps: expected {a.fps}, got {fps}')
    tolerance = max(0.05, 1.5 / fps)
    if a.duration is not None and abs(duration - a.duration) > tolerance:
        failures.append(f'duration: expected {a.duration}, got {duration}')
    expected_frames = round((a.duration if a.duration is not None else duration) * (a.fps if a.fps is not None else fps))
    if abs(frames - expected_frames) > 1:
        failures.append(f'frames: expected {expected_frames}, got {frames}')
    if a.require_audio and not audio:
        failures.append('required audio stream missing')
    if audio and audio.get('duration'):
        audio_duration = float(audio['duration'])
        if abs(audio_duration - duration) > max(0.12, 2 / fps):
            warnings.append(f'audio/video duration difference: {audio_duration - duration:.3f}s')
    decode = run(['ffmpeg', '-hide_banner', '-v', 'error', '-xerror', '-i', str(video), '-map', '0:v:0', '-map', '0:a:0?', '-f', 'null', '-'])
    if decode.returncode:
        failures.append('decode failed: ' + decode.stderr[-2000:])
    analysis_args = ['ffmpeg', '-hide_banner', '-nostats', '-i', str(video), '-vf', 'blackdetect=d=0.1:pix_th=0.10:pic_th=0.98']
    if audio: analysis_args += ['-af', 'ebur128=peak=true']
    analysis = run(analysis_args + ['-f', 'null', '-'])
    if analysis.returncode:
        failures.append('black/loudness analysis failed: ' + analysis.stderr[-2000:])
    black = [{'start': float(s), 'end': float(e), 'duration': float(d)} for s, e, d in re.findall(r'black_start:([\d.]+) black_end:([\d.]+) black_duration:([\d.]+)', analysis.stderr)]
    if black: warnings.append('black intervals detected; review for intentional fades or design')
    summary = analysis.stderr.rsplit('Summary:', 1)[-1] if 'Summary:' in analysis.stderr else ''
    loudness = {}
    for key, pattern in [('integrated_lufs', r'I:\s*([-\d.]+) LUFS'), ('lra_lu', r'LRA:\s*([-\d.]+) LU'), ('true_peak_dbfs', r'Peak:\s*([-\d.]+) dBFS')]:
        match = re.search(pattern, summary)
        if match: loudness[key] = float(match.group(1))
    if audio and not loudness:
        warnings.append('audio loudness summary unavailable')
    if loudness.get('integrated_lufs', 0) <= -65:
        warnings.append('audio is silent or extremely quiet')
    if a.max_true_peak is not None and audio:
        peak = loudness.get('true_peak_dbfs')
        if peak is None:
            failures.append('required true peak measurement unavailable')
        elif peak > a.max_true_peak:
            failures.append(f'true peak: expected <= {a.max_true_peak} dBTP, got {peak} dBTP')
    elif loudness.get('true_peak_dbfs', -2) > -1:
        warnings.append('true peak exceeds -1 dBFS')
    sheet_result = None
    if sheet:
        sheet.parent.mkdir(parents=True, exist_ok=True)
        vf = f'fps={9/duration:.12g},scale=320:-2,tile=3x3:nb_frames=9'
        r = run(['ffmpeg', '-hide_banner', '-v', 'error', '-y', '-i', str(video), '-vf', vf, '-frames:v', '1', '-update', '1', str(sheet)])
        if r.returncode or not sheet.exists():
            failures.append('contact sheet failed: ' + r.stderr[-2000:])
        else: sheet_result = os.path.relpath(sheet, report_path.parent)
    report = {'video': os.path.relpath(video, report_path.parent), 'passed': not failures, 'width': v['width'], 'height': v['height'], 'codec': v.get('codec_name'), 'pixel_format': v.get('pix_fmt'), 'fps': fps, 'duration': duration, 'frames': frames, 'has_audio': bool(audio), 'decoded': decode.returncode == 0, 'black_intervals': black, 'loudness': loudness, 'contact_sheet': sheet_result, 'failures': failures, 'warnings': warnings}
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps(report, ensure_ascii=False, indent=2))
    raise SystemExit(0 if report['passed'] else 1)


if __name__ == '__main__':
    main()
