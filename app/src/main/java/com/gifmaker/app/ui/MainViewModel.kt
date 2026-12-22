package com.gifmaker.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gifmaker.app.ffmpeg.EncodeProgress
import com.gifmaker.app.ffmpeg.FfmpegExecutor
import com.gifmaker.app.model.CropAspectRatio
import com.gifmaker.app.model.GifConfig
import com.gifmaker.app.model.GifPreset
import com.gifmaker.app.model.GifResult
import com.gifmaker.app.model.NormalizedCropRect
import com.gifmaker.app.model.VideoInfo
import com.gifmaker.app.util.MediaUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class GifMakerUiState(
    val isImportingVideo: Boolean = false,
    val videoInfo: VideoInfo? = null,
    val thumbnails: List<Bitmap> = emptyList(),
    val config: GifConfig = GifConfig(),
    val selectedPreset: GifPreset? = GifPreset.BALANCED,
    val currentPlayPosMs: Long = 0L,
    val seekPreviewRequest: Pair<Long, Long>? = null,
    val isEncoding: Boolean = false,
    val encodeProgress: EncodeProgress? = null,
    val encodeLogs: List<String> = emptyList(),
    val gifResult: GifResult? = null,
    val isSavingToGallery: Boolean = false,
    val isSavedToGallery: Boolean = false,
    val message: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(GifMakerUiState())
    val uiState: StateFlow<GifMakerUiState> = _uiState.asStateFlow()

    private var seekCounter = 0L

    fun onVideoSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isImportingVideo = true,
                    message = null,
                    gifResult = null,
                    isSavedToGallery = false
                )
            }
            val result = MediaUtils.importVideoToCache(getApplication(), uri)
            result.fold(
                onSuccess = { info ->
                    val defaultEnd = info.durationMs.coerceAtMost(8_000L).coerceAtLeast(200L)
                    val initialConfig = GifPreset.BALANCED.apply(
                        GifConfig(
                            startMs = 0L,
                            endMs = defaultEnd
                        )
                    )
                    _uiState.update {
                        it.copy(
                            isImportingVideo = false,
                            videoInfo = info,
                            thumbnails = emptyList(),
                            config = initialConfig,
                            selectedPreset = GifPreset.BALANCED,
                            currentPlayPosMs = 0L,
                            seekPreviewRequest = 0L to (++seekCounter)
                        )
                    }
                    // Extract filmstrip thumbnails in background
                    val thumbs = MediaUtils.extractThumbnails(info.localPath, info.durationMs, count = 10)
                    _uiState.update { state ->
                        if (state.videoInfo?.localPath == info.localPath) {
                            state.copy(thumbnails = thumbs)
                        } else {
                            state
                        }
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isImportingVideo = false,
                            message = "导入视频失败: ${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun updateTrimRange(startMs: Long, endMs: Long, activeHandleMs: Long) {
        _uiState.update {
            it.copy(
                config = it.config.copy(startMs = startMs, endMs = endMs),
                seekPreviewRequest = activeHandleMs to (++seekCounter)
            )
        }
    }

    fun updateCurrentPlayPos(posMs: Long) {
        _uiState.update { it.copy(currentPlayPosMs = posMs) }
    }

    fun applyPreset(preset: GifPreset) {
        _uiState.update {
            it.copy(
                config = preset.apply(it.config),
                selectedPreset = preset
            )
        }
    }

    fun updateConfig(newConfig: GifConfig) {
        _uiState.update {
            it.copy(
                config = newConfig,
                selectedPreset = null
            )
        }
    }

    fun updateCustomCropRect(rect: NormalizedCropRect) {
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    cropAspectRatio = CropAspectRatio.CUSTOM,
                    customCropRect = rect
                )
            )
        }
    }

    fun toggleCustomCrop() {
        _uiState.update { state ->
            val nextAspect = if (state.config.cropAspectRatio == CropAspectRatio.CUSTOM) {
                CropAspectRatio.ORIGINAL
            } else {
                CropAspectRatio.CUSTOM
            }
            state.copy(
                config = state.config.copy(cropAspectRatio = nextAspect)
            )
        }
    }

    fun startConvert() {
        val state = _uiState.value
        val video = state.videoInfo ?: return
        if (state.isEncoding) return

        val outputFile = MediaUtils.createOutputGifFile(getApplication())
        val estDim = state.config.estimateOutputDimensions(video)
        val outW = estDim?.first ?: video.effectiveWidth
        val outH = estDim?.second ?: video.effectiveHeight

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isEncoding = true,
                    encodeProgress = null,
                    encodeLogs = emptyList(),
                    gifResult = null,
                    isSavedToGallery = false,
                    message = null
                )
            }

            val result = FfmpegExecutor.convertToGif(
                inputPath = video.localPath,
                outputFile = outputFile,
                config = state.config,
                estimatedWidth = outW,
                estimatedHeight = outH,
                onProgress = { progress ->
                    _uiState.update { it.copy(encodeProgress = progress) }
                },
                onLog = { line ->
                    if (line.isNotBlank()) {
                        _uiState.update {
                            val nextLogs = (it.encodeLogs + line).takeLast(80)
                            it.copy(encodeLogs = nextLogs)
                        }
                    }
                }
            )

            result.fold(
                onSuccess = { gifResult ->
                    _uiState.update {
                        it.copy(
                            isEncoding = false,
                            gifResult = gifResult
                        )
                    }
                },
                onFailure = { err ->
                    val msg = if (err is FfmpegExecutor.CancellationException) {
                        "已取消转码"
                    } else {
                        err.message ?: "转码失败"
                    }
                    _uiState.update {
                        it.copy(
                            isEncoding = false,
                            message = msg
                        )
                    }
                }
            )
        }
    }

    fun cancelConvert() {
        FfmpegExecutor.cancelActive()
    }

    fun dismissGifResult() {
        _uiState.update { it.copy(gifResult = null) }
    }

    fun saveGifToGallery() {
        val result = _uiState.value.gifResult ?: return
        if (_uiState.value.isSavingToGallery) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingToGallery = true) }
            val saveRes = MediaUtils.saveGifToGallery(getApplication(), File(result.filePath))
            saveRes.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSavingToGallery = false,
                            isSavedToGallery = true,
                            message = "已保存到相册 Pictures/GifMaker"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSavingToGallery = false,
                            message = "保存失败: ${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(message = msg) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }
}
