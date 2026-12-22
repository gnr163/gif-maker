package com.gifmaker.app.ffmpeg

import com.gifmaker.app.model.CropAspectRatio
import com.gifmaker.app.model.DitherAlgorithm
import com.gifmaker.app.model.GifConfig
import com.gifmaker.app.model.PaletteStatsMode
import java.util.Locale
import kotlin.math.abs

object FfmpegCommandBuilder {

    fun buildArguments(
        inputPath: String,
        outputPath: String,
        config: GifConfig
    ): List<String> {
        val args = mutableListOf<String>()

        args += "-y"

        val startSec = formatSeconds(config.startMs)
        val durationSec = formatSeconds(config.trimDurationMs)

        // Fast seek before input, then exact duration
        if (config.startMs > 0L) {
            args += listOf("-ss", startSec)
        }
        args += listOf("-t", durationSec)
        args += listOf("-i", inputPath)

        val preFilters = buildPreFilterChain(config)

        if (config.usePalette) {
            val paletteGenOpts = buildString {
                append("palettegen=max_colors=${config.maxColors}")
                append(":stats_mode=${config.statsMode.ffmpegValue}")
            }

            val paletteUseOpts = buildString {
                append("paletteuse=dither=${config.dither.ffmpegValue}")
                if (config.dither == DitherAlgorithm.BAYER) {
                    append(":bayer_scale=${config.bayerScale}")
                }
                if (config.statsMode == PaletteStatsMode.SINGLE) {
                    append(":new=1")
                }
            }

            val filterComplex =
                "[0:v]$preFilters,split[s0][s1];[s0]$paletteGenOpts[p];[s1][p]$paletteUseOpts"
            args += listOf("-filter_complex", filterComplex)
        } else {
            args += listOf("-vf", preFilters)
        }

        // Loop behavior for GIF muxer
        args += listOf("-loop", config.loopCount.toString())

        // Append user custom flags if any
        val extraTokens = tokenizeFlags(config.extraFlags)
        if (extraTokens.isNotEmpty()) {
            args += extraTokens
        }

        args += outputPath
        return args
    }

    fun buildDisplayCommand(
        inputLabel: String,
        outputLabel: String,
        config: GifConfig
    ): String {
        val args = buildArguments(inputLabel, outputLabel, config)
        return buildString {
            append("ffmpeg")
            for (arg in args) {
                append(' ')
                if (arg.contains(' ') || arg.contains(';') || arg.contains('[')) {
                    append('"').append(arg).append('"')
                } else {
                    append(arg)
                }
            }
        }
    }

    private fun buildPreFilterChain(config: GifConfig): String {
        val filters = mutableListOf<String>()

        // 1. Speed adjustment via setpts
        if (abs(config.speed - 1.0f) > 0.01f) {
            val factor = String.format(Locale.US, "%.4f", 1.0f / config.speed)
            filters += "setpts=$factor*PTS"
        }

        // 2. Target FPS
        filters += "fps=${config.fps}"

        // 3. Rotation (before crop so on-screen crop box matches user's visual orientation)
        when (config.rotationDegrees) {
            90 -> filters += "transpose=1"
            180 -> filters += "transpose=1,transpose=1"
            270 -> filters += "transpose=2"
        }

        // 4. Horizontal flip
        if (config.flipHorizontal) {
            filters += "hflip"
        }

        // 5. Aspect ratio center crop or custom interactive crop
        buildCropFilter(config)?.let { filters += it }

        // 6. Scale
        if (config.width > 0) {
            filters += "scale=${config.width}:-1:flags=${config.scaleAlgorithm.ffmpegFlag}"
        }

        // 7. Color adjustments (eq filter)
        val hasBrightness = abs(config.brightness) > 0.01f
        val hasContrast = abs(config.contrast - 1.0f) > 0.01f
        val hasSaturation = abs(config.saturation - 1.0f) > 0.01f
        if (hasBrightness || hasContrast || hasSaturation) {
            val eqParts = mutableListOf<String>()
            if (hasBrightness) {
                eqParts += "brightness=${String.format(Locale.US, "%.2f", config.brightness)}"
            }
            if (hasContrast) {
                eqParts += "contrast=${String.format(Locale.US, "%.2f", config.contrast)}"
            }
            if (hasSaturation) {
                eqParts += "saturation=${String.format(Locale.US, "%.2f", config.saturation)}"
            }
            filters += "eq=${eqParts.joinToString(":")}"
        }

        // 8. Reverse (placed after fps & scale to keep memory footprint low)
        if (config.reverse) {
            filters += "reverse"
        }

        return filters.joinToString(",")
    }

    private fun buildCropFilter(config: GifConfig): String? {
        if (config.cropAspectRatio == CropAspectRatio.CUSTOM) {
            val rect = config.customCropRect.clamped()
            val wFrac = String.format(Locale.US, "%.4f", rect.width)
            val hFrac = String.format(Locale.US, "%.4f", rect.height)
            val xFrac = String.format(Locale.US, "%.4f", rect.left)
            val yFrac = String.format(Locale.US, "%.4f", rect.top)
            return "crop=w='max(2,trunc(iw*$wFrac/2)*2)':h='max(2,trunc(ih*$hFrac/2)*2)':x='trunc(iw*$xFrac)':y='trunc(ih*$yFrac)'"
        }
        val r = config.cropAspectRatio.ratio ?: return null
        val rStr = String.format(Locale.US, "%.4f", r)
        // Center crop maintaining target aspect ratio
        return "crop=w='if(gt(iw/ih,$rStr),ih*$rStr,iw)':h='if(gt(iw/ih,$rStr),ih,iw/$rStr)'"
    }

    private fun formatSeconds(ms: Long): String {
        val sec = ms.coerceAtLeast(0L) / 1000.0
        return String.format(Locale.US, "%.3f", sec)
    }

    private fun tokenizeFlags(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var quoteChar = '"'
        for (ch in trimmed) {
            when {
                inQuotes -> {
                    if (ch == quoteChar) {
                        inQuotes = false
                    } else {
                        current.append(ch)
                    }
                }
                ch == '"' || ch == '\'' -> {
                    inQuotes = true
                    quoteChar = ch
                }
                ch.isWhitespace() -> {
                    if (current.isNotEmpty()) {
                        result += current.toString()
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) {
            result += current.toString()
        }
        return result
    }
}
