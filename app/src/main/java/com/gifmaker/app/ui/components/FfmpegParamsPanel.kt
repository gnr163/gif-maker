package com.gifmaker.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gifmaker.app.ffmpeg.FfmpegCommandBuilder
import com.gifmaker.app.model.CropAspectRatio
import com.gifmaker.app.model.DitherAlgorithm
import com.gifmaker.app.model.GifConfig
import com.gifmaker.app.model.NormalizedCropRect
import com.gifmaker.app.model.PaletteStatsMode
import com.gifmaker.app.model.ScaleAlgorithm
import com.gifmaker.app.model.VideoInfo
import com.gifmaker.app.ui.theme.StudioAccent
import com.gifmaker.app.ui.theme.StudioBackground
import com.gifmaker.app.ui.theme.StudioBorder
import com.gifmaker.app.ui.theme.StudioPrimary
import com.gifmaker.app.ui.theme.StudioPrimaryContainer
import com.gifmaker.app.ui.theme.StudioSurface
import com.gifmaker.app.ui.theme.StudioSurfaceVariant
import com.gifmaker.app.ui.theme.StudioTextSecondary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FfmpegParamsPanel(
    videoInfo: VideoInfo,
    config: GifConfig,
    onConfigChange: (GifConfig) -> Unit,
    onCopyCommandToast: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("基础参数", "画质调色板", "画面滤镜", "FFmpeg命令")

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = StudioSurface,
                contentColor = StudioPrimary,
                divider = { HorizontalDivider(color = StudioBorder) }
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (selectedTab) {
                    0 -> BasicParamsTab(videoInfo, config, onConfigChange)
                    1 -> PaletteQualityTab(config, onConfigChange)
                    2 -> TransformFilterTab(config, onConfigChange)
                    3 -> CommandPreviewTab(videoInfo, config, onConfigChange, onCopyCommandToast)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BasicParamsTab(
    videoInfo: VideoInfo,
    config: GifConfig,
    onConfigChange: (GifConfig) -> Unit
) {
    val estimatedDim = config.estimateOutputDimensions(videoInfo)

    // 1. FPS
    ParamHeader(
        title = "帧率 (fps)",
        valueText = "${config.fps} FPS",
        tag = "fps=${config.fps}"
    )
    Slider(
        value = config.fps.toFloat(),
        onValueChange = { onConfigChange(config.copy(fps = it.roundToInt().coerceIn(5, 30))) },
        valueRange = 5f..30f,
        steps = 24,
        colors = studioSliderColors()
    )
    ChipRow(
        items = listOf(10, 12, 15, 20, 24, 30),
        selected = config.fps,
        labelOf = { "${it}fps" },
        onSelect = { onConfigChange(config.copy(fps = it)) }
    )

    HorizontalDivider(color = StudioBorder)

    // 2. Width / Resolution
    val dimText = if (estimatedDim != null) {
        "${estimatedDim.first} × ${estimatedDim.second}"
    } else if (config.width == 0) {
        "原始尺寸"
    } else {
        "${config.width}px 宽"
    }
    ParamHeader(
        title = "输出分辨率 (scale)",
        valueText = dimText,
        tag = if (config.width == 0) "原宽" else "scale=${config.width}:-1"
    )
    val widthPresets = listOf(240, 320, 480, 640, 720, 1080, 0)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        widthPresets.forEach { w ->
            FilterChip(
                selected = config.width == w,
                onClick = { onConfigChange(config.copy(width = w)) },
                label = {
                    Text(
                        text = if (w == 0) "原尺寸" else "${w}p",
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                colors = studioChipColors()
            )
        }
    }

    HorizontalDivider(color = StudioBorder)

    // 3. Playback Speed
    ParamHeader(
        title = "播放倍速 (setpts)",
        valueText = String.format(Locale.US, "%.2fx", config.speed),
        tag = if (config.speed == 1f) "原速" else "setpts=${String.format(Locale.US, "%.2f", 1f / config.speed)}*PTS"
    )
    ChipRow(
        items = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f),
        selected = config.speed,
        labelOf = { "${it}x" },
        onSelect = { onConfigChange(config.copy(speed = it)) }
    )

    HorizontalDivider(color = StudioBorder)

    // 4. Loop count
    ParamHeader(
        title = "循环播放 (-loop)",
        valueText = when (config.loopCount) {
            0 -> "无限循环"
            -1 -> "仅播一次"
            else -> "循环 ${config.loopCount} 次"
        },
        tag = "-loop ${config.loopCount}"
    )
    val loopOptions = listOf(0 to "无限循环", -1 to "播放一次", 2 to "2 次", 3 to "3 次")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        loopOptions.forEach { (value, label) ->
            FilterChip(
                selected = config.loopCount == value,
                onClick = { onConfigChange(config.copy(loopCount = value)) },
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                colors = studioChipColors()
            )
        }
    }

    HorizontalDivider(color = StudioBorder)

    // 5. Reverse output toggle
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "倒放输出",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioSurfaceVariant)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (config.reverse) "reverse" else "正放",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        ),
                        color = if (config.reverse) StudioAccent else StudioTextSecondary
                    )
                }
            }
            Text(
                text = "将截取片段的画面帧顺序反转后输出为 GIF",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary
            )
        }
        Switch(
            checked = config.reverse,
            onCheckedChange = { onConfigChange(config.copy(reverse = it)) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletteQualityTab(
    config: GifConfig,
    onConfigChange: (GifConfig) -> Unit
) {
    // Palette toggle
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "自定义调色板 (palettegen + paletteuse)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "针对当前视频动态生成最优 256 色以内的色板，画质远超默认通用色板",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary
            )
        }
        Switch(
            checked = config.usePalette,
            onCheckedChange = { onConfigChange(config.copy(usePalette = it)) }
        )
    }

    if (config.usePalette) {
        HorizontalDivider(color = StudioBorder)

        // Max Colors
        ParamHeader(
            title = "最大色彩数 (max_colors)",
            valueText = "${config.maxColors} 色",
            tag = "max_colors=${config.maxColors}"
        )
        Slider(
            value = config.maxColors.toFloat(),
            onValueChange = { onConfigChange(config.copy(maxColors = it.roundToInt().coerceIn(16, 256))) },
            valueRange = 16f..256f,
            colors = studioSliderColors()
        )
        ChipRow(
            items = listOf(32, 64, 128, 192, 256),
            selected = config.maxColors,
            labelOf = { "${it}色" },
            onSelect = { onConfigChange(config.copy(maxColors = it)) }
        )

        HorizontalDivider(color = StudioBorder)

        // Palette stats_mode
        ParamHeader(
            title = "调色板统计模式 (stats_mode)",
            valueText = config.statsMode.label,
            tag = "stats_mode=${config.statsMode.ffmpegValue}"
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PaletteStatsMode.entries.forEach { mode ->
                FilterChip(
                    selected = config.statsMode == mode,
                    onClick = { onConfigChange(config.copy(statsMode = mode)) },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                    colors = studioChipColors()
                )
            }
        }
        Text(
            text = config.statsMode.description,
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary
        )

        HorizontalDivider(color = StudioBorder)

        // Dither algorithm
        ParamHeader(
            title = "色彩抖动算法 (dither)",
            valueText = config.dither.label,
            tag = "dither=${config.dither.ffmpegValue}"
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DitherAlgorithm.entries.forEach { algo ->
                FilterChip(
                    selected = config.dither == algo,
                    onClick = { onConfigChange(config.copy(dither = algo)) },
                    label = { Text(algo.label, style = MaterialTheme.typography.labelMedium) },
                    colors = studioChipColors()
                )
            }
        }
        Text(
            text = config.dither.description,
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary
        )

        if (config.dither == DitherAlgorithm.BAYER) {
            ParamHeader(
                title = "Bayer 网格强度 (bayer_scale)",
                valueText = "${config.bayerScale}",
                tag = "bayer_scale=${config.bayerScale}"
            )
            Slider(
                value = config.bayerScale.toFloat(),
                onValueChange = { onConfigChange(config.copy(bayerScale = it.roundToInt().coerceIn(0, 5))) },
                valueRange = 0f..5f,
                steps = 4,
                colors = studioSliderColors()
            )
            Text(
                text = "0 = 纹理最细腻体积较大，5 = 压缩率最高但网格更明显（推荐 2~3）",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary
            )
        }
    }

    HorizontalDivider(color = StudioBorder)

    // Scale algorithm
    ParamHeader(
        title = "缩放插值算法 (flags)",
        valueText = config.scaleAlgorithm.label,
        tag = "flags=${config.scaleAlgorithm.ffmpegFlag}"
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ScaleAlgorithm.entries.forEach { algo ->
            FilterChip(
                selected = config.scaleAlgorithm == algo,
                onClick = { onConfigChange(config.copy(scaleAlgorithm = algo)) },
                label = { Text(algo.label, style = MaterialTheme.typography.labelMedium) },
                colors = studioChipColors()
            )
        }
    }
    Text(
        text = config.scaleAlgorithm.description,
        style = MaterialTheme.typography.bodySmall,
        color = StudioTextSecondary
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransformFilterTab(
    config: GifConfig,
    onConfigChange: (GifConfig) -> Unit
) {
    // Aspect ratio crop or custom interactive crop
    ParamHeader(
        title = "画面裁切 (crop)",
        valueText = config.cropAspectRatio.label,
        tag = when (config.cropAspectRatio) {
            CropAspectRatio.ORIGINAL -> "不裁切"
            CropAspectRatio.CUSTOM -> {
                val r = config.customCropRect.clamped()
                "${(r.width * 100).roundToInt()}%×${(r.height * 100).roundToInt()}%"
            }
            else -> "crop=${config.cropAspectRatio.label}"
        }
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        CropAspectRatio.entries.forEach { ratio ->
            FilterChip(
                selected = config.cropAspectRatio == ratio,
                onClick = { onConfigChange(config.copy(cropAspectRatio = ratio)) },
                label = { Text(ratio.label, style = MaterialTheme.typography.labelMedium) },
                colors = studioChipColors()
            )
        }
    }

    if (config.cropAspectRatio == CropAspectRatio.CUSTOM) {
        val rect = config.customCropRect.clamped()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "拖动上方视频裁切框四角/四边调整大小，拖动内部平移（起点 ${(rect.left * 100).roundToInt()}%, ${(rect.top * 100).roundToInt()}%）",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = {
                    onConfigChange(config.copy(customCropRect = NormalizedCropRect.DEFAULT))
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.size(4.dp))
                Text("重置", style = MaterialTheme.typography.labelSmall)
            }
        }
    }

    HorizontalDivider(color = StudioBorder)

    // Rotation & Flip & Reverse
    ParamHeader(
        title = "旋转与特效 (transpose / hflip / reverse)",
        valueText = "${config.rotationDegrees}°",
        tag = "几何变换"
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf(0, 90, 180, 270).forEach { deg ->
            FilterChip(
                selected = config.rotationDegrees == deg,
                onClick = { onConfigChange(config.copy(rotationDegrees = deg)) },
                label = { Text("${deg}°", style = MaterialTheme.typography.labelMedium) },
                colors = studioChipColors()
            )
        }
        FilterChip(
            selected = config.flipHorizontal,
            onClick = { onConfigChange(config.copy(flipHorizontal = !config.flipHorizontal)) },
            label = { Text("水平镜像", style = MaterialTheme.typography.labelMedium) },
            colors = studioChipColors()
        )
        FilterChip(
            selected = config.reverse,
            onClick = { onConfigChange(config.copy(reverse = !config.reverse)) },
            label = { Text("倒放 (reverse)", style = MaterialTheme.typography.labelMedium) },
            colors = studioChipColors()
        )
    }

    HorizontalDivider(color = StudioBorder)

    // Color adjustments (eq)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "色彩调节 (eq 滤镜)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium
        )
        TextButton(
            onClick = {
                onConfigChange(
                    config.copy(
                        brightness = 0f,
                        contrast = 1.0f,
                        saturation = 1.0f
                    )
                )
            }
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.size(4.dp))
            Text("重置色彩", style = MaterialTheme.typography.labelSmall)
        }
    }

    // Brightness
    ParamHeader(
        title = "亮度 (brightness)",
        valueText = String.format(Locale.US, "%+.2f", config.brightness),
        tag = null
    )
    Slider(
        value = config.brightness,
        onValueChange = { onConfigChange(config.copy(brightness = it)) },
        valueRange = -0.5f..0.5f,
        colors = studioSliderColors()
    )

    // Contrast
    ParamHeader(
        title = "对比度 (contrast)",
        valueText = String.format(Locale.US, "%.2f", config.contrast),
        tag = null
    )
    Slider(
        value = config.contrast,
        onValueChange = { onConfigChange(config.copy(contrast = it)) },
        valueRange = 0.5f..2.0f,
        colors = studioSliderColors()
    )

    // Saturation
    ParamHeader(
        title = "饱和度 (saturation)",
        valueText = String.format(Locale.US, "%.2f", config.saturation),
        tag = null
    )
    Slider(
        value = config.saturation,
        onValueChange = { onConfigChange(config.copy(saturation = it)) },
        valueRange = 0.0f..2.5f,
        colors = studioSliderColors()
    )
}

@Composable
private fun CommandPreviewTab(
    videoInfo: VideoInfo,
    config: GifConfig,
    onConfigChange: (GifConfig) -> Unit,
    onCopyCommandToast: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val commandText = remember(videoInfo.displayName, config) {
        FfmpegCommandBuilder.buildDisplayCommand(
            inputLabel = videoInfo.displayName,
            outputLabel = "output.gif",
            config = config
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "实时生成的 FFmpeg 命令",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "上方所有滑块与选项实时映射为下方命令",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary
            )
        }
        IconButton(
            onClick = {
                clipboard.setText(AnnotatedString(commandText))
                onCopyCommandToast()
            }
        ) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "复制命令",
                tint = StudioAccent
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioBackground)
            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(
            text = commandText,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp
            ),
            color = StudioAccent
        )
    }

    Spacer(modifier = Modifier.height(4.dp))

    OutlinedTextField(
        value = config.extraFlags,
        onValueChange = { onConfigChange(config.copy(extraFlags = it)) },
        label = { Text("自定义追加 FFmpeg 参数（可选）") },
        placeholder = { Text("例如: -threads 4 -gifflags +transdiff") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ParamHeader(
    title: String,
    valueText: String,
    tag: String?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            if (tag != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioSurfaceVariant)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        ),
                        color = StudioTextSecondary
                    )
                }
            }
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelLarge,
            color = StudioAccent,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun <T> ChipRow(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { item ->
            FilterChip(
                selected = item == selected,
                onClick = { onSelect(item) },
                label = { Text(labelOf(item), style = MaterialTheme.typography.labelMedium) },
                colors = studioChipColors()
            )
        }
    }
}

@Composable
private fun studioSliderColors() = SliderDefaults.colors(
    thumbColor = StudioPrimary,
    activeTrackColor = StudioPrimary,
    inactiveTrackColor = StudioSurfaceVariant
)

@Composable
private fun studioChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = StudioPrimaryContainer,
    selectedLabelColor = StudioAccent
)
