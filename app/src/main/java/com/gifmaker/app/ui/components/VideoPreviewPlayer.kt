package com.gifmaker.app.ui.components

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.gifmaker.app.model.CropAspectRatio
import com.gifmaker.app.model.GifConfig
import com.gifmaker.app.model.NormalizedCropRect
import com.gifmaker.app.model.VideoInfo
import com.gifmaker.app.ui.theme.StudioAccent
import com.gifmaker.app.ui.theme.StudioPrimary
import com.gifmaker.app.util.MediaUtils
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class CropDragHandle {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    RIGHT,
    TOP,
    BOTTOM,
    MOVE
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPreviewPlayer(
    videoInfo: VideoInfo,
    config: GifConfig,
    seekPreviewRequest: Pair<Long, Long>?, // (targetMs, requestId)
    onCurrentPositionChanged: (Long) -> Unit,
    onCustomCropChange: (NormalizedCropRect) -> Unit,
    onToggleCustomCrop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(config.startMs) }

    val exoPlayer = remember(videoInfo.localPath) {
        ExoPlayer.Builder(context).build().apply {
            val mediaItem = MediaItem.fromUri(Uri.fromFile(File(videoInfo.localPath)))
            setMediaItem(mediaItem)
            prepare()
            volume = 0f
            playWhenReady = true
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Sync playback speed with GIF speed setting
    LaunchedEffect(config.speed, exoPlayer) {
        exoPlayer.setPlaybackSpeed(config.speed.coerceIn(0.25f, 4.0f))
    }

    // Sync mute state
    LaunchedEffect(isMuted, exoPlayer) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    // Seek immediately when user drags trim handles
    LaunchedEffect(seekPreviewRequest) {
        if (seekPreviewRequest != null) {
            val targetMs = seekPreviewRequest.first.coerceIn(0L, videoInfo.durationMs)
            exoPlayer.seekTo(targetMs)
            currentPosMs = targetMs
            onCurrentPositionChanged(targetMs)
        }
    }

    // Loop playback inside [config.startMs, config.endMs]
    LaunchedEffect(exoPlayer, config.startMs, config.endMs) {
        while (true) {
            val pos = exoPlayer.currentPosition
            currentPosMs = pos
            onCurrentPositionChanged(pos)
            if (exoPlayer.isPlaying) {
                if (pos < config.startMs - 150L || pos >= config.endMs) {
                    exoPlayer.seekTo(config.startMs)
                }
            }
            delay(75L)
        }
    }

    val rotatedWidth = if (config.rotationDegrees == 90 || config.rotationDegrees == 270) {
        videoInfo.effectiveHeight
    } else {
        videoInfo.effectiveWidth
    }
    val rotatedHeight = if (config.rotationDegrees == 90 || config.rotationDegrees == 270) {
        videoInfo.effectiveWidth
    } else {
        videoInfo.effectiveHeight
    }

    val videoAspect = remember(rotatedWidth, rotatedHeight) {
        if (rotatedWidth > 0 && rotatedHeight > 0) {
            (rotatedWidth.toFloat() / rotatedHeight.toFloat()).coerceIn(0.55f, 2.2f)
        } else {
            16f / 9f
        }
    }

    val isCustomCrop = config.cropAspectRatio == CropAspectRatio.CUSTOM

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp, max = 300.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .then(
                if (!isCustomCrop) {
                    Modifier.clickable {
                        if (exoPlayer.isPlaying) {
                            exoPlayer.pause()
                        } else {
                            if (exoPlayer.currentPosition >= config.endMs - 80L ||
                                exoPlayer.currentPosition < config.startMs
                            ) {
                                exoPlayer.seekTo(config.startMs)
                            }
                            exoPlayer.play()
                        }
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(videoAspect)
                .fillMaxSize()
        ) {
            // Video surface with rotation & horizontal flip
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = config.rotationDegrees.toFloat()
                        scaleX = if (config.flipHorizontal) -1f else 1f
                    }
            )

            // Crop overlay (placed outside graphicsLayer so drag gestures match screen coordinates)
            when {
                isCustomCrop -> {
                    InteractiveCropOverlay(
                        cropRect = config.customCropRect,
                        onCropRectChange = onCustomCropChange,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                config.cropAspectRatio != CropAspectRatio.ORIGINAL -> {
                    CropOverlayGuide(
                        targetAspect = config.cropAspectRatio.ratio ?: 1f,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Top-left video / crop pixel info badge
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val badgeText = if (isCustomCrop && rotatedWidth > 0 && rotatedHeight > 0) {
                val rect = config.customCropRect.clamped()
                val cw = ((rotatedWidth * rect.width).roundToInt() / 2 * 2).coerceAtLeast(2)
                val ch = ((rotatedHeight * rect.height).roundToInt() / 2 * 2).coerceAtLeast(2)
                "裁切 ${cw}×${ch}"
            } else {
                "${rotatedWidth}×${rotatedHeight}"
            }
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = if (isCustomCrop) StudioAccent else Color.White
            )
            if (config.reverse) {
                Text(
                    text = "倒放",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioAccent
                )
            }
        }

        // Top-right quick toggle for interactive custom crop
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (isCustomCrop) StudioPrimary.copy(alpha = 0.9f)
                    else Color.Black.copy(alpha = 0.65f)
                )
                .clickable(onClick = onToggleCustomCrop)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Crop,
                contentDescription = "自由裁切",
                tint = if (isCustomCrop) Color.White else StudioAccent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isCustomCrop) "裁切中" else "自由裁切",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }

        // Bottom controls bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        if (exoPlayer.isPlaying) {
                            exoPlayer.pause()
                        } else {
                            if (exoPlayer.currentPosition >= config.endMs - 80L ||
                                exoPlayer.currentPosition < config.startMs
                            ) {
                                exoPlayer.seekTo(config.startMs)
                            }
                            exoPlayer.play()
                        }
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Text(
                    text = "${MediaUtils.formatTimeMs(currentPosMs)} / ${MediaUtils.formatTimeMs(videoInfo.durationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }

            IconButton(
                onClick = { isMuted = !isMuted },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isMuted) "取消静音" else "静音",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun InteractiveCropOverlay(
    cropRect: NormalizedCropRect,
    onCropRectChange: (NormalizedCropRect) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val cornerHitRadiusPx = with(density) { 28.dp.toPx() }
    val edgeHitTolerancePx = with(density) { 22.dp.toPx() }

    val latestRect by rememberUpdatedState(cropRect)
    val latestOnChange by rememberUpdatedState(onCropRectChange)

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }

    Canvas(
        modifier = modifier
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val w = boxSize.width.toFloat()
                        val h = boxSize.height.toFloat()
                        if (w <= 0f || h <= 0f) {
                            activeHandle = CropDragHandle.NONE
                            return@detectDragGestures
                        }
                        val rect = latestRect.clamped()
                        val l = rect.left * w
                        val t = rect.top * h
                        val r = rect.right * w
                        val b = rect.bottom * h

                        activeHandle = detectCropHandle(
                            point = startOffset,
                            left = l,
                            top = t,
                            right = r,
                            bottom = b,
                            cornerRadius = cornerHitRadiusPx,
                            edgeTolerance = edgeHitTolerancePx
                        )
                    },
                    onDragEnd = { activeHandle = CropDragHandle.NONE },
                    onDragCancel = { activeHandle = CropDragHandle.NONE },
                    onDrag = { change, dragAmount ->
                        if (activeHandle == CropDragHandle.NONE) return@detectDragGestures
                        val w = boxSize.width.toFloat()
                        val h = boxSize.height.toFloat()
                        if (w <= 0f || h <= 0f) return@detectDragGestures

                        change.consume()
                        val dx = dragAmount.x / w
                        val dy = dragAmount.y / h
                        val cur = latestRect.clamped()
                        val minSize = 0.12f

                        val updated = when (activeHandle) {
                            CropDragHandle.TOP_LEFT -> cur.copy(
                                left = (cur.left + dx).coerceIn(0f, cur.right - minSize),
                                top = (cur.top + dy).coerceIn(0f, cur.bottom - minSize)
                            )

                            CropDragHandle.TOP_RIGHT -> cur.copy(
                                right = (cur.right + dx).coerceIn(cur.left + minSize, 1f),
                                top = (cur.top + dy).coerceIn(0f, cur.bottom - minSize)
                            )

                            CropDragHandle.BOTTOM_LEFT -> cur.copy(
                                left = (cur.left + dx).coerceIn(0f, cur.right - minSize),
                                bottom = (cur.bottom + dy).coerceIn(cur.top + minSize, 1f)
                            )

                            CropDragHandle.BOTTOM_RIGHT -> cur.copy(
                                right = (cur.right + dx).coerceIn(cur.left + minSize, 1f),
                                bottom = (cur.bottom + dy).coerceIn(cur.top + minSize, 1f)
                            )

                            CropDragHandle.LEFT -> cur.copy(
                                left = (cur.left + dx).coerceIn(0f, cur.right - minSize)
                            )

                            CropDragHandle.RIGHT -> cur.copy(
                                right = (cur.right + dx).coerceIn(cur.left + minSize, 1f)
                            )

                            CropDragHandle.TOP -> cur.copy(
                                top = (cur.top + dy).coerceIn(0f, cur.bottom - minSize)
                            )

                            CropDragHandle.BOTTOM -> cur.copy(
                                bottom = (cur.bottom + dy).coerceIn(cur.top + minSize, 1f)
                            )

                            CropDragHandle.MOVE -> {
                                val rectW = cur.right - cur.left
                                val rectH = cur.bottom - cur.top
                                val newLeft = (cur.left + dx).coerceIn(0f, 1f - rectW)
                                val newTop = (cur.top + dy).coerceIn(0f, 1f - rectH)
                                NormalizedCropRect(
                                    left = newLeft,
                                    top = newTop,
                                    right = newLeft + rectW,
                                    bottom = newTop + rectH
                                )
                            }

                            CropDragHandle.NONE -> cur
                        }

                        latestOnChange(updated.clamped(minSize))
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val rect = cropRect.clamped()
        val left = rect.left * w
        val top = rect.top * h
        val right = rect.right * w
        val bottom = rect.bottom * h
        val cropW = right - left
        val cropH = bottom - top

        // Dimmed outside regions
        val maskColor = Color.Black.copy(alpha = 0.58f)
        if (left > 0f) drawRect(maskColor, Offset(0f, 0f), Size(left, h))
        if (right < w) drawRect(maskColor, Offset(right, 0f), Size(w - right, h))
        if (top > 0f) drawRect(maskColor, Offset(left, 0f), Size(cropW, top))
        if (bottom < h) drawRect(maskColor, Offset(left, bottom), Size(cropW, h - bottom))

        // Rule-of-thirds grid lines
        val gridColor = Color.White.copy(alpha = 0.35f)
        val gridStroke = 1.dp.toPx()
        for (i in 1..2) {
            val gx = left + cropW * i / 3f
            val gy = top + cropH * i / 3f
            drawLine(gridColor, Offset(gx, top), Offset(gx, bottom), strokeWidth = gridStroke)
            drawLine(gridColor, Offset(left, gy), Offset(right, gy), strokeWidth = gridStroke)
        }

        // Crop border
        drawRect(
            color = StudioAccent,
            topLeft = Offset(left, top),
            size = Size(cropW, cropH),
            style = Stroke(width = 2.dp.toPx())
        )

        // Highlighted corner L-brackets
        val cornerLen = 16.dp.toPx().coerceAtMost(minOf(cropW, cropH) / 3f)
        val cornerStroke = 3.5.dp.toPx()
        val handleColor = Color.White

        // Top-Left
        drawLine(handleColor, Offset(left, top), Offset(left + cornerLen, top), cornerStroke, StrokeCap.Round)
        drawLine(handleColor, Offset(left, top), Offset(left, top + cornerLen), cornerStroke, StrokeCap.Round)
        // Top-Right
        drawLine(handleColor, Offset(right, top), Offset(right - cornerLen, top), cornerStroke, StrokeCap.Round)
        drawLine(handleColor, Offset(right, top), Offset(right, top + cornerLen), cornerStroke, StrokeCap.Round)
        // Bottom-Left
        drawLine(handleColor, Offset(left, bottom), Offset(left + cornerLen, bottom), cornerStroke, StrokeCap.Round)
        drawLine(handleColor, Offset(left, bottom), Offset(left, bottom - cornerLen), cornerStroke, StrokeCap.Round)
        // Bottom-Right
        drawLine(handleColor, Offset(right, bottom), Offset(right - cornerLen, bottom), cornerStroke, StrokeCap.Round)
        drawLine(handleColor, Offset(right, bottom), Offset(right, bottom - cornerLen), cornerStroke, StrokeCap.Round)

        // Mid-edge pill handles
        val edgeBarLen = 18.dp.toPx().coerceAtMost(minOf(cropW, cropH) / 3f)
        val edgeStroke = 3.dp.toPx()
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        drawLine(StudioAccent, Offset(cx - edgeBarLen / 2f, top), Offset(cx + edgeBarLen / 2f, top), edgeStroke, StrokeCap.Round)
        drawLine(StudioAccent, Offset(cx - edgeBarLen / 2f, bottom), Offset(cx + edgeBarLen / 2f, bottom), edgeStroke, StrokeCap.Round)
        drawLine(StudioAccent, Offset(left, cy - edgeBarLen / 2f), Offset(left, cy + edgeBarLen / 2f), edgeStroke, StrokeCap.Round)
        drawLine(StudioAccent, Offset(right, cy - edgeBarLen / 2f), Offset(right, cy + edgeBarLen / 2f), edgeStroke, StrokeCap.Round)
    }
}

private fun detectCropHandle(
    point: Offset,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    cornerRadius: Float,
    edgeTolerance: Float
): CropDragHandle {
    // 1. Check corners first
    if (hypot(point.x - left, point.y - top) <= cornerRadius) return CropDragHandle.TOP_LEFT
    if (hypot(point.x - right, point.y - top) <= cornerRadius) return CropDragHandle.TOP_RIGHT
    if (hypot(point.x - left, point.y - bottom) <= cornerRadius) return CropDragHandle.BOTTOM_LEFT
    if (hypot(point.x - right, point.y - bottom) <= cornerRadius) return CropDragHandle.BOTTOM_RIGHT

    // 2. Check edges
    val withinY = point.y in (top - edgeTolerance)..(bottom + edgeTolerance)
    val withinX = point.x in (left - edgeTolerance)..(right + edgeTolerance)
    if (withinY && abs(point.x - left) <= edgeTolerance) return CropDragHandle.LEFT
    if (withinY && abs(point.x - right) <= edgeTolerance) return CropDragHandle.RIGHT
    if (withinX && abs(point.y - top) <= edgeTolerance) return CropDragHandle.TOP
    if (withinX && abs(point.y - bottom) <= edgeTolerance) return CropDragHandle.BOTTOM

    // 3. Inside crop box -> move entire box
    if (point.x in left..right && point.y in top..bottom) return CropDragHandle.MOVE

    return CropDragHandle.NONE
}

@Composable
private fun CropOverlayGuide(
    targetAspect: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val currentAspect = w / h
        val cropW: Float
        val cropH: Float
        if (currentAspect > targetAspect) {
            cropH = h
            cropW = h * targetAspect
        } else {
            cropW = w
            cropH = w / targetAspect
        }

        val left = (w - cropW) / 2f
        val top = (h - cropH) / 2f
        val maskColor = Color.Black.copy(alpha = 0.55f)

        // Draw dimmed regions outside crop box
        if (left > 0f) {
            drawRect(maskColor, Offset(0f, 0f), Size(left, h))
            drawRect(maskColor, Offset(left + cropW, 0f), Size(left, h))
        }
        if (top > 0f) {
            drawRect(maskColor, Offset(left, 0f), Size(cropW, top))
            drawRect(maskColor, Offset(left, top + cropH), Size(cropW, top))
        }

        // Crop frame border
        drawRect(
            color = StudioAccent,
            topLeft = Offset(left, top),
            size = Size(cropW, cropH),
            style = Stroke(width = 2.dp.toPx())
        )
    }
}
