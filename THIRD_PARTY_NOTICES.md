# Third-Party Open Source Notices

This project's own source code is licensed under the **MIT + NO CLAUDE License (MITNC-1.0)** (see [LICENSE](./LICENSE)).

All third-party libraries bundled or dynamically linked in distributed builds (including APK releases) remain governed strictly by their respective original licenses below, and are **not** subject to the MITNC-1.0 terms.

---

## 1. FFmpeg & FFmpegKit (`dev.ffmpegkit-maintained:ffmpeg-kit-full`)

- **License**: GNU Lesser General Public License v3.0 (LGPL-3.0)
- **Usage**: Dynamically linked native libraries (`.so`) used for video-to-GIF transcoding and filtering.
- **Source Code**:
  - FFmpeg: https://ffmpeg.org/download.html (https://git.ffmpeg.org/ffmpeg.git)
  - FFmpegKit (maintained Android builds): https://github.com/arthenica/ffmpeg-kit and Maven Central `dev.ffmpegkit-maintained:ffmpeg-kit-full`
- **License Text**: https://www.gnu.org/licenses/lgpl-3.0.txt
- **Compliance Note**: This project uses the non-GPL `ffmpeg-kit-full` (LGPL) variant. Users may rebuild this application from source and replace or relink the LGPL libraries with compatible versions.

## 2. AndroidX, Jetpack Compose & Media3 (ExoPlayer)

- **License**: Apache License 2.0
- **Source Code**: https://github.com/androidx/androidx and https://github.com/androidx/media
- **License Text**: https://www.apache.org/licenses/LICENSE-2.0

## 3. Coil & coil-gif

- **License**: Apache License 2.0
- **Source Code**: https://github.com/coil-kt/coil
- **License Text**: https://www.apache.org/licenses/LICENSE-2.0

## 4. Kotlin & Kotlinx Coroutines

- **License**: Apache License 2.0
- **Source Code**: https://github.com/JetBrains/kotlin and https://github.com/Kotlin/kotlinx.coroutines
- **License Text**: https://www.apache.org/licenses/LICENSE-2.0
