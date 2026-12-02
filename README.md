<p align="center">
  <img src="docs/media/hero.png" alt="Local Video Feed · 本地硬盘，秒变视频流。" width="100%">
</p>

<p align="center">
  <strong>本地硬盘，秒变视频流。</strong><br>
  把硬盘、U 盘与 NAS 里的视频，变成随手就能发现精彩的 Android Feed。
</p>

<p align="center">
  <a href="https://github.com/gitcrosstrack/local-video-feed/releases/tag/v0.1.4-dev">下载 Android APK</a> ·
  <a href="docs/QUICKSTART.md">开始部署</a> ·
  <a href="https://gitcrosstrack.github.io/local-video-feed/#film">观看 8 秒宣传片</a> ·
  <a href="README.en.md">English</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B-24262b?logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Server-Go-24262b?logo=go&logoColor=white" alt="Go server">
  <img src="https://img.shields.io/badge/License-Apache--2.0-fe2c55" alt="Apache 2.0">
</p>

<a href="https://gitcrosstrack.github.io/local-video-feed/#film"><img src="docs/media/preview.gif" alt="硬盘里的文件变成视频流：刷片段，看整部。" width="100%"></a>

## 让片库流动起来

有时你只想随手看点什么，不想从目录里挑一部影片。Local Video Feed 从长视频里组织虚拟片段，上下滑动发现内容；看到喜欢的，点「完整视频」，从当前进度进入独立播放器。

| 随手刷 | 认真看 | 留得住 |
|---|---|---|
| 打散的片段 Feed，进度只显示当前片段 | 独立播放器与完整进度条，支持全屏 | 喜欢、收藏、截图足迹与原进度续播 |
| 不喜欢就屏蔽整部，也能恢复推荐 | 长按 2×，双指清屏，亮度与音量手势 | 连接信息自动记住，缓存可以清理 |

## 你的媒体，留在你的设备上

服务端扫描你指定的目录，通过 HTTP Range 直接传输源文件字节。片段只存在于索引里；原视频不会被切割、复制或实时转码。Android 负责播放与解码，状态保存在你自己的服务端。

适合本地硬盘、USB 外接盘，或已挂载到系统的 SMB / NFS 目录。支持 Linux ARMv7、ARM64 与 AMD64，已在 1 GB 内存的海纳思玩客云上部署验证。

```text
硬盘 / USB / 已挂载的 NAS → Go 服务端 → Android App
                          索引与直传     原文件解码
```

## 开始使用

1. 在 [Releases](https://github.com/gitcrosstrack/local-video-feed/releases) 下载 APK 与对应架构的服务端。
2. 安装 `ffprobe`，参照 [配置示例](deploy/config.example.json) 设置媒体目录、监听地址和访问令牌。
3. 让手机与服务器处于同一局域网，在 App 填入 `http://服务器IP:8090` 和原始令牌。

详细步骤：[快速开始](docs/QUICKSTART.md)。服务端目标设备无需安装 Go 或 SQLite 运行时。

从源码构建：

```sh
make build                    # Go 1.26+
make test                     # 服务端测试与 vet
cd android
./gradlew assembleDebug        # JDK 17 / Android SDK 34
```

Maven 网络不稳定时可追加 `-PuseMavenMirror=true`。当前发布为开发预览版；首发 APK 为 ARM64 debug 签名包。

## 文档与工程

- [使用与部署](docs/QUICKSTART.md)
- [更新日志](CHANGELOG.md)
- [设计与架构](docs/DESIGN.md)
- [API](docs/API.md) · [OpenAPI](docs/openapi.json)
- [验证记录](docs/VALIDATION.md)
- [宣传片可编辑工程](promo/)
- [第三方依赖](docs/THIRD_PARTY_NOTICES.md)

当前提供局域网原文件播放，不含实时转码、公网穿透或影视刮削。宣传片的场景和播放器 UI 由代码绘制。

项目采用 [Apache License 2.0](LICENSE)。Android 播放引擎与其他第三方组件的许可见 [第三方说明](docs/THIRD_PARTY_NOTICES.md)；发布和再分发时请同时遵守相应条款。
