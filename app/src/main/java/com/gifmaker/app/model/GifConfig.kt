package com.gifmaker.app.model

import android.net.Uri
import kotlin.math.roundToInt

data class VideoInfo(
    val uri: Uri,
    val localPath: String,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Float,
    val fileSizeBytes: Long,
    val rotation: Int = 0
) {
    val effectiveWidth: Int
        get() = if (rotation == 90 || rotation == 270) height else width

    val effectiveHeight: Int
        get() = if (rotation == 90 || rotation == 270) width else height
}

enum class CropAspectRatio(
    val label: String,
    val ratio: Float?
) {
    ORIGINAL("原比例", null),
    CUSTOM("自定义", null),
    SQUARE_1_1("1:1", 1f),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_9_16("9:16", 9f / 16f)
}

data class NormalizedCropRect(
    val left: Float = 0.1f,
    val top: Float = 0.1f,
    val right: Float = 0.9f,
    val bottom: Float = 0.9f
) {
    val width: Float get() = (right - left).coerceIn(0.05f, 1f)
    val height: Float get() = (bottom - top).coerceIn(0.05f, 1f)

    fun clamped(minSize: Float = 0.12f): NormalizedCropRect {
        val l = left.coerceIn(0f, 1f - minSize)
        val t = top.coerceIn(0f, 1f - minSize)
        val r = right.coerceIn(l + minSize, 1f)
        val b = bottom.coerceIn(t + minSize, 1f)
        return NormalizedCropRect(l, t, r, b)
    }

    companion object {
        val FULL = NormalizedCropRect(0f, 0f, 1f, 1f)
        val DEFAULT = NormalizedCropRect(0.1f, 0.1f, 0.9f, 0.9f)
    }
}

enum class ScaleAlgorithm(
    val label: String,
    val ffmpegFlag: String,
    val description: String
) {
    LANCZOS("Lanczos", "lanczos", "锐利清晰，推荐首选"),
    BICUBIC("Bicubic", "bicubic", "平滑均衡，自然过渡"),
    BILINEAR("Bilinear", "bilinear", "速度较快，略柔和"),
    NEIGHBOR("Neighbor", "neighbor", "硬边像素风效果")
}

enum class DitherAlgorithm(
    val label: String,
    val ffmpegValue: String,
    val description: String
) {
    BAYER("Bayer", "bayer", "网格抖动，体积小、噪点少"),
    FLOYD_STEINBERG("Floyd", "floyd_steinberg", "误差扩散，色彩过渡细腻"),
    SIERRA2_4A("Sierra2_4a", "sierra2_4a", "高质量均衡，FFmpeg 默认"),
    HECKBERT("Heckbert", "heckbert", "经典算法，略偏颗粒感"),
    NONE("无抖动", "none", "色块干净，动画/纯色体积最小")
}

enum class PaletteStatsMode(
    val label: String,
    val ffmpegValue: String,
    val description: String
) {
    DIFF("Diff (动态优化)", "diff", "优先分配色彩给运动区域，画质最佳"),
    FULL("Full (全局统计)", "full", "统计整个画面，适合场景切换多的视频"),
    SINGLE("Single (逐帧调色板)", "single", "每帧独立调色板，色彩最准但体积较大")
}

data class GifConfig(
    val startMs: Long = 0L,
    val endMs: Long = 5_000L,
    val fps: Int = 15,
    val width: Int = 480, // 0 = keep original width
    val speed: Float = 1.0f,
    val loopCount: Int = 0, // 0 = infinite, -1 = no loop, N = loop N times
    val usePalette: Boolean = true,
    val maxColors: Int = 128,
    val statsMode: PaletteStatsMode = PaletteStatsMode.DIFF,
    val dither: DitherAlgorithm = DitherAlgorithm.BAYER,
    val bayerScale: Int = 3, // 0..5, lower = less crosshatch, larger file
    val scaleAlgorithm: ScaleAlgorithm = ScaleAlgorithm.LANCZOS,
    val cropAspectRatio: CropAspectRatio = CropAspectRatio.ORIGINAL,
    val customCropRect: NormalizedCropRect = NormalizedCropRect.DEFAULT,
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
    val flipHorizontal: Boolean = false,
    val reverse: Boolean = false,
    val brightness: Float = 0f, // -0.5 .. 0.5
    val contrast: Float = 1.0f, // 0.5 .. 2.0
    val saturation: Float = 1.0f, // 0.0 .. 2.5
    val extraFlags: String = ""
) {
    val trimDurationMs: Long
        get() = (endMs - startMs).coerceAtLeast(100L)

    val outputDurationMs: Long
        get() = (trimDurationMs / speed.coerceAtLeast(0.25f)).toLong().coerceAtLeast(100L)

    fun estimateOutputDimensions(video: VideoInfo?): Pair<Int, Int>? {
        if (video == null || video.effectiveWidth <= 0 || video.effectiveHeight <= 0) return null
        var w = video.effectiveWidth.toFloat()
        var h = video.effectiveHeight.toFloat()

        // Match FFmpeg filter order: rotate first, then crop, then scale
        if (rotationDegrees == 90 || rotationDegrees == 270) {
            val tmp = w
            w = h
            h = tmp
        }

        if (cropAspectRatio == CropAspectRatio.CUSTOM) {
            val rect = customCropRect.clamped()
            w *= rect.width
            h *= rect.height
        } else {
            val targetRatio = cropAspectRatio.ratio
            if (targetRatio != null) {
                val currentRatio = w / h
                if (currentRatio > targetRatio) {
                    w = h * targetRatio
                } else {
                    h = w / targetRatio
                }
            }
        }

        val finalW: Int
        val finalH: Int
        if (width > 0) {
            finalW = width
            finalH = ((h * width) / w.coerceAtLeast(1f)).roundToInt().coerceAtLeast(2)
        } else {
            finalW = (w.roundToInt() / 2 * 2).coerceAtLeast(2)
            finalH = (h.roundToInt() / 2 * 2).coerceAtLeast(2)
        }
        return finalW to finalH
    }
}

enum class GifPreset(
    val label: String,
    val subtitle: String,
    val apply: (GifConfig) -> GifConfig
) {
    MEME(
        label = "表情包",
        subtitle = "12fps · 320px · 64色",
        apply = {
            it.copy(
                fps = 12,
                width = 320,
                usePalette = true,
                maxColors = 64,
                statsMode = PaletteStatsMode.DIFF,
                dither = DitherAlgorithm.BAYER,
                bayerScale = 4,
                scaleAlgorithm = ScaleAlgorithm.LANCZOS
            )
        }
    ),
    BALANCED(
        label = "均衡推荐",
        subtitle = "15fps · 480px · 128色",
        apply = {
            it.copy(
                fps = 15,
                width = 480,
                usePalette = true,
                maxColors = 128,
                statsMode = PaletteStatsMode.DIFF,
                dither = DitherAlgorithm.BAYER,
                bayerScale = 3,
                scaleAlgorithm = ScaleAlgorithm.LANCZOS
            )
        }
    ),
    HD_SMOOTH(
        label = "高清丝滑",
        subtitle = "24fps · 720px · 256色",
        apply = {
            it.copy(
                fps = 24,
                width = 720,
                usePalette = true,
                maxColors = 256,
                statsMode = PaletteStatsMode.DIFF,
                dither = DitherAlgorithm.SIERRA2_4A,
                scaleAlgorithm = ScaleAlgorithm.LANCZOS
            )
        }
    ),
    ULTRA(
        label = "极清原画",
        subtitle = "30fps · 原宽 · 逐帧色板",
        apply = {
            it.copy(
                fps = 30,
                width = 0,
                usePalette = true,
                maxColors = 256,
                statsMode = PaletteStatsMode.SINGLE,
                dither = DitherAlgorithm.FLOYD_STEINBERG,
                scaleAlgorithm = ScaleAlgorithm.LANCZOS
            )
        }
    )
}

data class GifResult(
    val filePath: String,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val encodeTimeMs: Long,
    val commandUsed: String
)
