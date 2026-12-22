package com.gifmaker.app.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.gifmaker.app.ffmpeg.EncodeProgress
import com.gifmaker.app.model.GifResult
import com.gifmaker.app.ui.theme.StudioAccent
import com.gifmaker.app.ui.theme.StudioBackground
import com.gifmaker.app.ui.theme.StudioBorder
import com.gifmaker.app.ui.theme.StudioPrimary
import com.gifmaker.app.ui.theme.StudioSurface
import com.gifmaker.app.ui.theme.StudioSurfaceVariant
import com.gifmaker.app.ui.theme.StudioTextSecondary
import com.gifmaker.app.util.MediaUtils
import java.io.File
import java.util.Locale

@Composable
fun EncodingProgressDialog(
    progress: EncodeProgress?,
    logs: List<String>,
    onCancel: () -> Unit
) {
    var showLogs by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = StudioSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "正在使用 FFmpeg 生成 GIF...",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                val pct = ((progress?.progress ?: 0f) * 100f).toInt().coerceIn(0, 99)
                LinearProgressIndicator(
                    progress = { progress?.progress ?: 0f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = StudioAccent,
                    trackColor = StudioSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelLarge,
                        color = StudioAccent,
                        fontWeight = FontWeight.Bold
                    )
                    val statsText = if (progress != null) {
                        "帧数 ${progress.frameCount} · ${String.format(Locale.US, "%.2fx", progress.speed)}"
                    } else {
                        "正在初始化调色板与滤镜..."
                    }
                    Text(
                        text = statsText,
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextSecondary
                    )
                }

                TextButton(
                    onClick = { showLogs = !showLogs },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text(if (showLogs) "隐藏 FFmpeg 日志" else "查看实时 FFmpeg 日志")
                }

                if (showLogs) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioBackground)
                            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                            .padding(8.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = logs.takeLast(30).joinToString("\n").ifEmpty { "等待 FFmpeg 输出..." },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            ),
                            color = StudioTextSecondary
                        )
                    }
                }

                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("取消转码")
                }
            }
        }
    }
}

@Composable
fun GifResultPreviewDialog(
    result: GifResult,
    isSaved: Boolean,
    isSaving: Boolean,
    onSaveToGallery: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val gifImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "GIF 生成完成",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }

                // Live animated GIF preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 300.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black)
                        .border(1.dp, StudioBorder, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(File(result.filePath))
                            .crossfade(false)
                            .build(),
                        imageLoader = gifImageLoader,
                        contentDescription = "生成的 GIF 预览",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 300.dp)
                    )
                }

                // Stats grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatBadge(
                        label = "文件大小",
                        value = MediaUtils.formatFileSize(result.fileSizeBytes),
                        highlight = true,
                        modifier = Modifier.weight(1f)
                    )
                    StatBadge(
                        label = "分辨率",
                        value = "${result.width}×${result.height}",
                        modifier = Modifier.weight(1f)
                    )
                    StatBadge(
                        label = "耗时",
                        value = String.format(Locale.US, "%.1fs", result.encodeTimeMs / 1000.0),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onSaveToGallery,
                        enabled = !isSaving && !isSaved,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSaved) StudioAccent else StudioPrimary,
                            contentColor = if (isSaved) Color(0xFF06261B) else Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Default.CheckCircle else Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = when {
                                isSaved -> "已保存到相册"
                                isSaving -> "保存中..."
                                else -> "保存到相册"
                            }
                        )
                    }

                    OutlinedButton(
                        onClick = onShare,
                        modifier = Modifier.weight(0.7f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("分享")
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("返回继续调整参数")
                }
            }
        }
    }
}

@Composable
private fun StatBadge(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(StudioSurfaceVariant)
            .padding(vertical = 8.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = if (highlight) StudioAccent else Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}
