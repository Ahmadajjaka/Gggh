package com.example.voice

import android.content.Context
import android.os.Build
import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import dev.ffmpegkit.llama.LlamaModel
import dev.ffmpegkit.whisper.Whisper
import dev.ffmpegkit.whisper.WhisperConfig
import dev.ffmpegkit.whisper.WhisperModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

object NativeAbiGuard {
    fun isArm64Device(): Boolean {
        return Build.SUPPORTED_ABIS.any { it.equals("arm64-v8a", ignoreCase = true) }
    }
}

/**
 * Offline Speech-to-Text engine backed by whisper.cpp (dev.ffmpegkit.whisper.Whisper).
 * Runs exclusively on-device without external servers, with lazy model loading and explicit release.
 */
class OfflineWhisperSttEngine(private val context: Context?) {
    private val mutex = Mutex()
    private var loadedModel: WhisperModel? = null
    private var loadedPath: String? = null
    private var loadedSpecId: String? = null

    fun currentLoadedSpecId(): String? = loadedSpecId

    fun isModelLoaded(): Boolean = loadedModel?.isValid == true

    suspend fun ensureModelLoaded(model: InstalledOfflineModel): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (loadedPath == model.filePath && loadedModel?.isValid == true) {
                return@withContext Result.success(Unit)
            }
            releaseLocked()
            val ctx = context ?: return@withContext Result.failure(IllegalStateException("السياق غير متاح"))
            if (!File(model.filePath).exists()) {
                return@withContext Result.failure(IllegalStateException("ملف نموذج Whisper غير موجود محلياً"))
            }
            if (!NativeAbiGuard.isArm64Device()) {
                return@withContext Result.failure(
                    IllegalStateException("معمارية المعالج الحالية لا تدعم مكتبة Whisper ARM64 الأصلية — يعمل الميكروفون بالمحلل الفوري أو عبر النظام.")
                )
            }
            runCatching {
                val handle = Whisper.loadModel(ctx, model.filePath)
                loadedModel = handle
                loadedPath = model.filePath
                loadedSpecId = model.specId
            }
        }
    }

    suspend fun transcribeWav(
        wavFile: File,
        preset: VoiceQualityPreset
    ): Result<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val model = loadedModel ?: return@withContext Result.failure(
                IllegalStateException("لم يتم تحميل نموذج Whisper في الذاكرة")
            )
            if (!model.isValid) {
                return@withContext Result.failure(IllegalStateException("نموذج Whisper مفرغ من الذاكرة"))
            }
            runCatching {
                val config = WhisperConfig(
                    language = "ar",
                    translate = false,
                    threads = preset.whisperThreads,
                    maxSegmentLength = 0,
                    printTimestamps = false
                )
                val result = Whisper.transcribe(model, wavFile.absolutePath, config)
                result.text.trim()
            }
        }
    }

    suspend fun release() = withContext(Dispatchers.IO) {
        mutex.withLock { releaseLocked() }
    }

    private fun releaseLocked() {
        loadedModel?.let { m -> runCatching { Whisper.releaseModel(m) } }
        loadedModel = null
        loadedPath = null
        loadedSpecId = null
    }
}

/**
 * Optional local GGUF LLM engine backed by llama.cpp (dev.ffmpegkit.llama.Llama).
 * Completely non-blocking when no GGUF model is loaded; supports structured JSON intent routing + Q&A.
 */
class OfflineLlamaLlmEngine {
    private val mutex = Mutex()
    private var loadedModel: LlamaModel? = null
    private var loadedPath: String? = null
    private var loadedSpecId: String? = null

    fun currentLoadedSpecId(): String? = loadedSpecId

    fun isModelLoaded(): Boolean = loadedModel?.isLoaded == true

    suspend fun ensureModelLoaded(
        model: InstalledOfflineModel,
        preset: VoiceQualityPreset
    ): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (loadedPath == model.filePath && loadedModel?.isLoaded == true) {
                return@withContext Result.success(Unit)
            }
            releaseLocked()
            if (!File(model.filePath).exists()) {
                return@withContext Result.failure(IllegalStateException("ملف GGUF غير موجود محلياً"))
            }
            if (!NativeAbiGuard.isArm64Device()) {
                return@withContext Result.failure(
                    IllegalStateException("معمارية الجهاز لا تدعم ARM64 GGUF — يستمر العمل بالمحلل المحلي السريع.")
                )
            }
            runCatching {
                val cfg = LlamaConfig(
                    contextSize = preset.llamaContextSize,
                    threads = preset.llamaThreads,
                    gpuLayers = 0,
                    temperature = 0.25f,
                    topP = 0.9f,
                    topK = 40,
                    seed = 42
                )
                val handle = Llama.loadModel(model.filePath, cfg)
                loadedModel = handle
                loadedPath = model.filePath
                loadedSpecId = model.specId
            }
        }
    }

    suspend fun completeWithContext(
        systemPrompt: String,
        userPrompt: String,
        preset: VoiceQualityPreset
    ): Result<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val model = loadedModel ?: return@withContext Result.failure(
                IllegalStateException("لا يوجد نموذج GGUF محمل حالياً")
            )
            if (!model.isLoaded) {
                return@withContext Result.failure(IllegalStateException("نموذج GGUF غير جاهز"))
            }
            runCatching {
                val res = Llama.complete(
                    model = model,
                    prompt = userPrompt,
                    systemPrompt = systemPrompt,
                    maxTokens = preset.maxTokens
                )
                res.text.trim()
            }
        }
    }

    suspend fun release() = withContext(Dispatchers.IO) {
        mutex.withLock { releaseLocked() }
    }

    private fun releaseLocked() {
        loadedModel?.let { m -> runCatching { Llama.releaseModel(m) } }
        loadedModel = null
        loadedPath = null
        loadedSpecId = null
    }
}
