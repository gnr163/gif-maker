package com.gifmaker.app.ffmpeg

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.ReturnCode
import com.gifmaker.app.model.GifConfig
import com.gifmaker.app.model.GifResult
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

data class EncodeProgress(
    val progress: Float, // 0f..1f
    val processedTimeMs: Long,
    val frameCount: Int,
    val speed: Double
)

object FfmpegExecutor {

    @Volatile
    private var activeSession: FFmpegSession? = null

    fun cancelActive() {
        activeSession?.let { session ->
            FFmpegKit.cancel(session.sessionId)
        }
        activeSession = null
    }

    suspend fun convertToGif(
        inputPath: String,
        outputFile: File,
        config: GifConfig,
        estimatedWidth: Int,
        estimatedHeight: Int,
        onProgress: (EncodeProgress) -> Unit,
        onLog: (String) -> Unit
    ): Result<GifResult> = suspendCancellableCoroutine { cont ->
        val args = FfmpegCommandBuilder.buildArguments(
            inputPath = inputPath,
            outputPath = outputFile.absolutePath,
            config = config
        )
        val displayCommand = FfmpegCommandBuilder.buildDisplayCommand(
            inputLabel = File(inputPath).name,
            outputLabel = outputFile.name,
            config = config
        )
        val expectedDurationMs = config.outputDurationMs.coerceAtLeast(100L)
        val startTime = System.currentTimeMillis()

        val session = FFmpegKit.executeWithArgumentsAsync(
            args.toTypedArray(),
            { completedSession ->
                activeSession = null
                val returnCode = completedSession.returnCode
                if (!cont.isActive) return@executeWithArgumentsAsync

                when {
                    ReturnCode.isSuccess(returnCode) && outputFile.exists() -> {
                        val elapsed = System.currentTimeMillis() - startTime
                        cont.resume(
                            Result.success(
                                GifResult(
                                    filePath = outputFile.absolutePath,
                                    fileSizeBytes = outputFile.length(),
                                    width = estimatedWidth,
                                    height = estimatedHeight,
                                    durationMs = expectedDurationMs,
                                    encodeTimeMs = elapsed,
                                    commandUsed = displayCommand
                                )
                            )
                        )
                    }
                    ReturnCode.isCancel(returnCode) -> {
                        outputFile.delete()
                        cont.resume(Result.failure(CancellationException("已取消转码")))
                    }
                    else -> {
                        outputFile.delete()
                        val tailLogs = completedSession.allLogsAsString
                            ?.lines()
                            ?.takeLast(12)
                            ?.joinToString("\n")
                            .orEmpty()
                        cont.resume(
                            Result.failure(
                                RuntimeException("FFmpeg 转码失败 (code=$returnCode)\n$tailLogs")
                            )
                        )
                    }
                }
            },
            { log ->
                log?.message?.let { msg ->
                    onLog(msg.trimEnd())
                }
            },
            { statistics ->
                if (statistics != null) {
                    val timeMs = statistics.time.toLong().coerceAtLeast(0L)
                    val ratio = (timeMs.toFloat() / expectedDurationMs.toFloat()).coerceIn(0f, 0.99f)
                    onProgress(
                        EncodeProgress(
                            progress = ratio,
                            processedTimeMs = timeMs,
                            frameCount = statistics.videoFrameNumber,
                            speed = statistics.speed
                        )
                    )
                }
            }
        )

        activeSession = session

        cont.invokeOnCancellation {
            FFmpegKit.cancel(session.sessionId)
            activeSession = null
        }
    }

    class CancellationException(message: String) : Exception(message)
}
