# Local Video Feed

> 工作名称：一个面向本地媒体库的开源 Android 长视频 Feed。

Local Video Feed 将硬盘、U 盘或 NAS 中的长视频组织成可上下滑动浏览的短视频 Feed。它不上传媒体、不修改源文件，也不通过实时转码牺牲画质；服务端只负责索引、状态和原文件流式传输，播放与解码由 Android 设备完成。

项目当前已有 **0.1.4-dev 开发预览版**，本文保留设计背景与路线图；当前可用功能以仓库首页和快速开始为准。

## 开始使用

- [本机运行、Android 构建和 Linux 部署](QUICKSTART.md)
- [API v1 与持久化约定](API.md) · [OpenAPI](openapi.json)
- [第三方依赖与发行说明](THIRD_PARTY_NOTICES.md)

```sh
make build
cp deploy/config.example.json config.local.json
# 编辑 config.local.json 中的媒体根目录
./dist/lvf -config config.local.json
```

服务端构建需要 Go 1.26，目标设备无需 Go 运行环境。媒体探测依赖 ffprobe。Android 构建使用 JDK 17 / SDK 34：`cd android && ./gradlew assembleDebug`。

当前支持目录扫描、SQLite、打散的虚拟片段 Feed、原文件 Range、状态与外挂字幕 API，以及 Compose + LibVLC 客户端。TikTok 式黑色沉浸界面包含点赞收藏、双击喜欢、完整播放、八档倍速、长按临时 2×、双指清屏和全屏自动横屏。全屏支持亮度/音量/时间手势、控制锁定与适应/铺满；本机足迹保存离开时画面和进度，支持缓存清理。字幕样式、服务端媒体缩略图和智能推荐权重仍待实现。测试和验收边界见 [验证记录](docs/VALIDATION.md)。

不喜欢的视频可在播放页「更多 → 不喜欢」屏蔽整部，在「片库 → 不喜欢的视频」恢复。新 Feed 随机抽取每部视频最多 3 个片段并打散，尽量避免同视频连发，游标分页保持稳定。详细规则见 [使用说明](docs/QUICKSTART.md#不喜欢与恢复推荐)。

## 背景

许多个人媒体库以长视频为主，分散在不同磁盘和目录中。传统文件管理器适合按目录查找，传统媒体服务器适合按电影或剧集浏览，但都不擅长低决策成本的连续发现。

本项目希望提供另一种入口：

- 默认将长视频按 5 分钟划分为虚拟片段，像短视频一样上下滑动；
- 喜欢当前内容时，可从当前时间进入独立播放器，继续观看完整长视频；
- 保留完整播放器能力，包括进度、快进快退、倍速、字幕、音轨、画面比例和画中画；
- 点赞、收藏、播放进度和历史全部保存在用户自己的局域网内；
- 兼容直接连接硬盘的轻量 Linux 设备，也兼容通过 SMB/NFS 挂载远程目录的普通服务器。

首个参考部署环境是运行海纳思系统的玩客云：32 位 ARM、1 GB 内存、USB 2.0 外接存储。该硬件约束决定了项目必须优先直传和端侧解码，而不是依赖实时转码。

## 设计目标

1. **原画质播放**：传输源文件字节，不主动重编码或降低码率。
2. **非破坏性切片**：片段只存在于索引中，不切割、不复制源视频。
3. **完整长视频体验**：Feed 是发现入口，不限制用户继续观看原视频。
4. **局域网优先**：默认不依赖公网、云服务、账号系统或第三方 API。
5. **低资源服务端**：ARMv7、1 GB 内存设备也能完成索引和直传。
6. **文件系统无关**：本地磁盘、USB、SMB、NFS 只要能挂载为文件系统目录，就使用同一套索引逻辑。
7. **可迁移**：媒体状态不写入媒体目录，服务迁移和媒体只读挂载都应可行。
8. **开放接口**：服务端 API 不与 Android UI 强绑定，为其他客户端保留空间。

## 非目标

首个版本不计划实现：

- 实时视频转码、清晰度自适应或多码率 HLS；
- 公网穿透、云同步和远程账号体系；
- 视频编辑、实体切片或自动生成短视频；
- 多租户、社交关系、评论和公开推荐算法；
- 替代专业媒体服务器的海报墙、刮削和影视元数据生态；
- 修改、移动或删除源媒体文件。

## 核心原则

### 源文件是唯一媒体事实来源

服务端数据库只保存索引和用户状态。任何时候都可以从文件系统重新建立媒体索引；重建索引不得修改源文件。

### 虚拟片段不是新文件

默认片段长度为 300 秒，可由服务端配置。对于时长为 `durationMs` 的视频：

```text
segmentCount = ceil(durationMs / segmentDurationMs)
startMs      = segmentIndex * segmentDurationMs
endMs        = min(durationMs, startMs + segmentDurationMs)
```

每个 Feed 条目只包含：

```text
assetId + startMs + endMs
```

客户端始终使用完整源文件 URL，在 `startMs` 开始播放，并在到达 `endMs` 时触发 Feed 的自动切换。信息流进度条限制在片段范围；用户选择「完整视频」时，以当前播放时间进入独立播放器，显示整部进度，不再受片段边界限制。两种界面均读取同一源文件，不请求实体切片文件。

### 播放与管理职责分离

- 服务端负责发现文件、索引、分页、状态同步和 HTTP Range 传输；
- Android 客户端负责解码、渲染、手势、字幕和播放控制；
- FFmpeg/FFprobe 只用于后台探测和可选缩略图，不参与实时播放链路。

## 总体架构

```text
┌──────────────────────────────────────────────────────┐
│ Media Sources                                        │
│ Local disk / USB / OS-mounted SMB / OS-mounted NFS   │
└──────────────────────────┬───────────────────────────┘
                           │ read-only filesystem access
                           ▼
┌──────────────────────────────────────────────────────┐
│ Local Video Feed Server                              │
│                                                      │
│ Scanner ── Media Probe ── Catalog ── Feed Planner    │
│                              │             │          │
│                         SQLite state     REST API      │
│                              │             │          │
│                         HTTP Range streaming          │
└──────────────────────────┬───────────────────────────┘
                           │ private LAN HTTP
                           ▼
┌──────────────────────────────────────────────────────┐
│ Android Client                                       │
│ Feed UI ── Playback Boundary ── LibVLC ── MediaCodec │
│              │                                       │
│         progress / like / favorite sync              │
└──────────────────────────────────────────────────────┘
```

## 部署模式

### 模式 A：服务与存储运行在同一设备

适用于海纳思、OpenWrt、Armbian 或其他能通过 SSH 运行服务的存储盒子。

```text
External disk ── local mount path ── server
                                      │
Android App ───────── LAN HTTP ───────┘
```

服务端直接读取设备上的真实挂载目录。SMB 可继续供电脑或其他设备使用，但服务端不需要绕回 SMB 读取本机硬盘。

### 模式 B：服务与存储分离

适用于只提供 SMB/NFS 的 NAS 或路由器。

```text
NAS ── SMB/NFS ── Linux mount ── server
                                  │
Android App ───── LAN HTTP ───────┘
```

SMB/NFS 应由操作系统挂载，服务端只接收普通目录路径。这样可以复用系统的凭据管理、重连、缓存和权限机制，避免在应用中重复实现文件协议。

### 模式 C：普通电脑作为服务端

Windows、macOS 或 Linux 电脑均可作为高性能服务端。首个服务端实现优先支持 Linux，其他平台根据社区需求扩展。

## SMB 与局域网边界

SMB 是媒体存储协议；客户端播放 API 使用局域网 HTTP。二者职责不同：

- SMB 负责让服务端看到文件系统；
- HTTP 负责向移动客户端提供可分页、可鉴权、支持 Range 的稳定媒体地址；
- Android App 不保存 SMB 管理员凭据；
- SMB 凭据不得写入项目数据库、日志或 API 响应；
- SQLite 数据库和缩略图缓存必须放在服务端本地可写磁盘，不应放在 SMB 共享上；
- SMB/NFS 事件通知并不可靠，索引同步采用启动扫描、定时增量扫描和手动扫描。

纯局域网不代表没有安全边界。默认只监听明确配置的局域网地址，并保留本地访问令牌能力；项目不会自动开放公网端口。

## 媒体模型

### Source

一个可扫描的媒体根目录。

```text
id
name
rootPath
readOnly
scanPolicy
lastScanAt
status
```

### Asset

一个源视频文件。

```text
id
sourceId
relativePath
size
mtime
container
videoCodec
audioCodec
durationMs
width
height
rotation
indexedAt
```

真实绝对路径只在服务端内部构造，不通过 API 暴露。

### Segment

一个虚拟片段。

```text
id
assetId
index
startMs
endMs
```

片段 ID 由稳定的 `assetId + startMs + endMs` 生成。同一个 Asset 的点赞、收藏和完整播放进度在所有片段间共享。

### Playback State

```text
assetId
positionMs
durationMs
completed
lastPlayedAt
updatedAt
```

服务端以 Asset 为单位保存进度；Feed 曝光和片段完成记录可以独立保存，用于避免短期重复推荐。

### Reactions

第一版只包含本地状态：

- `liked`：用户明确喜欢该视频；
- `favorite`：加入收藏列表；
- `hidden`：不再进入 Feed，但不删除文件。

这些状态作用于 Asset，而不是单个 5 分钟片段。

## Feed 语义

Feed API 返回稳定的游标分页结果：

```json
{
  "items": [
    {
      "segmentId": "seg_...",
      "assetId": "asset_...",
      "title": "Example",
      "startMs": 300000,
      "endMs": 600000,
      "durationMs": 5420000,
      "streamUrl": "/api/v1/assets/asset_.../stream",
      "liked": false,
      "favorite": true
    }
  ],
  "nextCursor": "..."
}
```

首个版本的 Feed 规划遵循可解释规则：

1. 过滤缺失、隐藏和无法读取的 Asset；
2. 过滤最近已经完整曝光的 Segment；
3. 避免同一 Asset 的相邻片段连续出现；
4. 混合新导入、未观看、历史未完成和收藏内容；
5. 对同一 Feed 会话保持顺序稳定；
6. 不依赖云端画像或黑盒模型。

推荐算法是可替换模块，但 API 只暴露结果，不暴露底层文件路径。

## Android 播放体验

首个客户端使用 Kotlin 和 Jetpack Compose。播放层通过接口隔离，默认实现采用 LibVLC，以覆盖本地媒体常见的容器、编码、字幕和音轨。

目标功能：

- 上下滑动切换虚拟片段；
- 播放、暂停和常规播放器控制；
- 可配置的快进、快退步长；
- 0.25× 至 4× 倍速，实际范围受播放器内核约束；
- 进度条拖动和精确时间跳转；
- 系统媒体音量调节；
- 窗口亮度调节；
- 横竖屏、旋转锁定和全屏；
- 画面比例、缩放和适配模式；
- 画中画、保持屏幕常亮和控制锁定；
- 音轨、字幕轨选择；
- 字幕大小、位置、延迟和字符编码设置；
- 音频延迟设置；
- 断点续播；
- “继续观看完整视频”；
- 点赞、收藏、隐藏和历史记录。

### 手势冲突规则

Feed 的竖滑与播放器的亮度/音量竖滑存在天然冲突，因此区域需要明确：

- 屏幕中部纵向滑动：切换上一条/下一条；
- 左侧边缘纵向滑动：调节亮度；
- 右侧边缘纵向滑动：调节音量；
- 横向滑动：快退/快进；
- 单击：显示或隐藏控制层；
- 双击左侧/右侧：固定步长快退/快进；
- 进入完整播放模式后，可切换为更接近传统播放器的全屏手势。

所有手势都应支持关闭或调整灵敏度，并为 TalkBack 和键盘/遥控器保留等价操作。

## 字幕与音轨

服务端索引两类字幕：

1. 视频容器内的内嵌字幕轨；
2. 与视频同目录、同基础文件名的外挂字幕。

首个版本计划识别：

```text
Movie.mkv
Movie.srt
Movie.zh-CN.srt
Movie.en.ass
Movie.forced.vtt
```

常见文本字幕直接交给客户端渲染，不在服务端烧录。PGS 等图片字幕、复杂 ASS 样式和受授权限制的音频格式取决于 LibVLC 构建及设备能力，不能承诺与商业播放器 100% 等价。

## 媒体兼容策略

播放链路遵循以下优先级：

1. Android 硬件解码；
2. 播放器内核支持的软件解码；
3. 明确报告不兼容，不在低性能服务端偷偷转码。

项目不会因为播放失败而自动改写源文件。未来可以提供独立的离线兼容性检查和预转码工具，但该工具不属于实时服务进程。

## HTTP 媒体传输要求

媒体端点必须正确实现：

- `GET` 和 `HEAD`；
- `Accept-Ranges: bytes`；
- 无 Range 请求时返回 `200`；
- 合法单段 Range 请求返回 `206` 和正确的 `Content-Range`；
- 非法或越界 Range 返回 `416`；
- 正确的 `Content-Type`、`Content-Length`、`ETag` 和 `Last-Modified`；
- 流式读取，不把完整视频载入内存；
- 客户端取消后及时关闭文件句柄；
- 文件变化时使旧缓存验证器失效。

第一版可以拒绝 multipart byte ranges，但不能静默返回错误内容。服务端应限制并发打开文件数和 Range 请求频率，避免单个客户端耗尽低内存设备资源。

## API 草案

所有接口使用版本前缀 `/api/v1`。

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/v1/health` | 服务健康状态与版本 |
| `GET` | `/api/v1/sources` | 查询媒体源 |
| `POST` | `/api/v1/sources/{id}/scan` | 触发增量扫描 |
| `GET` | `/api/v1/feed` | 获取游标分页 Feed |
| `GET` | `/api/v1/assets/{id}` | 获取视频详情和轨道信息 |
| `GET` | `/api/v1/assets/{id}/stream` | 原文件 HTTP Range 流 |
| `GET` | `/api/v1/assets/{id}/subtitles/{trackId}` | 获取外挂字幕 |
| `PUT` | `/api/v1/assets/{id}/progress` | 幂等更新播放进度 |
| `PUT` | `/api/v1/assets/{id}/like` | 设置点赞状态 |
| `PUT` | `/api/v1/assets/{id}/favorite` | 设置收藏状态 |
| `PUT` | `/api/v1/assets/{id}/hidden` | 设置隐藏状态 |
| `GET` | `/api/v1/favorites` | 查询收藏列表 |
| `GET` | `/api/v1/history` | 查询播放历史 |

写接口优先采用幂等语义。时间统一使用整数毫秒；服务端时间使用 UTC；媒体文件时间保留来源和可信度，不把 `mtime` 当作拍摄时间。

## 索引与同步

扫描流程：

```text
enumerate files
  → reject paths outside source root
  → compare size + mtime with catalog
  → probe new or changed media
  → update assets and tracks transactionally
  → derive virtual segments
  → mark missing items unavailable
  → publish scan result
```

约束：

- 来源不可访问时保留旧索引，不把整库误判为删除；
- 单个损坏文件不能中断整个来源扫描；
- 扫描结果只有在完整枚举成功后才执行缺失清理；
- 符号链接默认不跟随，开启后仍必须验证解析路径位于来源根目录内；
- 大目录必须分页处理并限制探测并发；
- 低性能设备默认只运行一个 FFprobe/缩略图任务；
- 文件在扫描期间变化时，本轮结果作废并等待下次扫描；
- 删除媒体源配置不删除磁盘文件。

## 数据与持久化

服务端使用 SQLite 保存索引和用户状态：

- 数据库放在本地可写存储；
- 媒体源可以只读挂载；
- schema 变更必须使用有版本的迁移；
- 写操作使用事务；
- 定期 checkpoint，并提供一致性备份命令；
- 不在数据库中保存 SMB 明文密码；
- 数据库损坏或丢失时，媒体索引可重建，用户状态应从备份恢复。

缩略图和探测缓存属于可丢弃数据，应与数据库备份策略分离。

## 技术方案

### 服务端

- Go：便于生成低资源、单文件、跨架构二进制；
- SQLite：单机部署、事务和备份成本低；
- FFprobe：按需读取媒体元数据；
- FFmpeg：仅用于可选缩略图或离线工具；
- 原生进程 + systemd：作为最低依赖部署方式；
- Docker/Podman：作为可选部署方式，不作为运行前提。

计划提供：

```text
linux/arm/v7
linux/arm64
linux/amd64
```

### Android

- Kotlin；
- Jetpack Compose；
- LibVLC 默认播放实现；
- Android MediaCodec 硬件解码；
- Room 或轻量本地缓存保存离线 UI 状态；
- 服务端是播放状态的最终事实来源。

播放层必须通过内部接口隔离，以允许社区增加 Media3、mpv 或外部播放器实现。

## 资源预算

以 ARMv7、1 GB 内存设备为最低参考：

- 服务端空闲内存目标低于 100 MB；
- 不缓存完整视频块；
- Feed 默认一次返回 20～30 条；
- FFprobe 并发默认为 1；
- 缩略图生成并发默认为 1，可完全关闭；
- SQLite 查询必须有分页和索引；
- 播放请求不得等待目录扫描完成；
- 不承诺实时转码；
- 实际播放并发上限取决于磁盘、USB、网络和视频码率，应通过基准测试确认而不是写死。

## 安全与隐私

即使默认只运行在局域网，也必须遵守以下要求：

- 媒体 API 只接受 Asset ID，不接受任意绝对路径；
- 所有文件访问经过 canonical path 校验；
- 防止 `..`、编码绕过和符号链接逃逸；
- 媒体源默认只读；
- 写接口校验 Origin，并支持访问令牌；
- 访问令牌只保存哈希；
- 日志不记录令牌、SMB 凭据或完整私密路径；
- CORS 默认关闭跨域；
- 默认不启用 UPnP、端口映射或公网发现；
- 依赖和发布产物提供校验值与软件物料清单；
- Android 客户端不申请与功能无关的权限。

未来如支持公网访问，必须单独设计 TLS、速率限制、会话管理和威胁模型，不能直接复用“可信局域网”假设。

## 可观测性与故障降级

服务端至少提供：

- 版本、架构和启动时间；
- 媒体源可用状态；
- 最近扫描时间与错误摘要；
- 索引视频数和待处理任务数；
- 当前播放连接数；
- 不包含敏感路径的结构化日志。

降级原则：

- FFprobe 不可用：仍可索引文件，但缺少时长时不进入切片 Feed；
- 缩略图失败：使用客户端占位图，不阻断播放；
- SMB 来源离线：保留索引和用户状态，播放时返回明确错误；
- SQLite 暂时不可写：拒绝状态写入，不伪装成功；
- 某个视频不兼容：跳过该条并显示原因，不触发服务器转码。

## 测试策略

### 服务端

- 虚拟片段边界的表格驱动测试；
- HTTP Range、HEAD、416 和缓存验证器测试；
- 路径穿越和符号链接逃逸测试；
- 来源离线、扫描中断和文件变化测试；
- SQLite 迁移和并发写入测试；
- ARMv7 构建与低内存运行测试；
- 大文件和超过 4 GB 文件测试。

### Android

- Feed 切换与播放器生命周期测试；
- 5 分钟边界和继续观看测试；
- 进度、点赞和收藏幂等同步测试；
- 手势区域冲突测试；
- 横竖屏、后台恢复和画中画测试；
- 外挂/内嵌字幕、多音轨和不同编码样本测试；
- 断网、服务重启、来源离线和 Range 中断恢复测试。

### 兼容性样本

公开测试仓库不包含用户媒体。测试素材应来自明确允许再分发的短样本，并覆盖常见容器、视频编码、音频编码、字幕格式、旋转元数据和可变帧率。

## 计划中的仓库结构

```text
local-video-feed/
├── server/          # Go 服务端
├── android/         # Android 客户端
├── docs/            # 协议、架构决策和部署文档
├── deploy/          # systemd、Docker 和示例配置
├── testdata/        # 可再分发的小型测试描述/生成脚本
├── LICENSE
└── README.md
```

## 路线图

### Milestone 0：架构与协议

- [x] 明确虚拟切片和继续观看语义
- [x] 明确 SMB 与 HTTP 的职责边界
- [x] 明确低性能设备不做实时转码
- [x] 固化 API schema 和数据库迁移策略
- [ ] 确认最终项目名称（当前项目代码已选择 Apache-2.0）

### Milestone 1：可播放 MVP

- [x] Go 服务端扫描一个或多个本地目录
- [x] SQLite 媒体索引
- [x] 300 秒虚拟片段 Feed
- [x] 正确的 HTTP Range 流
- [x] Android 竖滑 Feed
- [x] LibVLC 原画播放
- [x] 继续观看完整视频

### Milestone 2：完整播放器与本地状态

- [x] 倍速、进度和适应/铺满
- [x] 全屏音量/亮度手势
- [ ] 自定义画面比例
- [x] 内嵌/外挂字幕与音轨选择
- [x] 断点续播
- [x] 点赞、收藏、隐藏和历史
- [x] 横屏和手动画中画
- [x] 控制锁定、长按加速、清屏
- [x] 本机截图足迹和缓存管理

### Milestone 3：可部署与可维护

- [x] ARMv7/ARM64/AMD64 自动构建
- [x] systemd 服务模板（发行安装包待补）
- [ ] 可选 Docker 镜像
- [ ] 增量扫描与后台缩略图
- [ ] 配置备份、恢复和诊断命令
- [x] 海纳思及普通 Linux 部署文档（目标硬件验收待完成）

## 开源与合规

项目代码采用 Apache-2.0，完整文本见 `LICENSE`。首次公开发行前仍需完成第三方许可和原生库发行检查。

LibVLC 及其编解码依赖拥有各自许可证。Android 发布包必须保留对应版权声明、许可证文本和可替换/重新链接要求；第三方依赖清单不能用本项目许可证覆盖。部分音视频格式可能受到地区性专利或授权限制，发布者应基于目标分发地区独立评估。

## 贡献原则

- 优先保证源文件安全和协议正确性；
- 不以隐式转码掩盖播放兼容问题；
- 不为单一 NAS 品牌硬编码路径或管理接口；
- 新功能必须说明对 ARMv7/1 GB 基线的资源影响；
- 数据模型和 API 的破坏性变更必须提供迁移方案；
- 安全问题应通过私密渠道报告，公开仓库建立后补充 `SECURITY.md`。
