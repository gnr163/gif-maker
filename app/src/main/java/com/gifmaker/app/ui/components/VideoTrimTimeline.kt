package com.gifmaker.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gifmaker.app.ui.theme.StudioAccent
import com.gifmaker.app.ui.theme.StudioBackground
import com.gifmaker.app.ui.theme.StudioBorder
import com.gifmaker.app.ui.theme.StudioPrimary
import com.gifmaker.app.ui.theme.StudioPrimaryContainer
import com.gifmaker.app.ui.theme.StudioSurface
import com.gifmaker.app.ui.theme.StudioSurfaceVariant
import com.gifmaker.app.ui.theme.StudioTextSecondary
import com.gifmaker.app.util.MediaUtils
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToLong

private enum class TimelineDragMode {
    NONE,
    LEFT_HANDLE,
    RIGHT_HANDLE,
    MOVE_SELECTION,
    PAN_WINDOW,
    PINCH_ZOOM
}

@Composable
fun VideoTrimTimeline(
    videoKey: String,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    currentPosMs: Long,
    speed: Float,
    thumbnails: List<Bitmap>,
    onTrimChange: (startMs: Long, endMs: Long, activeHandleMs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(200L)
    val minSpanMs = 200L.coerceAtMost(safeDuration)
    // Minimum visible window when fully zoomed in (2.5s or full duration if shorter)
    val minWindowMs = 2_500L.coerceAtMost(safeDuration)

    // Visible timeline viewport [windowStartMs, windowEndMs]
    var windowStartMs by remember(videoKey, safeDuration) { mutableLongStateOf(0L) }
    var windowEndMs by remember(videoKey, safeDuration) { mutableLongStateOf(safeDuration) }

    // Keep window valid if duration changes
    LaunchedEffect(safeDuration) {
        if (windowEndMs > safeDuration || windowEndMs <= windowStartMs) {
            windowStartMs = 0L
            windowEndMs = safeDuration
        }
    }

    val windowSpanMs = (windowEndMs - windowStartMs).coerceAtLeast(minWindowMs)
    val zoomLevel = (safeDuration.toFloat() / windowSpanMs.toFloat()).coerceAtLeast(1f)
    val isZoomed = windowSpanMs < safeDuration - 50L

    fun setWindowCentered(centerMs: Long, targetSpanMs: Long) {
        val clampedSpan = targetSpanMs.coerceIn(minWindowMs, safeDuration)
        val half = clampedSpan / 2L
        var newStart = (centerMs - half).coerceIn(0L, safeDuration - clampedSpan)
        var newEnd = newStart + clampedSpan
        if (newEnd > safeDuration) {
            newEnd = safeDuration
            newStart = (safeDuration - clampedSpan).coerceAtLeast(0L)
        }
        windowStartMs = newStart
        windowEndMs = newEnd
    }

    fun zoomAround(anchorMs: Long, anchorFrac: Float, newSpanMs: Long) {
        val clampedSpan = newSpanMs.coerceIn(minWindowMs, safeDuration)
        var newStart = (anchorMs - (clampedSpan * anchorFrac).roundToLong())
            .coerceIn(0L, safeDuration - clampedSpan)
        val newEnd = (newStart + clampedSpan).coerceAtMost(safeDuration)
        newStart = (newEnd - clampedSpan).coerceAtLeast(0L)
        windowStartMs = newStart
        windowEndMs = newEnd
    }

    fun focusOnSelection() {
        val clipSpan = (endMs - startMs).coerceAtLeast(minSpanMs)
        val targetSpan = (clipSpan * 2.4f).roundToLong().coerceIn(minWindowMs, safeDuration)
        setWindowCentered((startMs + endMs) / 2L, targetSpan)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: title + clip duration + zoom controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "时间剪裁",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val clipDuration = (endMs - startMs).coerceAtLeast(100L)
                    val outDuration = (clipDuration / speed.coerceAtLeast(0.25f)).toLong()
                    val speedText = if (abs(speed - 1f) > 0.01f) {
                        " → 成品 ${MediaUtils.formatTimeMs(outDuration)}"
                    } else {
                        ""
                    }
                    Text(
                        text = "已选 ${MediaUtils.formatTimeMs(clipDuration)}$speedText",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioAccent,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Dynamic zoom controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (safeDuration > minWindowMs) {
                        IconButton(
                            onClick = {
                                val nextSpan = (windowSpanMs * 1.8f).roundToLong()
                                setWindowCentered((windowStartMs + windowEndMs) / 2L, nextSpan)
                            },
                            enabled = isZoomed,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomOut,
                                contentDescription = "缩小时间轴",
                                tint = if (isZoomed) Color.White else StudioTextSecondary.copy(alpha = 0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isZoomed) StudioPrimaryContainer else StudioSurfaceVariant)
                                .clickable {
                                    if (isZoomed) {
                                        windowStartMs = 0L
                                        windowEndMs = safeDuration
                                    } else {
                                        focusOnSelection()
                                    }
                                }
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (isZoomed) {
                                    String.format(Locale.US, "%.1fx", zoomLevel)
                                } else {
                                    "1.0x"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isZoomed) StudioAccent else StudioTextSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        IconButton(
                            onClick = {
                                val center = if (startMs in windowStartMs..windowEndMs || endMs in windowStartMs..windowEndMs) {
                                    (startMs + endMs) / 2L
                                } else {
                                    (windowStartMs + windowEndMs) / 2L
                                }
                                val nextSpan = (windowSpanMs / 1.8f).roundToLong()
                                setWindowCentered(center, nextSpan)
                            },
                            enabled = windowSpanMs > minWindowMs + 20L,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomIn,
                                contentDescription = "拉伸放大时间轴",
                                tint = if (windowSpanMs > minWindowMs + 20L) StudioAccent else StudioTextSecondary.copy(alpha = 0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = { focusOnSelection() },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CenterFocusStrong,
                                contentDescription = "聚焦到当前选区",
                                tint = StudioPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Dynamic time ruler for current visible window
            TimelineRuler(
                windowStartMs = windowStartMs,
                windowEndMs = windowEndMs
            )

            // Main interactive zoomable filmstrip track
            ZoomableTrimTrack(
                durationMs = safeDuration,
                minSpanMs = minSpanMs,
                minWindowMs = minWindowMs,
                windowStartMs = windowStartMs,
                windowEndMs = windowEndMs,
                startMs = startMs,
                endMs = endMs,
                currentPosMs = currentPosMs,
                thumbnails = thumbnails,
                onWindowChange = { newWinStart, newWinEnd ->
                    windowStartMs = newWinStart
                    windowEndMs = newWinEnd
                },
                onZoomAround = { anchorMs, anchorFrac, newSpan ->
                    zoomAround(anchorMs, anchorFrac, newSpan)
                },
                onTrimChange = onTrimChange
            )

            // If selection scrolled out of current zoomed view, show quick jump / bring-here actions
            val selectionOutsideWindow = endMs < windowStartMs || startMs > windowEndMs
            if (selectionOutsideWindow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioPrimaryContainer.copy(alpha = 0.6f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "当前选区在视窗外",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "移选区至此",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioAccent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                val clipLen = (endMs - startMs).coerceAtLeast(minSpanMs)
                                val winCenter = (windowStartMs + windowEndMs) / 2L
                                val newStart = (winCenter - clipLen / 2L).coerceIn(0L, safeDuration - clipLen)
                                onTrimChange(newStart, newStart + clipLen, newStart)
                            }
                        )
                        Text(
                            text = "回到选区",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                setWindowCentered((startMs + endMs) / 2L, windowSpanMs)
                            }
                        )
                    }
                }
            }

            // Global Overview Minimap (shown when zoomed OR for longer videos > 8s)
            if (isZoomed || safeDuration > 8_000L) {
                GlobalOverviewMinimap(
                    durationMs = safeDuration,
                    windowStartMs = windowStartMs,
                    windowEndMs = windowEndMs,
                    startMs = startMs,
                    endMs = endMs,
                    currentPosMs = currentPosMs,
                    onMoveWindow = { newCenterMs ->
                        setWindowCentered(newCenterMs, windowSpanMs)
                    },
                    onMoveSelection = { newStart, newEnd ->
                        onTrimChange(newStart, newEnd, newStart)
                        if (isZoomed) {
                            // Keep zoomed viewport smoothly centered on the relocated selection
                            setWindowCentered((newStart + newEnd) / 2L, windowSpanMs)
                        }
                    }
                )
            }

            // Hint + Fine nudge controls for start / end
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrimNudgeGroup(
                    label = "起点",
                    timeText = MediaUtils.formatTimeMs(startMs),
                    onMinus = {
                        val next = (startMs - 100L).coerceAtLeast(0L)
                        onTrimChange(next, endMs, next)
                    },
                    onPlus = {
                        val next = (startMs + 100L).coerceAtMost(endMs - minSpanMs)
                        onTrimChange(next, endMs, next)
                    }
                )
                TrimNudgeGroup(
                    label = "终点",
                    timeText = MediaUtils.formatTimeMs(endMs),
                    onMinus = {
                        val next = (endMs - 100L).coerceAtLeast(startMs + minSpanMs)
                        onTrimChange(startMs, next, next)
                    },
                    onPlus = {
                        val next = (endMs + 100L).coerceAtMost(safeDuration)
                        onTrimChange(startMs, next, next)
                    }
                )
            }

            if (safeDuration > minWindowMs) {
                Text(
                    text = "提示：双指可拉伸时间轴；拖动选区中间可在整体视频中平移；拖动下方全局条可快速跳转位置",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = StudioTextSecondary.copy(alpha = 0.78f)
                )
            }
        }
    }
}

@Composable
private fun TimelineRuler(
    windowStartMs: Long,
    windowEndMs: Long
) {
    val spanMs = (windowEndMs - windowStartMs).coerceAtLeast(200L)
    val stepMs = remember(spanMs) {
        when {
            spanMs <= 4_000L -> 500L
            spanMs <= 10_000L -> 1_000L
            spanMs <= 25_000L -> 2_000L
            spanMs <= 60_000L -> 5_000L
            spanMs <= 180_000L -> 15_000L
            spanMs <= 420_000L -> 30_000L
            else -> 60_000L
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f) return@Canvas

            val firstTick = ceil(windowStartMs.toDouble() / stepMs).toLong() * stepMs
            var t = firstTick
            while (t <= windowEndMs) {
                val frac = (t - windowStartMs).toFloat() / spanMs.toFloat()
                val x = frac * w
                drawLine(
                    color = StudioTextSecondary.copy(alpha = 0.5f),
                    start = Offset(x, h * 0.45f),
                    end = Offset(x, h),
                    strokeWidth = 1.dp.toPx()
                )
                t += stepMs
            }
        }

        // Start / Mid / End labels for clean readability without overlapping text
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = MediaUtils.formatTimeMs(windowStartMs),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = StudioTextSecondary
            )
            Text(
                text = MediaUtils.formatTimeMs((windowStartMs + windowEndMs) / 2L),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = StudioTextSecondary.copy(alpha = 0.7f)
            )
            Text(
                text = MediaUtils.formatTimeMs(windowEndMs),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = StudioTextSecondary
            )
        }
    }
}

@Composable
private fun ZoomableTrimTrack(
    durationMs: Long,
    minSpanMs: Long,
    minWindowMs: Long,
    windowStartMs: Long,
    windowEndMs: Long,
    startMs: Long,
    endMs: Long,
    currentPosMs: Long,
    thumbnails: List<Bitmap>,
    onWindowChange: (Long, Long) -> Unit,
    onZoomAround: (anchorMs: Long, anchorFrac: Float, newSpanMs: Long) -> Unit,
    onTrimChange: (startMs: Long, endMs: Long, activeHandleMs: Long) -> Unit
) {
    val density = LocalDensity.current
    val handleHitPx = with(density) { 26.dp.toPx() }
    val handleVisualWidthPx = with(density) { 12.dp.toPx() }

    val latestDuration by rememberUpdatedState(durationMs)
    val latestWinStart by rememberUpdatedState(windowStartMs)
    val latestWinEnd by rememberUpdatedState(windowEndMs)
    val latestStart by rememberUpdatedState(startMs)
    val latestEnd by rememberUpdatedState(endMs)
    val latestOnWindowChange by rememberUpdatedState(onWindowChange)
    val latestOnZoomAround by rememberUpdatedState(onZoomAround)
    val latestOnTrimChange by rememberUpdatedState(onTrimChange)

    var trackSize by remember { mutableStateOf(IntSize.Zero) }

    val windowSpanMs = (windowEndMs - windowStartMs).coerceAtLeast(minWindowMs)
    val zoomScale = (durationMs.toFloat() / windowSpanMs.toFloat()).coerceAtLeast(1f)
    val startOffsetFrac = windowStartMs.toFloat() / durationMs.toFloat()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(StudioSurfaceVariant)
            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
            .clipToBounds()
            .onSizeChanged { trackSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val trackW = trackSize.width.toFloat()
                    if (trackW <= 0f) return@awaitEachGesture

                    val curWinStart = latestWinStart
                    val curWinEnd = latestWinEnd
                    val curWinSpan = (curWinEnd - curWinStart).coerceAtLeast(minWindowMs)

                    val startPx = ((latestStart - curWinStart).toFloat() / curWinSpan) * trackW
                    val endPx = ((latestEnd - curWinStart).toFloat() / curWinSpan) * trackW
                    val downX = firstDown.position.x

                    val distLeft = abs(downX - startPx)
                    val distRight = abs(downX - endPx)

                    var mode = when {
                        distLeft <= handleHitPx && distLeft <= distRight -> TimelineDragMode.LEFT_HANDLE
                        distRight <= handleHitPx -> TimelineDragMode.RIGHT_HANDLE
                        downX in startPx..endPx -> TimelineDragMode.MOVE_SELECTION
                        curWinSpan < latestDuration - 50L -> TimelineDragMode.PAN_WINDOW
                        else -> TimelineDragMode.NONE
                    }

                    var prevPinchSpan = 0f

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        // Two or more fingers -> dynamic pinch stretch / zoom
                        if (pressed.size >= 2) {
                            val p1 = pressed[0].position
                            val p2 = pressed[1].position
                            val curSpan = hypot(p1.x - p2.x, p1.y - p2.y).coerceAtLeast(20f)
                            val centroidX = ((p1.x + p2.x) / 2f).coerceIn(0f, trackW)

                            if (mode != TimelineDragMode.PINCH_ZOOM) {
                                mode = TimelineDragMode.PINCH_ZOOM
                                prevPinchSpan = curSpan
                            } else if (prevPinchSpan > 0f) {
                                val zoomFactor = (curSpan / prevPinchSpan).coerceIn(0.6f, 1.6f)
                                if (abs(zoomFactor - 1f) > 0.005f) {
                                    val wStart = latestWinStart
                                    val wEnd = latestWinEnd
                                    val wSpan = (wEnd - wStart).coerceAtLeast(minWindowMs)
                                    val anchorFrac = (centroidX / trackW).coerceIn(0f, 1f)
                                    val anchorMs = wStart + (wSpan * anchorFrac).roundToLong()
                                    val targetSpan = (wSpan / zoomFactor).roundToLong()
                                    latestOnZoomAround(anchorMs, anchorFrac, targetSpan)
                                    prevPinchSpan = curSpan
                                }
                            }
                            pressed.forEach { it.consume() }
                            continue
                        }

                        // If coming out of pinch back to 1 finger, stop dragging to avoid jump
                        if (mode == TimelineDragMode.PINCH_ZOOM) {
                            pressed.forEach { it.consume() }
                            continue
                        }

                        val change = pressed.first()
                        val dx = change.positionChange().x
                        if (abs(dx) < 0.25f) continue

                        val wStart = latestWinStart
                        val wEnd = latestWinEnd
                        val wSpan = (wEnd - wStart).coerceAtLeast(minWindowMs)
                        val deltaMs = ((dx / trackW) * wSpan).roundToLong()

                        when (mode) {
                            TimelineDragMode.LEFT_HANDLE -> {
                                change.consume()
                                val newStart = (latestStart + deltaMs)
                                    .coerceIn(0L, latestEnd - minSpanMs)
                                latestOnTrimChange(newStart, latestEnd, newStart)

                                // Auto-pan viewport if dragging handle near visible edge
                                val edgeMargin = (wSpan * 0.08f).roundToLong()
                                if (newStart < wStart + edgeMargin && wStart > 0L) {
                                    val shift = (wStart + edgeMargin - newStart).coerceAtMost(wStart)
                                    latestOnWindowChange(wStart - shift, wEnd - shift)
                                } else if (newStart > wEnd - edgeMargin && wEnd < latestDuration) {
                                    val shift = (newStart - (wEnd - edgeMargin)).coerceAtMost(latestDuration - wEnd)
                                    latestOnWindowChange(wStart + shift, wEnd + shift)
                                }
                            }

                            TimelineDragMode.RIGHT_HANDLE -> {
                                change.consume()
                                val newEnd = (latestEnd + deltaMs)
                                    .coerceIn(latestStart + minSpanMs, latestDuration)
                                latestOnTrimChange(latestStart, newEnd, newEnd)

                                val edgeMargin = (wSpan * 0.08f).roundToLong()
                                if (newEnd > wEnd - edgeMargin && wEnd < latestDuration) {
                                    val shift = (newEnd - (wEnd - edgeMargin)).coerceAtMost(latestDuration - wEnd)
                                    latestOnWindowChange(wStart + shift, wEnd + shift)
                                } else if (newEnd < wStart + edgeMargin && wStart > 0L) {
                                    val shift = (wStart + edgeMargin - newEnd).coerceAtMost(wStart)
                                    latestOnWindowChange(wStart - shift, wEnd - shift)
                                }
                            }

                            TimelineDragMode.MOVE_SELECTION -> {
                                change.consume()
                                val clipLen = (latestEnd - latestStart).coerceAtLeast(minSpanMs)
                                val newStart = (latestStart + deltaMs)
                                    .coerceIn(0L, latestDuration - clipLen)
                                val newEnd = newStart + clipLen
                                latestOnTrimChange(newStart, newEnd, newStart)

                                // Auto-scroll viewport smoothly so user can drag selection across entire video
                                val edgeMargin = (wSpan * 0.1f).roundToLong()
                                if (newStart < wStart + edgeMargin && wStart > 0L) {
                                    val shift = (wStart + edgeMargin - newStart).coerceAtMost(wStart)
                                    latestOnWindowChange(wStart - shift, wEnd - shift)
                                } else if (newEnd > wEnd - edgeMargin && wEnd < latestDuration) {
                                    val shift = (newEnd - (wEnd - edgeMargin)).coerceAtMost(latestDuration - wEnd)
                                    latestOnWindowChange(wStart + shift, wEnd + shift)
                                }
                            }

                            TimelineDragMode.PAN_WINDOW -> {
                                change.consume()
                                val panDelta = -deltaMs
                                val newWStart = (wStart + panDelta)
                                    .coerceIn(0L, latestDuration - wSpan)
                                latestOnWindowChange(newWStart, newWStart + wSpan)
                            }

                            else -> Unit
                        }
                    }
                }
            }
    ) {
        // 1. Filmstrip thumbnails scaled & shifted to align with [windowStartMs, windowEndMs]
        if (thumbnails.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        scaleX = zoomScale
                        translationX = -startOffsetFrac * size.width * zoomScale
                    }
            ) {
                thumbnails.forEach { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        // 2. Selection mask, trim handles, and playhead drawn cleanly on Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val leftX = ((startMs - windowStartMs).toFloat() / windowSpanMs.toFloat()) * w
            val rightX = ((endMs - windowStartMs).toFloat() / windowSpanMs.toFloat()) * w
            val clampedLeft = leftX.coerceIn(0f, w)
            val clampedRight = rightX.coerceIn(0f, w)

            val maskColor = Color.Black.copy(alpha = 0.64f)
            if (clampedLeft > 0f) {
                drawRect(maskColor, Offset(0f, 0f), Size(clampedLeft, h))
            }
            if (clampedRight < w) {
                drawRect(maskColor, Offset(clampedRight, 0f), Size(w - clampedRight, h))
            }

            // Selection top & bottom rails
            if (clampedRight > clampedLeft) {
                val railThickness = 3.dp.toPx()
                drawRect(
                    color = StudioPrimary,
                    topLeft = Offset(clampedLeft, 0f),
                    size = Size(clampedRight - clampedLeft, railThickness)
                )
                drawRect(
                    color = StudioPrimary,
                    topLeft = Offset(clampedLeft, h - railThickness),
                    size = Size(clampedRight - clampedLeft, railThickness)
                )
            }

            // Left trim handle (drawn if visible in current window)
            if (leftX in -handleVisualWidthPx..(w + handleVisualWidthPx)) {
                val hx = leftX.coerceIn(0f, w - handleVisualWidthPx)
                drawRoundRect(
                    color = StudioPrimary,
                    topLeft = Offset(hx, 0f),
                    size = Size(handleVisualWidthPx, h),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                // Grip bar inside handle
                drawLine(
                    color = Color.White,
                    start = Offset(hx + handleVisualWidthPx / 2f, h * 0.3f),
                    end = Offset(hx + handleVisualWidthPx / 2f, h * 0.7f),
                    strokeWidth = 2.dp.toPx()
                )
            }

            // Right trim handle
            if (rightX in -handleVisualWidthPx..(w + handleVisualWidthPx)) {
                val hx = (rightX - handleVisualWidthPx).coerceIn(0f, w - handleVisualWidthPx)
                drawRoundRect(
                    color = StudioPrimary,
                    topLeft = Offset(hx, 0f),
                    size = Size(handleVisualWidthPx, h),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawLine(
                    color = Color.White,
                    start = Offset(hx + handleVisualWidthPx / 2f, h * 0.3f),
                    end = Offset(hx + handleVisualWidthPx / 2f, h * 0.7f),
                    strokeWidth = 2.dp.toPx()
                )
            }

            // Current playhead indicator
            val playX = ((currentPosMs - windowStartMs).toFloat() / windowSpanMs.toFloat()) * w
            if (playX in 0f..w) {
                drawLine(
                    color = Color.White,
                    start = Offset(playX, 0f),
                    end = Offset(playX, h),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
    }
}

@Composable
private fun GlobalOverviewMinimap(
    durationMs: Long,
    windowStartMs: Long,
    windowEndMs: Long,
    startMs: Long,
    endMs: Long,
    currentPosMs: Long,
    onMoveWindow: (centerMs: Long) -> Unit,
    onMoveSelection: (newStartMs: Long, newEndMs: Long) -> Unit
) {
    val density = LocalDensity.current
    val selectionHitPadPx = with(density) { 14.dp.toPx() }

    val latestDuration by rememberUpdatedState(durationMs)
    val latestStart by rememberUpdatedState(startMs)
    val latestEnd by rememberUpdatedState(endMs)
    val latestOnMoveWindow by rememberUpdatedState(onMoveWindow)
    val latestOnMoveSelection by rememberUpdatedState(onMoveSelection)

    var barWidthPx by remember { mutableStateOf(0f) }
    var draggingSelection by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "全局导航（全长 ${MediaUtils.formatTimeMs(durationMs)}）",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = StudioTextSecondary
            )
            Text(
                text = "拖紫色块移动选区 · 点/拖空白跳转视窗",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = StudioTextSecondary.copy(alpha = 0.75f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(StudioBackground)
                .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                .onSizeChanged { barWidthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        if (barWidthPx <= 0f) return@detectTapGestures
                        val tapFrac = (offset.x / barWidthPx).coerceIn(0f, 1f)
                        val targetCenter = (tapFrac * latestDuration).roundToLong()
                        latestOnMoveWindow(targetCenter)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (barWidthPx <= 0f) {
                                draggingSelection = false
                                return@detectHorizontalDragGestures
                            }
                            val selLeftPx = (latestStart.toFloat() / latestDuration) * barWidthPx
                            val selRightPx = (latestEnd.toFloat() / latestDuration) * barWidthPx
                            draggingSelection =
                                offset.x in (selLeftPx - selectionHitPadPx)..(selRightPx + selectionHitPadPx)
                        },
                        onDragEnd = { draggingSelection = false },
                        onDragCancel = { draggingSelection = false },
                        onHorizontalDrag = { change, dragAmount ->
                            if (barWidthPx <= 0f) return@detectHorizontalDragGestures
                            change.consume()
                            if (draggingSelection) {
                                val deltaMs = ((dragAmount / barWidthPx) * latestDuration).roundToLong()
                                val clipLen = (latestEnd - latestStart).coerceAtLeast(200L)
                                val newStart = (latestStart + deltaMs)
                                    .coerceIn(0L, latestDuration - clipLen)
                                latestOnMoveSelection(newStart, newStart + clipLen)
                            } else {
                                val frac = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                                latestOnMoveWindow((frac * latestDuration).roundToLong())
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                // 1. Current zoomed viewport box (translucent white outline)
                val winLeft = (windowStartMs.toFloat() / durationMs) * w
                val winRight = (windowEndMs.toFloat() / durationMs) * w
                val winW = (winRight - winLeft).coerceAtLeast(8.dp.toPx())
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(winLeft.coerceIn(0f, w - winW), 2.dp.toPx()),
                    size = Size(winW, h - 4.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.55f),
                    topLeft = Offset(winLeft.coerceIn(0f, w - winW), 2.dp.toPx()),
                    size = Size(winW, h - 4.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )

                // 2. Selected GIF trim region (accent purple block, min width so always visible & draggable)
                val selLeft = (startMs.toFloat() / durationMs) * w
                val selRight = (endMs.toFloat() / durationMs) * w
                val selW = (selRight - selLeft).coerceAtLeast(10.dp.toPx())
                drawRoundRect(
                    color = StudioPrimary,
                    topLeft = Offset(selLeft.coerceIn(0f, w - selW), 5.dp.toPx()),
                    size = Size(selW, h - 10.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )

                // 3. Playhead dot/line
                val playX = (currentPosMs.toFloat() / durationMs) * w
                drawLine(
                    color = StudioAccent,
                    start = Offset(playX, 0f),
                    end = Offset(playX, h),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
        }
    }
}

@Composable
private fun TrimNudgeGroup(
    label: String,
    timeText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "$label $timeText",
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextSecondary
        )
        TextButton(
            onClick = onMinus,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
        ) {
            Text("-0.1s", style = MaterialTheme.typography.labelSmall)
        }
        TextButton(
            onClick = onPlus,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
        ) {
            Text("+0.1s", style = MaterialTheme.typography.labelSmall)
        }
    }
}
