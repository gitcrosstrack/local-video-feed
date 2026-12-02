# Local Video Feed

**Your hard drive. Now a video feed.**

Turn videos on your disks, USB drives and NAS into a scrollable Android feed. Discover virtual clips, then open the full player at the same playback position.

![Local Video Feed](docs/media/hero.png)

[Download Android APK](https://github.com/gitcrosstrack/local-video-feed/releases/tag/v0.1.4-dev) · [8-second film](https://gitcrosstrack.github.io/local-video-feed/#film) · [中文](README.md)

- Randomized clip feed with a clip-only seek bar.
- Dedicated full player with a complete timeline, fullscreen, temporary 2× speed and gesture controls.
- Likes, favorites, hide/restore, screenshot history and resume playback.
- A small Go server indexes media and streams original bytes using HTTP Range. No physical splitting or live transcoding.
- Local files and OS-mounted SMB/NFS folders; Linux ARMv7, ARM64 and AMD64.

Install `ffprobe` on the server, configure your media roots and access token, and connect the Android app on the same LAN. The target server does not need a Go or SQLite runtime.

See [Quickstart (Chinese)](docs/QUICKSTART.md), [API](docs/API.md), [Architecture](docs/DESIGN.md), and [Validation](docs/VALIDATION.md).

Build the server with Go 1.26+ using `make build`. Build Android with JDK 17 / SDK 34 using `cd android && ./gradlew assembleDebug`. Development preview; the first APK release targets ARM64 and uses a debug signing key.

[Editable promo project](promo/) · [Apache 2.0 license](LICENSE) · [Third-party notices](docs/THIRD_PARTY_NOTICES.md)
