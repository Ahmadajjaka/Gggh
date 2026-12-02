package com.example.utils

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.repository.UserPreferencesRepository
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class GoogleDriveBackupEntry(
    val fileId: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedAtMs: Long
)

sealed interface DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome
    data class Error(val message: String) : DriveAuthOutcome
}

data class DriveUploadResult(
    val success: Boolean,
    val fileId: String? = null,
    val fileName: String? = null,
    val sizeBytes: Long = 0L,
    val errorMessage: String? = null
)

object GoogleDriveBackupManager {
    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val DRIVE_FOLDER_NAME = "MAMO_Accounting_Backups"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    suspend fun authorizeDriveAccess(
        context: Context,
        linkedEmail: String
    ): DriveAuthOutcome = withContext(Dispatchers.IO) {
        val cleanEmail = linkedEmail.trim()
        if (cleanEmail.isBlank()) {
            return@withContext DriveAuthOutcome.Error("يرجى اختيار بريد Google المرتبط بالنسخ الاحتياطي أولاً.")
        }
        return@withContext try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .setAccount(Account(cleanEmail, "com.google"))
                .build()
            val result = Identity.getAuthorizationClient(context.applicationContext)
                .authorize(request)
                .await()
            val pending = result.pendingIntent
            val token = result.accessToken
            when {
                result.hasResolution() && pending != null -> DriveAuthOutcome.NeedsResolution(pending)
                !token.isNullOrBlank() -> DriveAuthOutcome.Authorized(token)
                else -> DriveAuthOutcome.Error("تعذر الحصول على تصريح الوصول إلى Google Drive لهذا البريد ($cleanEmail).")
            }
        } catch (t: Throwable) {
            DriveAuthOutcome.Error(
                t.localizedMessage ?: "تعذر تفويض Google Drive. تأكد من تفعيل حساب Google وخدمات Play على الجهاز."
            )
        }
    }

    fun extractTokenFromResolutionIntent(context: Context, data: Intent?): String? {
        if (data == null) return null
        return runCatching {
            Identity.getAuthorizationClient(context.applicationContext)
                .getAuthorizationResultFromIntent(data)
                .accessToken
        }.getOrNull()
    }

    suspend fun uploadSqliteBackupToDrive(
        context: Context,
        accessToken: String,
        linkedEmail: String,
        prefsRepo: UserPreferencesRepository,
        nowMs: Long = System.currentTimeMillis()
    ): DriveUploadResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val stagingDir = File(appContext.cacheDir, "gdrive_staging").apply { mkdirs() }
        val stagingFile = File(stagingDir, "gdrive_stage_$nowMs.db")
        try {
            SqliteSafBackupManager.createConsistentSnapshotFile(appContext, stagingFile)
            val folderId = ensureDriveFolder(accessToken)
            val targetName = SqliteSafBackupManager.buildBackupFileName(nowMs)

            val metadataJson = JSONObject().apply {
                put("name", targetName)
                put("parents", JSONArray().put(folderId))
                put("mimeType", "application/x-sqlite3")
                put("description", "MAMO Accounting SQLite Backup ($linkedEmail)")
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addPart(
                    metadataJson.toRequestBody("application/json; charset=utf-8".toMediaType())
                )
                .addPart(
                    stagingFile.asRequestBody("application/octet-stream".toMediaType())
                )
                .build()

            val req = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,size")
                .addHeader("Authorization", "Bearer $accessToken")
                .post(multipartBody)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val err = parseDriveError(resp.code, bodyStr)
                    prefsRepo.recordGoogleDriveBackupResult(success = false, errorMessage = err)
                    return@withContext DriveUploadResult(success = false, errorMessage = err)
                }
                val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                val fileId = json?.optString("id")?.takeIf { it.isNotBlank() }
                val uploadedSize = stagingFile.length()
                prefsRepo.recordGoogleDriveBackupResult(
                    success = true,
                    fileName = targetName,
                    timestampMs = nowMs
                )
                DriveUploadResult(
                    success = true,
                    fileId = fileId,
                    fileName = targetName,
                    sizeBytes = uploadedSize
                )
            }
        } catch (t: Throwable) {
            val err = t.localizedMessage ?: "فشل رفع نسخة قاعدة البيانات إلى Google Drive."
            prefsRepo.recordGoogleDriveBackupResult(success = false, errorMessage = err)
            DriveUploadResult(success = false, errorMessage = err)
        } finally {
            runCatching { stagingFile.delete() }
        }
    }

    suspend fun listDriveBackups(accessToken: String): Result<List<GoogleDriveBackupEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val folderId = findDriveFolderId(accessToken) ?: return@runCatching emptyList()
                val q = "'$folderId' in parents and trashed = false and name contains '.db'"
                val encodedQ = URLEncoder.encode(q, "UTF-8")
                val fields = URLEncoder.encode("files(id,name,size,modifiedTime)", "UTF-8")
                val url = "https://www.googleapis.com/drive/v3/files?q=$encodedQ&fields=$fields&orderBy=modifiedTime%20desc&pageSize=30"
                val req = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error(parseDriveError(resp.code, bodyStr))
                    }
                    val filesArr = JSONObject(bodyStr).optJSONArray("files") ?: JSONArray()
                    val out = mutableListOf<GoogleDriveBackupEntry>()
                    for (i in 0 until filesArr.length()) {
                        val obj = filesArr.optJSONObject(i) ?: continue
                        val id = obj.optString("id")
                        val name = obj.optString("name")
                        if (id.isBlank() || !name.endsWith(".db", ignoreCase = true)) continue
                        val size = obj.optString("size").toLongOrNull() ?: 0L
                        val modMs = parseIso8601ToMs(obj.optString("modifiedTime"))
                        out.add(
                            GoogleDriveBackupEntry(
                                fileId = id,
                                name = name,
                                sizeBytes = size,
                                modifiedAtMs = modMs
                            )
                        )
                    }
                    out
                }
            }
        }

    suspend fun downloadDriveBackupToCacheUri(
        context: Context,
        accessToken: String,
        fileId: String,
        fileName: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "drive_backup_${System.currentTimeMillis()}.db" }
            val outDir = File(context.applicationContext.cacheDir, "gdrive_restore").apply { mkdirs() }
            val outFile = File(outDir, safeName)
            if (outFile.exists()) outFile.delete()

            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    error(parseDriveError(resp.code, err))
                }
                val stream = resp.body?.byteStream() ?: error("ملف النسخة فارغ على Google Drive.")
                stream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                        output.fd.sync()
                    }
                }
            }
            Uri.fromFile(outFile)
        }
    }

    suspend fun deleteDriveBackup(accessToken: String, fileId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$fileId")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .delete()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 204) {
                        error(parseDriveError(resp.code, resp.body?.string().orEmpty()))
                    }
                }
            }
        }

    private fun findDriveFolderId(accessToken: String): String? {
        val q = "name = '$DRIVE_FOLDER_NAME' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val encodedQ = URLEncoder.encode(q, "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?q=$encodedQ&fields=files(id,name)&pageSize=5"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(parseDriveError(resp.code, bodyStr))
            val files = JSONObject(bodyStr).optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            return files.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
        }
    }

    private fun ensureDriveFolder(accessToken: String): String {
        findDriveFolderId(accessToken)?.let { return it }
        val json = JSONObject().apply {
            put("name", DRIVE_FOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
        }.toString()
        val req = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?fields=id")
            .addHeader("Authorization", "Bearer $accessToken")
            .post(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(parseDriveError(resp.code, bodyStr))
            return JSONObject(bodyStr).getString("id")
        }
    }

    private fun parseDriveError(code: Int, body: String): String {
        val msg = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")
        }.getOrNull()
        return when (code) {
            401 -> "انتهت صلاحية تفويض Google Drive. أعد ربط البريد وحاول مجدداً."
            403 -> "صلاحيات Google Drive غير مفعلة أو محظورة: ${msg ?: "تأكد من تفعيل Drive API"}"
            else -> msg?.takeIf { it.isNotBlank() } ?: "خطأ Google Drive ($code)"
        }
    }

    private fun parseIso8601ToMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (p in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(raw)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }
}
