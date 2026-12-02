# 更新日志 (Changelog)

本项目所有重要的视觉、交互与架构变更均记录在此文件中。格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)。

---

## [Unreleased] - 2026-12-01

围绕 **Warm Obsidian & Champagne（暖炭黑 × 象牙白 × 香槟金）** 影院美学，对 Android 客户端进行了从底层色彩、定制矢量图标库到 GPU 着色器与空间玻璃交互的全面重设计。

### 新增 (Added)
- **实时流光溢彩银幕舞台（Live Video Ambilight）**（`CinemaEffects.kt`、`PlaybackEngine.kt`、`ImmersivePlayer.kt`）：
  - 新增极低开销的 `96px` 实时视频色样提取通道（`captureAmbientFrame`），播放横屏视频时以 `74dp` 高斯模糊与双层电影暗角实时晕染上下黑边幕布，并在首帧解码前预热历史缓存帧避免黑场跳变。
  - 横屏非全屏画面升级为带光学微高光描边与深景投影的悬浮圆角银幕，同时在「播放控制」面板中新增「流光溢彩环境光」实时开关并持久化偏好。
- **120fps 硬件级 AGSL 变形宽银幕着色器（GPU RuntimeShader）**（`CinemaEffects.kt`）：
  - 针对 Android 13+（API 33+）引入原生 AGSL 像素着色器 `AnamorphicAuroraBackdrop`（低版本自动回退至多层动态径向光晕），实时渲染高对比度 OLED 暗金焦散、宽银幕镜头横掠光束与 35mm 胶片微颗粒。
  - 连接页支持手指触控与滑动实时偏折光束中心；主要行动按钮引入斜切光学流光扫掠动效（`shimmerSweep`）。
- **全套手绘 1.55dp 极细几何矢量图标库**（`AppIcons.kt`、`ic_lvf.xml`）：
  - 新增 37 枚统一 `24×24` 光学网格、`1.55dp` 圆头线条的定制矢量图标（含选中微填色变体），100% 替换原有的默认 Google Material 图标。
  - 重绘应用桌面图标 `ic_lvf.xml`（暖炭黑底色 + 香槟金细光圈 + 暖白圆润播放标）。
- **灵动岛形态 HUD 与徕卡 35mm 游标刻度进度尺**（`PlayerControls.kt`）：
  - 顶部状态胶囊支持弹簧自适应形变（`animateContentSize`）：长按 2× 倍速展示 4 柱动态声波动画；亮度与音量调节展示发光液态金光束条。
  - 拖拽进度时新增随毫秒实时滚动的 **35mm 胶片游标刻度尺**、中心黄金游标针与带正负时间差（如 `+00:12`）的预览浮窗。
- **双击粒子冲击波与宽银幕边缘光波**（`PlayerControls.kt`、`PlayerGestures.kt`、`ImmersivePlayer.kt`）：
  - 发现页双击支持精确指尖坐标触发，同步渲染渐变扩散冲击波光环、14 颗带空气阻力与重力下坠的火花粒子及微倾上浮红心。
  - 全屏与完整视频页支持左右半屏连点累计快退/快进（`-10s / -20s / +10s / +20s`）及弧形边缘光波反馈。
- **足迹巨幅聚光灯卡片与缓存 260° 光学圆环仪表盘**（`FootprintScreens.kt`、`FootprintStore.kt`）：
  - `FootprintStore` 新增按 `assetId` 查询最新缓存截帧能力（`thumbnailForAsset`），使「收藏」「影片进度」「不喜欢的视频」及翻页预览卡片均能展示真实视频封面。
  - 足迹页首条记录升级为跨双列 **Spotlight 巨幅聚光灯卡片**（带背景模糊光晕与一键「继续观看」胶囊），其余记录采用双列画廊海报网格与人性化相对时间文案（“刚刚”“15 分钟前”“昨天 21:30”）。
  - 存储与缓存页新增进场弹簧扫掠的 **260° 发光多段圆环配额仪表盘**。
- **连接信息与防误触管理面板**（`FeedComponents.kt`）：
  - 新增 `ServerInfoSheet` 底部面板与呼吸脉冲在线雷达指示灯（`PulsingStatusOrb`），展示当前服务器地址、快捷重刷推荐流、缓存管理与切换服务器入口。
- **格式化与主题单元测试**（`ThemeFormatTest.kt`）：补充标题清洗、倍速格式化与相对时间分桶单测。

### 变更 (Changed)
- **色彩与材质体系重构**（`Theme.kt`、`MainActivity.kt`）：
  - 移除旧版冷蓝灰背景、高饱和玫红与密集套娃描边；确立暖炭黑（`#070706` / `#0C0B0A`）、柔和明度抬升表面（`#151412` / `#1F1D1A`）、暖象牙白文字（`#F3EFE6`）与克制香槟金（`#D6B57C`）体系。
  - 新增 VisionOS 风格斜切光学高光玻璃修饰符（`specularGlass`），全局时间戳、倍速、配额与进度百分比统一启用等宽数字排版（`tnum`）。
- **VisionOS 悬浮液态玻璃胶囊导航栏**（`FeedComponents.kt`、`MainActivity.kt`）：
  - 取消传统贴底实心导航栏，改为全屏内容通底滚动 + 底部悬浮烟熏玻璃胶囊 Dock，内置弹簧物理滑动选中光斑与底部香槟金微光灯条。
- **3D 空间透视翻页（Spatial Cinema Deck Pager）**（`MainActivity.kt`）：
  - `VerticalPager` 滑动时引入 `cameraDistance` 空间透视倾角（`rotationX`）、动态圆角形变（`0dp ↔ 28dp`）与香槟金追光边缘；非静止页新增带环境光的 `FeedPreviewCard` 消除切页黑屏闪烁。
- **熔金激光进度条与界面自动避让**（`PlayerControls.kt`、`ImmersivePlayer.kt`）：
  - 底部进度条空闲时保持 `2dp` 极细线条，拖拽时平滑增粗并点燃双层香槟金光晕与光学圆环滑块；拖拽或长按倍速时自动降低前景标题与操作栏不透明度以突出画面。
- **播放控制、字幕音轨与连接页体验升级**（`PlayerControls.kt`、`ImmersivePlayer.kt`、`FeedComponents.kt`）：
  - 播放控制面板升级为 2×4 弹性倍速胶囊网格、四宫格玻璃快捷磁贴与可折叠手势指南；字幕与音轨面板分组展示并高亮当前选中轨道及外挂字幕下载状态。
  - 连接页改为外置清晰字段标签、支持口令明文/密文切换及键盘 `Next / Done` 焦点联动。

### 修复 (Fixed)
- **消除切视频缓冲时前景界面闪黑**（`ImmersivePlayer.kt`）：将加载遮罩层移至视频视图之后、前景操作层之前，并提早首帧截图时机，确保滑动切片时标题与按钮稳定不闪烁且短片段也能可靠留存足迹封面。
- **修复顶栏刘海屏遮挡与横屏按钮重叠**（`MainActivity.kt`、`FeedComponents.kt`、`ImmersivePlayer.kt`）：浏览页改用独立结构化顶栏 `PageHeader` 并恢复系统状态栏显示，移除硬编码顶部偏移；重新校准横屏视频右侧操作栏高度，避免压住 16:9 画面底边。
- **修复顶栏设置按钮一键误触断连**（`MainActivity.kt`）：点击右上角服务器图标不再直接清空会话退回登录页，改为弹出服务器状态面板确认后再切换。

---

## [0.1.4-dev] - 2026-10-26

### 新增 (Added)
- **Go 服务端（`lvf`）**：支持本地目录与挂载盘扫描、`ffprobe` 元数据索引、虚拟片段 Feed 编排、HTTP Range 原文件零拷贝直传、访问令牌鉴权，以及喜欢/收藏/屏蔽/观看进度持久化。
- **Android 客户端首发预览版**：基于 Jetpack Compose 与 LibVLC 实现竖滑片段发现流、无缝续播完整视频、全屏手势控制（长按 2× 倍速、双指清屏、亮度/音量/进度手势）、本机 SQLite 浏览足迹与 64 MiB 视频分块预取缓存。
- **文档与工程化交付**：提供 Linux 多架构构建（ARMv7 / ARM64 / AMD64）、systemd 部署配置、OpenAPI 规范及宣传片生成工程。
