# 第三方依赖与发行说明

本项目代码采用 Apache-2.0；该许可证不覆盖第三方库。

- Go 标准库：BSD-3-Clause，https://go.dev/LICENSE
- modernc.org/sqlite：BSD-3-Clause；其 SQLite 引擎为 public domain；依赖准确版本见 server/go.mod/go.sum，源码 https://gitlab.com/cznic/sqlite 。
- LibVLC Android 3.7.0：LGPL-2.1-or-later（VLC 其他组件有独立许可）；源码和构建入口 https://code.videolan.org/videolan/vlc-android ，https://www.videolan.org/vlc/libvlc.html 。
- AndroidX/Compose、Kotlin、协程：Apache-2.0 或各自分发包所附许可证。准确解析版本由 Gradle dependency report 提供。
- FFprobe/FFmpeg：独立系统依赖，不嵌入本项目 Go 二进制；其 GPL/LGPL 构建选项取决于系统发行包，https://ffmpeg.org/legal.html 。

当前 APK 是开发调试构建，未作为正式公开发行包。正式发布前，必须随包附带依赖版权/许可证、LibVLC 对应源码与构建信息、满足 LGPL 的替换/重新链接方式，并生成 Android 完整依赖物料清单。不要把这里只列出的名称当作已完成发行合规。

`make release` 生成三种 Linux 二进制、SHA256SUMS 和服务端 CycloneDX 模块清单。该清单只覆盖实际链接的 Go 依赖，不覆盖系统 FFprobe、容器基础镜像和 Android 原生组件。所有发行物应分别补全其完整 SBOM。
