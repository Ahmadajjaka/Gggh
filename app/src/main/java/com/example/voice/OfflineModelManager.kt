package com.example.voice

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

object OfflineModelCatalog {

    val SUPPORTED_MODELS: List<OfflineModelSpec> = listOf(
        OfflineModelSpec(
            id = "whisper-tiny-q5",
            titleAr = "Whisper Tiny عربي (خفيف وسريع)",
            subtitleAr = "مثالي للهواتف المتوسطة (3-4 GB RAM) لتحويل الكلام العربي إلى نص بسرعة",
            type = OfflineAiModelType.STT_WHISPER,
            fileName = "ggml-tiny-q5_1.bin",
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin",
            estimatedSizeMb = 32,
            minRamGb = 3,
            fileExtension = "bin",
            isRecommendedDefault = true
        ),
        OfflineModelSpec(
            id = "whisper-base-q5",
            titleAr = "Whisper Base عربي (متوازن)",
            subtitleAr = "دقة أعلى للهجات والأرقام والمصطلحات مع سرعة ممتازة",
            type = OfflineAiModelType.STT_WHISPER,
            fileName = "ggml-base-q5_1.bin",
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin",
            estimatedSizeMb = 60,
            minRamGb = 4,
            fileExtension = "bin"
        ),
        OfflineModelSpec(
            id = "whisper-small-q5",
            titleAr = "Whisper Small عربي (أعلى دقة)",
            subtitleAr = "دقة عالية للعامية والجمل الطويلة للأجهزة ذات 6 GB RAM فأكثر",
            type = OfflineAiModelType.STT_WHISPER,
            fileName = "ggml-small-q5_1.bin",
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin",
            estimatedSizeMb = 190,
            minRamGb = 6,
            fileExtension = "bin"
        ),
        OfflineModelSpec(
            id = "qwen2.5-0.5b-q4",
            titleAr = "Qwen 2.5 (0.5B) المحلي",
            subtitleAr = "نموذج لغوي خفيف للاستفسارات العربية والـ JSON على الأجهزة المتوسطة",
            type = OfflineAiModelType.LLM_GGUF,
            fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
            estimatedSizeMb = 400,
            minRamGb = 4,
            fileExtension = "gguf",
            isRecommendedDefault = true
        ),
        OfflineModelSpec(
            id = "qwen2.5-1.5b-q4",
            titleAr = "Qwen 2.5 (1.5B) المتقدم",
            subtitleAr = "فهم متقدم للأسئلة المحاسبية المركبة واللغة العربية (6 GB RAM+)",
            type = OfflineAiModelType.LLM_GGUF,
            fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            estimatedSizeMb = 1050,
            minRamGb = 6,
            fileExtension = "gguf"
        )
    )

    fun findSpec(id: String): OfflineModelSpec? = SUPPORTED_MODELS.firstOrNull { it.id == id }

    fun computeRamRecommendation(
        totalRamMb: Long,
        availableRamMb: Long,
        freeStorageMb: Long
    ): DeviceRamRecommendation {
        return when {
            totalRamMb <= 4500L -> DeviceRamRecommendation(
                totalRamMb = totalRamMb,
                availableRamMb = availableRamMb,
                freeStorageMb = freeStorageMb,
                isLowRamDevice = true,
                recommendedSttId = "whisper-tiny-q5",
                recommendedLlmId = if (freeStorageMb > 900) "qwen2.5-0.5b-q4" else null,
                tierLabelAr = "فئة اقتصادية (${totalRamMb / 1024} GB RAM)",
                adviceAr = "ننصح بـ Whisper Tiny (32 MB) مع المحلل العربي الفوري، ويمكن تشغيل Qwen 0.5B (400 MB) عند الحاجة."
            )
            totalRamMb <= 7200L -> DeviceRamRecommendation(
                totalRamMb = totalRamMb,
                availableRamMb = availableRamMb,
                freeStorageMb = freeStorageMb,
                isLowRamDevice = false,
                recommendedSttId = "whisper-base-q5",
                recommendedLlmId = "qwen2.5-0.5b-q4",
                tierLabelAr = "فئة متوسطة (${totalRamMb / 1024} GB RAM)",
                adviceAr = "التوازن المثالي لجهازك: Whisper Base (60 MB) + Qwen 0.5B (400 MB)."
            )
            else -> DeviceRamRecommendation(
                totalRamMb = totalRamMb,
                availableRamMb = availableRamMb,
                freeStorageMb = freeStorageMb,
                isLowRamDevice = false,
                recommendedSttId = "whisper-small-q5",
                recommendedLlmId = "qwen2.5-1.5b-q4",
                tierLabelAr = "فئة عالية (${totalRamMb / 1024} GB RAM)",
                adviceAr = "يدعم جهازك أعلى دقة: Whisper Small (190 MB) + Qwen 1.5B (1 GB)."
            )
        }
    }
}

class OfflineModelManager(
    private val context: Context?,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val _downloadProgress = MutableStateFlow<ModelDownloadProgress?>(null)
    val downloadProgress: StateFlow<ModelDownloadProgress?> = _downloadProgress.asStateFlow()

    @Volatile
    private var downloadCancelled = false

    fun modelsRootDir(): File? {
        val ctx = context ?: return null
        return File(ctx.filesDir, "ai_models").apply { mkdirs() }
    }

    fun getDeviceRamRecommendation(): DeviceRamRecommendation {
        val ctx = context ?: return OfflineModelCatalog.computeRamRecommendation(6144L, 2800L, 4096L)
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        val totalMb = (info.totalMem / (1024L * 1024L)).coerceAtLeast(2048L)
        val availMb = (info.availMem / (1024L * 1024L)).coerceAtLeast(512L)
        val freeStorageMb = runCatching {
            val stat = StatFs((ctx.filesDir ?: Environment.getDataDirectory()).absolutePath)
            stat.availableBytes / (1024L * 1024L)
        }.getOrDefault(4096L)
        return OfflineModelCatalog.computeRamRecommendation(totalMb, availMb, freeStorageMb)
    }

    fun listInstalledModels(customModelsJson: String = "[]"): List<InstalledOfflineModel> {
        val root = modelsRootDir() ?: return emptyList()
        val list = mutableListOf<InstalledOfflineModel>()

        OfflineModelCatalog.SUPPORTED_MODELS.forEach { spec ->
            val subDir = if (spec.type == OfflineAiModelType.STT_WHISPER) "stt" else "llm"
            val file = File(File(root, subDir), spec.fileName)
            if (file.exists() && file.length() > 1024L) {
                list.add(
                    InstalledOfflineModel(
                        specId = spec.id,
                        titleAr = spec.titleAr,
                        type = spec.type,
                        filePath = file.absolutePath,
                        sizeBytes = file.length(),
                        isCustomImported = false,
                        installedAtMs = file.lastModified()
                    )
                )
            }
        }

        // Parse custom imported models persisted in preferences
        runCatching {
            val arr = JSONArray(customModelsJson)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val path = obj.optString("path", "")
                val file = File(path)
                if (file.exists() && file.length() > 1024L) {
                    val type = if (obj.optString("type") == OfflineAiModelType.STT_WHISPER.id) {
                        OfflineAiModelType.STT_WHISPER
                    } else {
                        OfflineAiModelType.LLM_GGUF
                    }
                    list.add(
                        InstalledOfflineModel(
                            specId = obj.optString("id", "custom_${file.name}"),
                            titleAr = obj.optString("title", file.name),
                            type = type,
                            filePath = file.absolutePath,
                            sizeBytes = file.length(),
                            isCustomImported = true,
                            installedAtMs = file.lastModified()
                        )
                    )
                }
            }
        }

        return list.distinctBy { it.filePath }
    }

    fun cancelActiveDownload() {
        downloadCancelled = true
    }

    suspend fun downloadModel(spec: OfflineModelSpec): Result<InstalledOfflineModel> = withContext(Dispatchers.IO) {
        val root = modelsRootDir() ?: return@withContext Result.failure(IllegalStateException("التخزين الداخلي غير متاح"))
        downloadCancelled = false
        val subDirName = if (spec.type == OfflineAiModelType.STT_WHISPER) "stt" else "llm"
        val targetDir = File(root, subDirName).apply { mkdirs() }
        val tempFile = File(targetDir, "${spec.fileName}.part")
        val finalFile = File(targetDir, spec.fileName)

        try {
            _downloadProgress.value = ModelDownloadProgress(spec.id, 0L, spec.estimatedSizeMb * 1024L * 1024L, "جاري الاتصال لتحميل ${spec.titleAr}...")
            val request = Request.Builder().url(spec.downloadUrl).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("فشل التحميل (${response.code}): تأكد من الاتصال بالإنترنت للتحميل لمرة واحدة فقط."))
                }
                val body = response.body ?: return@withContext Result.failure(IllegalStateException("استجابة التحميل فارغة"))
                val total = body.contentLength().takeIf { it > 0L } ?: (spec.estimatedSizeMb * 1024L * 1024L)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buf = ByteArray(32 * 1024)
                        var copied = 0L
                        var lastUiUpdate = 0L
                        while (true) {
                            if (downloadCancelled) {
                                tempFile.delete()
                                return@withContext Result.failure(IllegalStateException("تم إلغاء التحميل"))
                            }
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            copied += read
                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdate >= 220L) {
                                lastUiUpdate = now
                                val mbDone = copied / (1024 * 1024)
                                val mbTot = total / (1024 * 1024)
                                _downloadProgress.value = ModelDownloadProgress(
                                    modelId = spec.id,
                                    downloadedBytes = copied,
                                    totalBytes = total,
                                    statusText = "جاري التحميل: $mbDone / $mbTot MB"
                                )
                            }
                        }
                        output.flush()
                    }
                }
            }
            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            Result.success(
                InstalledOfflineModel(
                    specId = spec.id,
                    titleAr = spec.titleAr,
                    type = spec.type,
                    filePath = finalFile.absolutePath,
                    sizeBytes = finalFile.length(),
                    isCustomImported = false
                )
            )
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(IllegalStateException(e.localizedMessage ?: "تعذر تنزيل النموذج — يمكنك استيراد الملف محلياً من جهازك"))
        } finally {
            _downloadProgress.value = null
        }
    }

    suspend fun importLocalModelUri(
        uri: Uri,
        displayName: String,
        modelType: OfflineAiModelType,
        existingCustomJson: String
    ): Result<Pair<InstalledOfflineModel, String>> = withContext(Dispatchers.IO) {
        val ctx = context ?: return@withContext Result.failure(IllegalStateException("السياق غير متاح"))
        val root = modelsRootDir() ?: return@withContext Result.failure(IllegalStateException("مجلد النماذج غير متاح"))
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank {
            if (modelType == OfflineAiModelType.LLM_GGUF) "imported_model.gguf" else "imported_whisper.bin"
        }
        val expectedExt = if (modelType == OfflineAiModelType.LLM_GGUF) ".gguf" else ".bin"
        if (!safeName.lowercase().endsWith(expectedExt)) {
            return@withContext Result.failure(
                IllegalArgumentException("صيغة الملف غير مطابقة: يرجى اختيار ملف بامتداد $expectedExt")
            )
        }

        val customDir = File(root, "custom").apply { mkdirs() }
        val destFile = File(customDir, safeName)

        try {
            _downloadProgress.value = ModelDownloadProgress("import", 0L, 1L, "جاري استيراد $safeName إلى ذاكرة التطبيق...")
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                val header = ByteArray(4)
                val headerRead = input.read(header)
                if (headerRead < 4) {
                    return@withContext Result.failure(IllegalArgumentException("الملف فارغ أو غير صالح"))
                }
                if (modelType == OfflineAiModelType.LLM_GGUF) {
                    val magic = String(header, Charsets.US_ASCII)
                    if (magic != "GGUF") {
                        return@withContext Result.failure(IllegalArgumentException("هذا الملف لا يبدأ بترويسة GGUF الصالحة"))
                    }
                }
                FileOutputStream(destFile).use { out ->
                    out.write(header, 0, headerRead)
                    input.copyTo(out, bufferSize = 32 * 1024)
                }
            } ?: return@withContext Result.failure(IllegalStateException("تعذر فتح الملف المختار"))

            val specId = "custom_${System.currentTimeMillis()}"
            val installed = InstalledOfflineModel(
                specId = specId,
                titleAr = "نموذج مستورد: $safeName",
                type = modelType,
                filePath = destFile.absolutePath,
                sizeBytes = destFile.length(),
                isCustomImported = true
            )

            val arr = runCatching { JSONArray(existingCustomJson) }.getOrDefault(JSONArray())
            val updatedArr = JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("path") != destFile.absolutePath) {
                    updatedArr.put(obj)
                }
            }
            updatedArr.put(JSONObject().apply {
                put("id", specId)
                put("title", installed.titleAr)
                put("type", modelType.id)
                put("path", destFile.absolutePath)
            })

            Result.success(installed to updatedArr.toString())
        } catch (e: Exception) {
            destFile.delete()
            Result.failure(e)
        } finally {
            _downloadProgress.value = null
        }
    }

    fun deleteInstalledModel(
        model: InstalledOfflineModel,
        existingCustomJson: String
    ): String {
        runCatching { File(model.filePath).delete() }
        val arr = runCatching { JSONArray(existingCustomJson) }.getOrDefault(JSONArray())
        val updated = JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("path") != model.filePath) updated.put(obj)
        }
        return updated.toString()
    }

    fun totalStorageBytes(): Long {
        val root = modelsRootDir() ?: return 0L
        return root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
