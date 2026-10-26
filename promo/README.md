# Local Video Feed · 10-second flash-cut film

本地硬盘 → 文件翻成视频卡片 → 连续上滑 → 完整播放。150 BPM 的原创节拍、文件咔嗒声与滑动音效，配合黑白粉撞色、巨字和快速切镜。1920×1080, 30 fps, H.264/AAC.

The interface screenshots were captured from an isolated `org.localvideofeed.promo` build of the current Android source. The only code change was its application ID. The temporary installation and USB forwarding were removed after capture. The normal app's data was not changed.

Install Node.js, Python 3, FFmpeg and the local project dependencies:

```sh
npm install
npx playwright install chromium
sh build.sh
```

`build.sh` creates the film and inspection report one directory above this folder. Open `scene.html` through the renderer for deterministic frames. The script captures the complete page, since file-URL screenshot assets make direct Canvas export origin-tainted in Chromium.

See [STYLE_BRIEF.md](STYLE_BRIEF.md), [TREATMENT.md](TREATMENT.md), [timeline.json](timeline.json) and [CREDITS](CREDITS). `score.py` creates the original soundtrack; `landscape.html` contains the original demo-film artwork. The screenshots are fixed source material; timing, framing, typography, transitions and sound are editable.
