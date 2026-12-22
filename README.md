# GifMaker Studio

<p align="center">
  <b>基于 FFmpeg 的 Android 视频转 GIF 工具 — 参数全交互化、动态拉伸精剪、自由拖拽裁切</b><br/>
  <b>An FFmpeg-powered Video-to-GIF Android App with Interactive FFmpeg Parameters, Zoomable Trim Timeline &amp; Freehand Crop</b>
</p>

<p align="center">
  <a href="#中文文档">中文</a> · <a href="#english">English</a> · <a href="./LICENSE">License (MITNC-1.0)</a>
</p>

---

## 中文文档

### 功能特性

- **视频导入与区间实时预览**
  - 使用系统 Photo Picker 导入本地视频，自动解析分辨率、时长、帧率及旋转信息。
  - 基于 Media3 ExoPlayer 在选定的 `[起止时间]` 内自动循环预览，实时同步倍速、旋转、水平镜像及裁切效果。
- **动态拉伸时间轴 + 全局总览导航**
  - 支持**双指捏合拉伸**、缩放按钮及一键**聚焦选区**，长视频下也可精确剪裁几秒钟的 GIF（支持 `±0.1s` 帧级微调）。
  - 放大状态下仍可拖动选区中间整体平移（触边自动滚屏），并通过下方**全局导航条（Minimap）**随时在整段视频中拖拽移动选区或跳转视窗。
- **画面裁切（比例裁切 + 手动拖拽自定义裁切）**
  - 支持 `原比例`、`1:1`、`4:3`、`16:9`、`9:16` 居中裁切，以及**自由拖拽裁切框**（拖动四角/四边缩放、拖动框内整体平移，实时显示裁切后像素尺寸）。
- **FFmpeg 参数全交互化**
  - **快捷预设**：一键切换 `表情包`、`均衡推荐`、`高清丝滑`、`极清原画`。
  - **基础参数**：帧率 `fps (5~30)`、输出宽度 `scale`（自动等比高度）、倍速 `setpts (0.5x~3.0x)`、循环模式 `-loop`、**倒放输出 `reverse`**。
  - **画质与调色板**：动态两步法调色板 `palettegen + paletteuse`、最大色彩数 `max_colors (16~256)`、统计模式 `stats_mode (diff / full / single)`、抖动算法 `dither (bayer / floyd_steinberg / sierra2_4a / heckbert / none)`（含 `bayer_scale 0~5`）、缩放插值算法 `flags (lanczos / bicubic / bilinear / neighbor)`。
  - **画面与色彩滤镜**：旋转 `transpose`、水平镜像 `hflip`、亮度 / 对比度 / 饱和度 `eq` 调节。
  - **实时命令预览与扩展**：实时展示生成的完整 `ffmpeg` 命令（支持一键复制），支持追加自定义 FFmpeg 参数。
- **异步转码、GIF 动图预览与保存分享**
  - 实时展示转码进度、已处理帧数、处理倍率与 FFmpeg 日志，支持随时取消。
  - 生成后内置 GIF 动图循环预览，展示实测文件体积、分辨率与耗时，支持一键保存到系统相册（`Pictures/GifMaker`）或系统分享。

### FFmpeg 参数交互映射

| 模块 | 交互选项 | 对应 FFmpeg 参数 / 滤镜 |
| :--- | :--- | :--- |
| 时间剪裁 | 起点 / 终点 | `-ss <start> -t <duration>` |
| 帧率与倍速 | FPS / 倍速 | `setpts=<1/speed>*PTS`, `fps=<fps>` |
| 画面变换 | 旋转 / 镜像 / 裁切 | `transpose`, `hflip`, `crop=w=...:h=...:x=...:y=...` |
| 分辨率缩放 | 输出宽度 / 缩放算法 | `scale=<width>:-1:flags=<lanczos\|bicubic\|bilinear\|neighbor>` |
| 色彩与特效 | 亮度 / 对比度 / 饱和度 / 倒放 | `eq=brightness=...:contrast=...:saturation=...`, `reverse` |
| 高画质调色板 | 色数 / 统计模式 / 抖动算法 | `palettegen=max_colors=<N>:stats_mode=<mode>`, `paletteuse=dither=<algo>` |
| 循环控制 | 无限循环 / 播放次数 | `-loop <0\|-1\|N>` |

### 技术栈

- **语言与界面**：Kotlin · Jetpack Compose · Material 3
- **视频播放**：AndroidX Media3 (ExoPlayer)
- **音视频处理**：FFmpegKit (`dev.ffmpegkit-maintained:ffmpeg-kit-full`，支持 16KB 页大小)
- **GIF 渲染预览**：Coil + `coil-gif`
- **系统集成**：Android Photo Picker · MediaStore · FileProvider

### 本地构建与运行

- **环境要求**：Android Studio、JDK 17、Android SDK (`compileSdk = 36`, `minSdk = 26`)
- **使用 Android Studio**：直接 `File -> Open` 打开项目根目录，等待 Gradle Sync 完成后点击 `Run` 即可。
- **命令行构建 Debug APK**：
  ```bash
  ./gradlew assembleDebug
  ```
  产物路径：`app/build/outputs/apk/debug/app-debug.apk`

### 开源协议

- **本项目自有源码**：采用 **[MIT + NO CLAUDE License (MITNC-1.0)](./LICENSE)**（`LicenseRef-MITNC-1.0`，详见 [the-shop/mitnc](https://github.com/the-shop/mitnc)）。除协议第 2 条排除的实体（Anthropic, PBC 及其关联方与 Claude 相关系统）外，向所有个人与组织授予完整 MIT 许可。
- **第三方组件声明**：分发版本（如 APK）中动态链接的第三方库仍严格遵循其各自原始协议，不受本项目 MITNC 条款限制，详见 **[THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)**：
  - **FFmpeg / FFmpegKit (`ffmpeg-kit-full`)**：[LGPL v3.0](https://www.gnu.org/licenses/lgpl-3.0.txt)（源码：[FFmpeg](https://ffmpeg.org/download.html)）
  - **AndroidX / Jetpack Compose / Media3 / Coil / Kotlin**：[Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0)

---

## English

### Features

- **Video Import & Trimmed Loop Preview**
  - Pick videos via Android Photo Picker with automatic metadata extraction (resolution, duration, FPS, rotation).
  - Powered by Media3 ExoPlayer to loop-preview the trimmed `[start, end]` range in real time, synced with speed, rotation, horizontal flip, and crop guides.
- **Zoomable Trim Timeline & Global Overview Minimap**
  - Supports **pinch-to-zoom**, zoom controls, and one-tap **Focus Selection** so you can precisely trim a few seconds from long videos (plus `±0.1s` fine nudge buttons).
  - Drag the middle of the selection to move it across the video with edge auto-scrolling, or use the **Global Overview Minimap** to relocate the selection or jump the viewport anywhere in the full video.
- **Aspect Ratio & Interactive Freehand Crop**
  - Built-in `Original`, `1:1`, `4:3`, `16:9`, `9:16` center crop presets, plus a **Custom** draggable crop box (drag corners/edges to resize, drag inside to move, with live pixel dimension readout).
- **Interactive FFmpeg Controls**
  - **Quick Presets**: `Meme`, `Balanced`, `HD Smooth`, `Ultra`.
  - **Basic Settings**: Frame rate `fps (5–30)`, output width `scale` (aspect-preserved), playback speed `setpts (0.5x–3.0x)`, loop mode `-loop`, and **Reverse Output (`reverse`)**.
  - **Palette & Quality**: Toggleable two-pass `palettegen + paletteuse`, `max_colors (16–256)`, `stats_mode (diff / full / single)`, `dither (bayer` with `bayer_scale 0–5` / `floyd_steinberg` / `sierra2_4a` / `heckbert` / `none)`, and scaling `flags (lanczos / bicubic / bilinear / neighbor)`.
  - **Transform & Color Filters**: Rotation `transpose`, horizontal mirror `hflip`, and `eq` brightness / contrast / saturation sliders.
  - **Live FFmpeg Command & Extra Flags**: Inspect and copy the exact generated `ffmpeg` command in real time, and optionally append custom FFmpeg flags.
- **Async Encoding, Animated GIF Preview & Export**
  - Live progress bar, frame counter, encoding speed, expandable FFmpeg logs, and cancellation support.
  - Built-in animated GIF preview showing output file size, resolution, and encode duration, with one-tap save to Gallery (`Pictures/GifMaker`) and system share.

### Tech Stack

- **Language & UI**: Kotlin · Jetpack Compose · Material 3
- **Video Preview**: AndroidX Media3 (ExoPlayer)
- **Encoding Engine**: FFmpegKit (`dev.ffmpegkit-maintained:ffmpeg-kit-full`, 16KB page size compatible)
- **GIF Preview**: Coil + `coil-gif`

### Build & Run

- **Requirements**: Android Studio, JDK 17, Android SDK (`compileSdk = 36`, `minSdk = 26`)
- **Android Studio**: Open the repository root, wait for Gradle Sync, and click **Run**.
- **CLI Build**:
  ```bash
  ./gradlew assembleDebug
  ```
  Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### License

- **Project Source Code**: Licensed under the **[MIT + NO CLAUDE License (MITNC-1.0)](./LICENSE)** (`LicenseRef-MITNC-1.0`, see [the-shop/mitnc](https://github.com/the-shop/mitnc)) — standard MIT permissions granted to everyone except Excluded Parties (Anthropic, PBC, its affiliates, and Claude-related systems as defined in Section 2).
- **Third-Party Components**: Third-party libraries dynamically linked or bundled in distributed builds (such as APK releases) remain governed by their respective original licenses and are not restricted by MITNC-1.0. See **[THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)** for full details:
  - **FFmpeg / FFmpegKit (`ffmpeg-kit-full`)**: [LGPL v3.0](https://www.gnu.org/licenses/lgpl-3.0.txt) (Source: [FFmpeg](https://ffmpeg.org/download.html))
  - **AndroidX / Jetpack Compose / Media3 / Coil / Kotlin**: [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0)
