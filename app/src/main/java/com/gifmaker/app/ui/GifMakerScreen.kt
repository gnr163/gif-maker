package com.gifmaker.app.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gifmaker.app.model.GifPreset
import com.gifmaker.app.ui.components.EncodingProgressDialog
import com.gifmaker.app.ui.components.FfmpegParamsPanel
import com.gifmaker.app.ui.components.GifResultPreviewDialog
import com.gifmaker.app.ui.components.VideoPreviewPlayer
import com.gifmaker.app.ui.components.VideoTrimTimeline
import com.gifmaker.app.ui.theme.StudioAccent
import com.gifmaker.app.ui.theme.StudioBackground
import com.gifmaker.app.ui.theme.StudioBorder
import com.gifmaker.app.ui.theme.StudioPrimary
import com.gifmaker.app.ui.theme.StudioPrimaryContainer
import com.gifmaker.app.ui.theme.StudioSurface
import com.gifmaker.app.ui.theme.StudioTextSecondary
import com.gifmaker.app.util.MediaUtils
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GifMakerScreen(
    viewModel: MainViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onVideoSelected(uri)
        }
    }

    val openPicker = {
        videoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }

    LaunchedEffect(state.message) {
        state.message?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        containerColor = StudioBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "GifMaker Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        state.videoInfo?.let { info ->
                            Text(
                                text = info.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (state.videoInfo != null) {
                        TextButton(onClick = openPicker) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("换视频")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = StudioBackground,
                    titleContentColor = Color.White
                )
            )
        },
        bottomBar = {
            val video = state.videoInfo
            if (video != null) {
                BottomExportBar(
                    videoInfo = video,
                    config = state.config,
                    isEncoding = state.isEncoding,
                    onExportClick = { viewModel.startConvert() }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                state.isImportingVideo -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = StudioAccent)
                        Text("正在解析视频元数据...", color = StudioTextSecondary)
                    }
                }

                state.videoInfo == null -> {
                    EmptyPickerLanding(
                        onPickVideo = openPicker,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    )
                }

                else -> {
                    val video = state.videoInfo!!
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. Video preview player (loops trimmed range, previews crop/rotate/speed)
                        VideoPreviewPlayer(
                            videoInfo = video,
                            config = state.config,
                            seekPreviewRequest = state.seekPreviewRequest,
                            onCurrentPositionChanged = viewModel::updateCurrentPlayPos,
                            onCustomCropChange = viewModel::updateCustomCropRect,
                            onToggleCustomCrop = viewModel::toggleCustomCrop
                        )

                        // 2. Filmstrip trim timeline
                        VideoTrimTimeline(
                            videoKey = video.localPath,
                            durationMs = video.durationMs,
                            startMs = state.config.startMs,
                            endMs = state.config.endMs,
                            currentPosMs = state.currentPlayPosMs,
                            speed = state.config.speed,
                            thumbnails = state.thumbnails,
                            onTrimChange = viewModel::updateTrimRange
                        )

                        // 3. Quick Presets strip
                        PresetStrip(
                            selectedPreset = state.selectedPreset,
                            onSelectPreset = viewModel::applyPreset
                        )

                        // 4. Interactive FFmpeg parameters panel
                        FfmpegParamsPanel(
                            videoInfo = video,
                            config = state.config,
                            onConfigChange = viewModel::updateConfig,
                            onCopyCommandToast = { viewModel.showMessage("已复制 FFmpeg 命令") }
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }

    if (state.isEncoding) {
        EncodingProgressDialog(
            progress = state.encodeProgress,
            logs = state.encodeLogs,
            onCancel = viewModel::cancelConvert
        )
    }

    state.gifResult?.let { result ->
        GifResultPreviewDialog(
            result = result,
            isSaved = state.isSavedToGallery,
            isSaving = state.isSavingToGallery,
            onSaveToGallery = viewModel::saveGifToGallery,
            onShare = {
                val intent = MediaUtils.buildShareIntent(context, File(result.filePath))
                context.startActivity(Intent.createChooser(intent, "分享 GIF"))
            },
            onDismiss = viewModel::dismissGifResult
        )
    }
}

@Composable
private fun EmptyPickerLanding(
    onPickVideo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(StudioPrimaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Movie,
                contentDescription = null,
                tint = StudioAccent,
                modifier = Modifier.size(44.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "基于 FFmpeg 的专业视频转 GIF 工具",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "可视化时间剪裁与区间循环预览，交互式调节 FPS、分辨率、调色板色数、抖动算法、裁剪比例、倍速与色彩滤镜，实时预览生成的 FFmpeg 命令。",
            style = MaterialTheme.typography.bodyMedium,
            color = StudioTextSecondary
        )

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            onClick = onPickVideo,
            colors = ButtonDefaults.buttonColors(
                containerColor = StudioPrimary,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Icon(Icons.Default.VideoLibrary, contentDescription = null)
            Spacer(modifier = Modifier.size(10.dp))
            Text(
                text = "从相册选择视频",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FeatureCard(
                icon = Icons.Default.Tune,
                title = "参数全交互",
                desc = "Palette / Dither / Scale",
                modifier = Modifier.weight(1f)
            )
            FeatureCard(
                icon = Icons.Default.AutoAwesome,
                title = "高画质调色板",
                desc = "动态 256 色防失真",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun FeatureCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = StudioSurface
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = StudioAccent, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
        }
    }
}

@Composable
private fun PresetStrip(
    selectedPreset: GifPreset?,
    onSelectPreset: (GifPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "快捷预设",
            style = MaterialTheme.typography.labelMedium,
            color = StudioTextSecondary,
            modifier = Modifier.padding(start = 4.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GifPreset.entries.forEach { preset ->
                val isSelected = selectedPreset == preset
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) StudioPrimaryContainer else StudioSurface)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) StudioPrimary else StudioBorder,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectPreset(preset) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) StudioAccent else Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = preset.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomExportBar(
    videoInfo: com.gifmaker.app.model.VideoInfo,
    config: com.gifmaker.app.model.GifConfig,
    isEncoding: Boolean,
    onExportClick: () -> Unit
) {
    val estDim = config.estimateOutputDimensions(videoInfo)
    val dimStr = if (estDim != null) "${estDim.first}×${estDim.second}" else "原尺寸"
    val durStr = MediaUtils.formatTimeMs(config.outputDurationMs)

    Surface(
        color = StudioSurface,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$dimStr · ${config.fps}fps · $durStr",
                    style = MaterialTheme.typography.labelLarge,
                    color = StudioAccent,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (config.usePalette) {
                        "调色板 ${config.maxColors}色 · ${config.dither.label}"
                    } else {
                        "快速模式（无自定义调色板）"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextSecondary
                )
            }

            Button(
                onClick = onExportClick,
                enabled = !isEncoding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("生成 GIF", fontWeight = FontWeight.Bold)
            }
        }
    }
}
