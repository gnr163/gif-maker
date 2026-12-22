package com.gifmaker.app.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.gifmaker.app.model.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MediaUtils {

    suspend fun importVideoToCache(context: Context, uri: Uri): Result<VideoInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val videoDir = File(context.cacheDir, "videos").apply { mkdirs() }
                // Clean previous cached source videos to avoid piling up storage
                videoDir.listFiles()?.forEach { it.delete() }

                val displayName = queryDisplayName(context, uri) ?: "video_${System.currentTimeMillis()}.mp4"
                val ext = displayName.substringAfterLast('.', "mp4").lowercase(Locale.US)
                val destFile = File(videoDir, "source_${System.currentTimeMillis()}.$ext")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: error("无法读取所选视频文件")

                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(destFile.absolutePath)
                    val durationMs = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION
                    )?.toLongOrNull() ?: 0L
                    val width = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                    )?.toIntOrNull() ?: 0
                    val height = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                    )?.toIntOrNull() ?: 0
                    val rotation = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
                    )?.toIntOrNull() ?: 0
                    val frameCount = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT
                    )?.toIntOrNull()
                    val captureFps = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE
                    )?.toFloatOrNull()

                    val fps = when {
                        captureFps != null && captureFps > 0f -> captureFps
                        frameCount != null && durationMs > 0L ->
                            (frameCount * 1000f / durationMs).coerceIn(1f, 120f)
                        else -> 30f
                    }

                    VideoInfo(
                        uri = uri,
                        localPath = destFile.absolutePath,
                        displayName = displayName,
                        durationMs = durationMs.coerceAtLeast(100L),
                        width = width,
                        height = height,
                        fps = fps,
                        fileSizeBytes = destFile.length(),
                        rotation = rotation
                    )
                } finally {
                    retriever.release()
                }
            }
        }

    suspend fun extractThumbnails(
        videoPath: String,
        durationMs: Long,
        count: Int = 10
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Bitmap>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(videoPath)
            val safeDuration = durationMs.coerceAtLeast(100L)
            val stepUs = (safeDuration * 1000L) / count.coerceAtLeast(1)
            for (i in 0 until count) {
                val timeUs = (i * stepUs + stepUs / 2).coerceAtMost(safeDuration * 1000L)
                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        160,
                        160
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (frame != null) {
                    result += frame
                }
            }
        } catch (_: Exception) {
            // Best-effort thumbnails; timeline still works without them
        } finally {
            runCatching { retriever.release() }
        }
        result
    }

    fun createOutputGifFile(context: Context): File {
        val gifDir = File(context.cacheDir, "gifs").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(gifDir, "GIF_$stamp.gif")
    }

    suspend fun saveGifToGallery(context: Context, gifFile: File): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = gifFile.name
                val resolver = context.contentResolver

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/GifMaker"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("无法创建相册文件记录")
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(gifFile).use { input ->
                            input.copyTo(out)
                        }
                    } ?: error("无法写入相册文件")

                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri
                } else {
                    @Suppress("DEPRECATION")
                    val picturesDir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "GifMaker"
                    ).apply { mkdirs() }
                    val target = File(picturesDir, fileName)
                    gifFile.copyTo(target, overwrite = true)

                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DATA, target.absolutePath)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    }
                    resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: Uri.fromFile(target)
                }
            }
        }

    fun buildShareIntent(context: Context, gifFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            gifFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/gif"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        }
    }

    fun formatTimeMs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = safe / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val tenths = (safe % 1000) / 100
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
