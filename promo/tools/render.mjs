#!/usr/bin/env node
// Deterministic local HTML -> PNG / H.264 MP4. No automatic installs.
import fs from 'node:fs';
import path from 'node:path';
import {createRequire} from 'node:module';
import {fileURLToPath, pathToFileURL} from 'node:url';
import {spawn, spawnSync} from 'node:child_process';
import {randomUUID} from 'node:crypto';

const help = `Usage: node render.mjs --input scene.html --output video.mp4
  --duration 30 --fps 30 --width 1920 --height 1080
  [--audio mixed.wav] [--still SECONDS (output .png)] [--overwrite]
  [--canvas-selector '#film' (export canvas only, excluding DOM overlays)]
  [--playwright-module /path/to/playwright/index.mjs]
  [--browser-executable /path/to/chromium] [--check]`;
const options = {};
const flags = new Set(['check', 'overwrite', 'help']);
const valued = new Set(['input', 'output', 'duration', 'fps', 'width', 'height', 'audio', 'still', 'canvas-selector', 'playwright-module', 'browser-executable']);
let browser, encoder, temp;
try {
  const args = process.argv.slice(2);
  for (let i = 0; i < args.length; i++) {
    const key = args[i].replace(/^--/, '');
    if (!args[i].startsWith('--') || (!flags.has(key) && !valued.has(key))) throw new Error(`Unknown option: ${args[i]}`);
    if (flags.has(key)) options[key] = true;
    else {
      if (!args[i + 1] || args[i + 1].startsWith('--')) throw new Error(`Missing value for --${key}`);
      options[key] = args[++i];
    }
  }
  if (options.help) {console.log(help); process.exit(0);}
  let modulePath = options['playwright-module'];
  if (!modulePath) {
    for (const base of [path.join(process.cwd(), 'package.json'), fileURLToPath(import.meta.url)]) {
      try {modulePath = createRequire(base).resolve('playwright'); break;} catch {}
    }
  }
  if (!modulePath) throw new Error('Playwright missing: install in your project, or pass --playwright-module.');
  const imported = await import(pathToFileURL(path.resolve(modulePath)).href);
  const {chromium} = imported.default ?? imported;
  const executablePath = options['browser-executable'] || chromium.executablePath();
  if (!fs.existsSync(executablePath)) throw new Error('Chromium missing: run npx playwright install chromium in your project.');
  for (const bin of ['ffmpeg', 'ffprobe']) {
    const r = spawnSync(bin, ['-version'], {encoding: 'utf8'});
    if (r.error || r.status !== 0) throw new Error(`${bin} unavailable on PATH.`);
  }
  if (options.check) {
    console.log(JSON.stringify({node: process.version, playwright: modulePath, chromium: executablePath, ffmpeg: 'available', ffprobe: 'available'}, null, 2));
    process.exit(0);
  }
  if (!options.input || !options.output) throw new Error(help);
  const numeric = (key, fallback, integer = false) => {
    const n = Number(options[key] ?? fallback);
    if (!Number.isFinite(n) || n <= 0 || (integer && !Number.isInteger(n))) throw new Error(`Invalid --${key}`);
    return n;
  };
  const width = numeric('width', 1920, true), height = numeric('height', 1080, true);
  const fps = numeric('fps', 30, true), requestedDuration = numeric('duration', 30);
  const frames = Math.round(requestedDuration * fps), duration = frames / fps;
  if (frames < 1) throw new Error('Duration is shorter than one frame.');
  const still = options.still !== undefined;
  if (!still && (width % 2 || height % 2)) throw new Error('H.264 yuv420p requires even width and height.');
  const output = path.resolve(options.output), input = path.resolve(options.input);
  if (!fs.existsSync(input)) throw new Error(`Input missing: ${input}`);
  if (path.extname(output).toLowerCase() !== (still ? '.png' : '.mp4')) throw new Error('Output must be .png for --still, otherwise .mp4.');
  if (fs.existsSync(output) && !options.overwrite) throw new Error(`Output exists; use --overwrite: ${output}`);
  if (options.audio && !fs.existsSync(path.resolve(options.audio))) throw new Error('Audio input missing.');
  const stillTime = Number(options.still);
  if (still && (!Number.isFinite(stillTime) || stillTime < 0 || stillTime >= duration)) throw new Error('--still must be >= 0 and less than duration.');
  fs.mkdirSync(path.dirname(output), {recursive: true});
  temp = path.join(path.dirname(output), `.render-${randomUUID()}${path.extname(output)}`);
  browser = await chromium.launch({headless: true, executablePath});
  const page = await browser.newPage({viewport: {width, height}, deviceScaleFactor: 1});
  const pageErrors = [];
  page.on('pageerror', e => pageErrors.push(e.message));
  page.on('requestfailed', r => pageErrors.push(`Resource failed: ${r.url()} ${r.failure()?.errorText}`));
  page.on('response', r => {if (r.status() >= 400) pageErrors.push(`HTTP ${r.status()}: ${r.url()}`);});
  await page.goto(pathToFileURL(input).href, {waitUntil: 'load'});
  await page.evaluate(async () => {
    await window.videoReady;
    await document.fonts.ready;
    await Promise.all([...document.images].map(img => img.decode()));
    if (typeof window.renderFrame !== 'function') throw new Error('HTML must expose window.renderFrame.');
  });
  const render = async frame => {
    const canvasData = await page.evaluate(async ({params, selector}) => {
      await window.renderFrame(params);
      if (!selector) return null;
      const canvas = document.querySelector(selector);
      if (!(canvas instanceof HTMLCanvasElement)) throw new Error('--canvas-selector must match a canvas element.');
      if (!canvas.width || !canvas.height) throw new Error('Selected canvas has no pixels.');
      const exported = document.createElement('canvas');
      exported.width = params.width; exported.height = params.height;
      exported.getContext('2d').drawImage(canvas, 0, 0, params.width, params.height);
      return exported.toDataURL('image/png').split(',')[1];
    }, {params: {frame, fps, width, height, duration}, selector: options['canvas-selector']});
    if (pageErrors.length) throw new Error(pageErrors.join('\n'));
    if (canvasData) return Buffer.from(canvasData, 'base64');
    return page.screenshot({type: 'png', animations: 'disabled'});
  };
  if (still) {
    fs.writeFileSync(temp, await render(Math.min(frames - 1, Math.floor(stillTime * fps))));
  } else {
    const ffargs = ['-hide_banner', '-loglevel', 'error', '-y', '-f', 'image2pipe', '-vcodec', 'png', '-framerate', String(fps), '-i', 'pipe:0'];
    if (options.audio) ffargs.push('-i', path.resolve(options.audio));
    ffargs.push('-map', '0:v:0', '-c:v', 'libx264', '-preset', 'fast', '-crf', '18', '-pix_fmt', 'yuv420p');
    if (options.audio) ffargs.push('-map', '1:a:0', '-af', `apad,atrim=duration=${duration},asetpts=PTS-STARTPTS`, '-c:a', 'aac', '-b:a', '192k');
    else ffargs.push('-an');
    ffargs.push('-t', String(duration), '-movflags', '+faststart', temp);
    encoder = spawn('ffmpeg', ffargs, {stdio: ['pipe', 'ignore', 'pipe']});
    let failure, log = '';
    encoder.stdin.on('error', e => {failure = e;});
    encoder.stderr.on('data', b => {log = (log + b.toString()).slice(-12000);});
    const completed = new Promise(resolve => {
      encoder.on('error', e => {failure = e; resolve(-1);});
      encoder.on('close', code => {if (code !== 0) failure = new Error(log || `FFmpeg exited ${code}`); resolve(code);});
    });
    for (let frame = 0; frame < frames; frame++) {
      if (failure) throw failure;
      const png = await render(frame);
      await new Promise((resolve, reject) => encoder.stdin.write(png, e => e ? reject(e) : resolve()));
      if (frame % (fps * 2) === 0) console.error(`Rendered ${frame + 1}/${frames} frames`);
    }
    encoder.stdin.end();
    if (await completed !== 0) throw failure;
  }
  // Preserve existing output until a complete render succeeds.
  fs.renameSync(temp, output); temp = undefined;
  console.log(JSON.stringify({output, width, height, fps, frames: still ? 1 : frames, duration: still ? undefined : duration, audio: !still && Boolean(options.audio)}, null, 2));
} catch (error) {
  console.error(error.message); process.exitCode = 1;
} finally {
  if (encoder && encoder.exitCode === null) encoder.kill();
  if (browser) await browser.close();
  if (temp && fs.existsSync(temp)) fs.unlinkSync(temp);
}
