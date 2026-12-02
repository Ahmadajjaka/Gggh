package com.example.utils

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.MamoDatabase
import com.example.data.repository.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SafBackupFileEntry(
    val uriString: String,
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

data class SafBackupResult(
    val success: Boolean,
    val fileName: String? = null,
    val fileUri: String? = null,
    val sizeBytes: Long = 0L,
    val prunedCount: Int = 0,
    val errorMessage: String? = null
)

data class SafPermissionCheckResult(
    val ok: Boolean,
    val folderLabel: String,
    val message: String
)

data class SqliteHealthResult(
    val integrityOk: Boolean,
    val integrityMessages: List<String> = emptyList(),
    val foreignKeyViolations: Int = 0,
    val schemaVersion: Int = 0,
    val dbBytes: Long = 0L,
    val walBytes: Long = 0L,
    val shmBytes: Long = 0L,
    val dbPath: String = "",
    val totalRecords: Int = 0
)

data class InspectedDbBackup(
    val sourceUri: String,
    val fileName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isValidSqliteHeader: Boolean,
    val integrityOk: Boolean,
    val integrityDetail: String,
    val schemaVersion: Int,
    val isCompatibleSchema: Boolean,
    val missingTables: List<String> = emptyList(),
    val productsCount: Int = 0,
    val invoicesCount: Int = 0,
    val partiesCount: Int = 0,
    val staffCount: Int = 0,
    val salesCount: Int = 0,
    val purchasesCount: Int = 0,
    val errorMessage: String? = null
) {
    val isReadyToRestore: Boolean
        get() = isValidSqliteHeader && integrityOk && isCompatibleSchema && errorMessage == null

    val totalKeyRecords: Int
        get() = productsCount + invoicesCount + partiesCount + staffCount + salesCount + purchasesCount
}

data class RestoreDbResult(
    val success: Boolean,
    val message: String,
    val restoredFileName: String = "",
    val emergencyBackupPath: String? = null,
    val rolledBack: Boolean = false
)

object SqliteSafBackupManager {
    private val dbOperationMutex = Mutex()
    private val SQLITE_HEADER_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    val REQUIRED_CORE_TABLES = setOf(
        "store_settings",
        "staff_users",
        "products",
        "parties",
        "invoices",
        "invoice_items",
        "cash_transactions",
        "expenses",
        "audit_logs"
    )

    fun buildBackupFileName(timestampMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US)
        return "MAMO_BACKUP_${fmt.format(Date(timestampMs))}.db"
    }

    fun isSqliteMagicHeader(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < SQLITE_HEADER_MAGIC.size) return false
        for (i in SQLITE_HEADER_MAGIC.indices) {
            if (headerBytes[i] != SQLITE_HEADER_MAGIC[i]) return false
        }
        return true
    }

    fun verifyBackupTableCompatibility(existingTables: Set<String>): List<String> {
        val lower = existingTables.map { it.lowercase(Locale.US) }.toSet()
        return REQUIRED_CORE_TABLES.filter { !lower.contains(it) }.sorted()
    }

    fun <T> selectBackupsToPrune(
        sortedNewestFirst: List<T>,
        retentionCount: Int
    ): List<T> {
        val keep = retentionCount.coerceAtLeast(1)
        if (sortedNewestFirst.size <= keep) return emptyList()
        return sortedNewestFirst.drop(keep)
    }

    fun isMamoDbBackupName(name: String?): Boolean {
        val clean = name?.trim().orEmpty()
        return clean.endsWith(".db", ignoreCase = true) &&
            (clean.startsWith("MAMO_BACKUP_", ignoreCase = true) || clean.contains("mamo", ignoreCase = true))
    }

    suspend fun persistSafTreeUri(
        context: Context,
        treeUri: Uri,
        prefsRepo: UserPreferencesRepository
    ): SafPermissionCheckResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        val docTree = DocumentFile.fromTreeUri(appContext, treeUri)
        val label = docTree?.name?.takeIf { it.isNotBlank() }
            ?: runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: treeUri.lastPathSegment
            ?: treeUri.toString()

        if (docTree == null || !docTree.exists() || !docTree.isDirectory) {
            return@withContext SafPermissionCheckResult(
                ok = false,
                folderLabel = label,
                message = "المجلد المختار غير صالح أو تعذر الوصول إليه عبر SAF."
            )
        }

        prefsRepo.setSafBackupFolder(treeUri.toString(), label)
        testSafFolderReadWrite(appContext, treeUri.toString())
    }

    suspend fun testSafFolderReadWrite(
        context: Context,
        treeUriString: String
    ): SafPermissionCheckResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val uri = runCatching { Uri.parse(treeUriString) }.getOrNull()
            ?: return@withContext SafPermissionCheckResult(false, "", "رابط المجلد غير صالح.")
        val docTree = DocumentFile.fromTreeUri(appContext, uri)
            ?: return@withContext SafPermissionCheckResult(false, "", "تعذر فتح مجلد النسخ الاحتياطي.")
        val label = docTree.name?.takeIf { it.isNotBlank() } ?: treeUriString

        if (!docTree.exists() || !docTree.isDirectory || !docTree.canRead() || !docTree.canWrite()) {
            return@withContext SafPermissionCheckResult(
                ok = false,
                folderLabel = label,
                message = "صلاحيات القراءة أو الكتابة للمجلد غير متوفرة. أعد اختيار المجلد."
            )
        }

        val probeName = ".mamo_saf_probe_${System.currentTimeMillis()}.tmp"
        val probe = docTree.createFile("application/octet-stream", probeName)
            ?: return@withContext SafPermissionCheckResult(
                ok = false,
                folderLabel = label,
                message = "فشل اختبار إنشاء ملف داخل المجلد المحدد."
            )
        return@withContext try {
            appContext.contentResolver.openOutputStream(probe.uri)?.use { out ->
                out.write("MAMO_SAF_OK".toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IllegalStateException("تعذر فتح تيار الكتابة للمجلد")
            val readBack = appContext.contentResolver.openInputStream(probe.uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            }
            probe.delete()
            if (readBack == "MAMO_SAF_OK") {
                SafPermissionCheckResult(
                    ok = true,
                    folderLabel = label,
                    message = "صلاحيات القراءة والكتابة للمجلد ($label) تعمل بنجاح."
                )
            } else {
                SafPermissionCheckResult(false, label, "فشل التحقق من قراءة الملف التجريبي.")
            }
        } catch (t: Throwable) {
            runCatching { probe.delete() }
            SafPermissionCheckResult(
                ok = false,
                folderLabel = label,
                message = t.message ?: "فشل اختبار الصلاحيات للمجلد."
            )
        }
    }

    suspend fun listSafBackups(
        context: Context,
        treeUriString: String
    ): List<SafBackupFileEntry> = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return@withContext emptyList()
        val tree = DocumentFile.fromTreeUri(context.applicationContext, uri) ?: return@withContext emptyList()
        if (!tree.exists() || !tree.isDirectory || !tree.canRead()) return@withContext emptyList()
        tree.listFiles()
            .filter { it.isFile && (it.name?.endsWith(".db", ignoreCase = true) == true) }
            .map { file ->
                SafBackupFileEntry(
                    uriString = file.uri.toString(),
                    name = file.name ?: "backup.db",
                    sizeBytes = file.length(),
                    lastModifiedMs = file.lastModified()
                )
            }
            .sortedByDescending { it.lastModifiedMs }
    }

    suspend fun deleteSafBackup(context: Context, fileUriString: String): Boolean = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(fileUriString) }.getOrNull() ?: return@withContext false
        val doc = DocumentFile.fromSingleUri(context.applicationContext, uri) ?: return@withContext false
        runCatching { doc.delete() }.getOrDefault(false)
    }

    suspend fun createConsistentSnapshotFile(
        context: Context,
        targetFile: File
    ): Boolean = dbOperationMutex.withLock {
        withContext(Dispatchers.IO) {
            createConsistentSnapshotInternal(context.applicationContext, targetFile)
        }
    }

    suspend fun exportConsistentSnapshotToUri(
        context: Context,
        destUri: Uri
    ): Result<Long> = dbOperationMutex.withLock {
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val stagingDir = File(appContext.cacheDir, "saf_export_single").apply { mkdirs() }
            val stagingFile = File(stagingDir, "single_export_${System.currentTimeMillis()}.db")
            try {
                createConsistentSnapshotInternal(appContext, stagingFile)
                appContext.contentResolver.openOutputStream(destUri)?.use { out ->
                    FileInputStream(stagingFile).use { input ->
                        input.copyTo(out)
                    }
                    out.flush()
                } ?: error("تعذر فتح ملف الوجهة للكتابة.")
                Result.success(stagingFile.length())
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                runCatching { stagingFile.delete() }
            }
        }
    }

    private fun createConsistentSnapshotInternal(
        appContext: Context,
        stagingFile: File
    ): Boolean {
        if (stagingFile.exists()) stagingFile.delete()
        stagingFile.parentFile?.mkdirs()
        val roomDb = MamoDatabase.getInstance(appContext)
        val writable = roomDb.openHelper.writableDatabase
        // 1) Checkpoint WAL so latest transactions are flushed deterministically
        runCatching {
            writable.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        }

        // 2) Create clean, self-contained SQLite snapshot via VACUUM INTO (or locked copy fallback)
        val vacuumSucceeded = runCatching {
            val escapedPath = stagingFile.absolutePath.replace("'", "''")
            writable.execSQL("VACUUM INTO '$escapedPath'")
        }.isSuccess

        if (!vacuumSucceeded || !stagingFile.exists() || stagingFile.length() == 0L) {
            if (stagingFile.exists()) stagingFile.delete()
            val dbFile = appContext.getDatabasePath(MamoDatabase.DB_NAME)
            writable.beginTransaction()
            try {
                FileInputStream(dbFile).use { input ->
                    FileOutputStream(stagingFile).use { output ->
                        input.copyTo(output)
                        output.fd.sync()
                    }
                }
                writable.setTransactionSuccessful()
            } finally {
                writable.endTransaction()
            }
        }

        // 3) Verify staging .db file integrity before touching SAF or Cloud Drive
        val header = ByteArray(16)
        FileInputStream(stagingFile).use { it.read(header) }
        if (!isSqliteMagicHeader(header)) {
            throw IllegalStateException("ملف النسخة المرحلية لا يحمل ترويسة SQLite سليمة.")
        }
        if (!runQuickCheckOnFile(stagingFile)) {
            throw IllegalStateException("فشل فحص سلامة قاعدة البيانات قبل الحفظ (quick_check).")
        }
        return true
    }

    suspend fun createConsistentDbBackupToSaf(
        context: Context,
        treeUriString: String?,
        retentionCount: Int,
        prefsRepo: UserPreferencesRepository,
        nowMs: Long = System.currentTimeMillis()
    ): SafBackupResult = dbOperationMutex.withLock {
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            if (treeUriString.isNullOrBlank()) {
                val msg = "لم يتم اختيار مجلد نسخ احتياطي (SAF) بعد."
                prefsRepo.recordLocalSafBackupResult(success = false, errorMessage = msg)
                return@withContext SafBackupResult(success = false, errorMessage = msg)
            }
            val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull()
                ?: return@withContext SafBackupResult(success = false, errorMessage = "رابط مجلد SAF غير صالح.")
            val docTree = DocumentFile.fromTreeUri(appContext, treeUri)
            if (docTree == null || !docTree.exists() || !docTree.canWrite()) {
                val msg = "تعذر الكتابة إلى مجلد النسخ الاحتياطي المحدد. يرجى إعادة اختيار المجلد."
                prefsRepo.recordLocalSafBackupResult(success = false, errorMessage = msg)
                return@withContext SafBackupResult(success = false, errorMessage = msg)
            }

            val stagingDir = File(appContext.cacheDir, "saf_db_staging").apply { mkdirs() }
            val stagingFile = File(stagingDir, "staging_backup_$nowMs.db")
            if (stagingFile.exists()) stagingFile.delete()

            return@withContext try {
                createConsistentSnapshotInternal(appContext, stagingFile)

                // 4) Write to SAF DocumentFile
                val targetName = buildBackupFileName(nowMs)
                val targetDoc = docTree.createFile("application/octet-stream", targetName)
                    ?: throw IllegalStateException("تعذر إنشاء ملف النسخة داخل مجلد SAF.")

                try {
                    appContext.contentResolver.openOutputStream(targetDoc.uri)?.use { out ->
                        FileInputStream(stagingFile).use { input ->
                            input.copyTo(out)
                        }
                        out.flush()
                    } ?: throw IllegalStateException("تعذر فتح مخرج الكتابة إلى ملف النسخة.")
                } catch (writeErr: Throwable) {
                    runCatching { targetDoc.delete() }
                    throw writeErr
                }

                val savedSize = stagingFile.length()

                // 5) Only after successful backup, prune older MAMO_BACKUP_*.db files beyond retentionCount
                var pruned = 0
                val existingBackups = docTree.listFiles()
                    .filter { it.isFile && isMamoDbBackupName(it.name) }
                    .sortedByDescending { it.lastModified() }
                val toDelete = selectBackupsToPrune(existingBackups, retentionCount)
                toDelete.forEach { oldDoc ->
                    if (runCatching { oldDoc.delete() }.getOrDefault(false)) {
                        pruned++
                    }
                }

                prefsRepo.recordLocalSafBackupResult(
                    success = true,
                    fileName = targetName,
                    timestampMs = nowMs
                )
                SafBackupResult(
                    success = true,
                    fileName = targetName,
                    fileUri = targetDoc.uri.toString(),
                    sizeBytes = savedSize,
                    prunedCount = pruned
                )
            } catch (t: Throwable) {
                val errMsg = t.message ?: "فشل إنشاء النسخة الاحتياطية لقاعدة SQLite."
                prefsRepo.recordLocalSafBackupResult(success = false, errorMessage = errMsg)
                SafBackupResult(success = false, errorMessage = errMsg)
            } finally {
                runCatching { stagingFile.delete() }
            }
        }
    }

    suspend fun inspectBackupUri(
        context: Context,
        sourceUri: Uri
    ): InspectedDbBackup = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val doc = DocumentFile.fromSingleUri(appContext, sourceUri)
        val fileName = doc?.name ?: sourceUri.lastPathSegment ?: "backup.db"
        val lastMod = doc?.lastModified() ?: 0L
        val tempDir = File(appContext.cacheDir, "restore_inspect").apply { mkdirs() }
        val tempFile = File(tempDir, "inspect_${System.currentTimeMillis()}.db")

        return@withContext try {
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext InspectedDbBackup(
                sourceUri = sourceUri.toString(),
                fileName = fileName,
                sizeBytes = 0L,
                lastModifiedMs = lastMod,
                isValidSqliteHeader = false,
                integrityOk = false,
                integrityDetail = "تعذر قراءة الملف المختار",
                schemaVersion = 0,
                isCompatibleSchema = false,
                errorMessage = "تعذر فتح الملف المختار من النظام."
            )

            val sizeBytes = tempFile.length()
            if (sizeBytes < 100L) {
                return@withContext InspectedDbBackup(
                    sourceUri = sourceUri.toString(),
                    fileName = fileName,
                    sizeBytes = sizeBytes,
                    lastModifiedMs = lastMod,
                    isValidSqliteHeader = false,
                    integrityOk = false,
                    integrityDetail = "حجم الملف صغير جداً أو فارغ",
                    schemaVersion = 0,
                    isCompatibleSchema = false,
                    errorMessage = "الملف فارغ أو تالف."
                )
            }

            val header = ByteArray(16)
            FileInputStream(tempFile).use { it.read(header) }
            if (!isSqliteMagicHeader(header)) {
                return@withContext InspectedDbBackup(
                    sourceUri = sourceUri.toString(),
                    fileName = fileName,
                    sizeBytes = sizeBytes,
                    lastModifiedMs = lastMod,
                    isValidSqliteHeader = false,
                    integrityOk = false,
                    integrityDetail = "ليس ملف SQLite صالحاً",
                    schemaVersion = 0,
                    isCompatibleSchema = false,
                    errorMessage = "الملف المختار ليس قاعدة بيانات SQLite (.db) صالحة."
                )
            }

            val sqliteDb = SQLiteDatabase.openDatabase(
                tempFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            try {
                val integrityMessages = mutableListOf<String>()
                sqliteDb.rawQuery("PRAGMA integrity_check", null).use { c ->
                    while (c.moveToNext()) {
                        integrityMessages.add(c.getString(0) ?: "")
                    }
                }
                val integrityOk = integrityMessages.size == 1 &&
                    integrityMessages.first().equals("ok", ignoreCase = true)

                var schemaVersion = 0
                sqliteDb.rawQuery("PRAGMA user_version", null).use { c ->
                    if (c.moveToFirst()) schemaVersion = c.getInt(0)
                }

                val tables = mutableSetOf<String>()
                sqliteDb.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table'",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        tables.add(c.getString(0) ?: "")
                    }
                }
                val missing = verifyBackupTableCompatibility(tables)
                val compatible = missing.isEmpty() && schemaVersion in 1..4

                fun safeCount(table: String): Int {
                    if (!tables.contains(table)) return 0
                    return runCatching {
                        sqliteDb.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
                            if (c.moveToFirst()) c.getInt(0) else 0
                        }
                    }.getOrDefault(0)
                }

                InspectedDbBackup(
                    sourceUri = sourceUri.toString(),
                    fileName = fileName,
                    sizeBytes = sizeBytes,
                    lastModifiedMs = lastMod,
                    isValidSqliteHeader = true,
                    integrityOk = integrityOk,
                    integrityDetail = if (integrityOk) "ok" else integrityMessages.joinToString(" | "),
                    schemaVersion = schemaVersion,
                    isCompatibleSchema = compatible,
                    missingTables = missing,
                    productsCount = safeCount("products"),
                    invoicesCount = safeCount("invoices"),
                    partiesCount = safeCount("parties"),
                    staffCount = safeCount("staff_users"),
                    salesCount = safeCount("sales"),
                    purchasesCount = safeCount("purchases"),
                    errorMessage = when {
                        !integrityOk -> "فشل فحص السلامة الداخلية لملف النسخة: ${integrityMessages.joinToString()}"
                        !compatible && missing.isNotEmpty() -> "بنية الجداول غير متوافقة (ناقص: ${missing.joinToString()})"
                        !compatible -> "إصدار مخطط القاعدة ($schemaVersion) غير متوافق مع التطبيق الحالي."
                        else -> null
                    }
                )
            } finally {
                runCatching { sqliteDb.close() }
            }
        } catch (t: Throwable) {
            InspectedDbBackup(
                sourceUri = sourceUri.toString(),
                fileName = fileName,
                sizeBytes = tempFile.length(),
                lastModifiedMs = lastMod,
                isValidSqliteHeader = false,
                integrityOk = false,
                integrityDetail = t.message ?: "خطأ غير معروف",
                schemaVersion = 0,
                isCompatibleSchema = false,
                errorMessage = "فشل فحص ملف النسخة: ${t.message ?: "ملف غير صالح"}"
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    suspend fun restoreDatabaseFromUri(
        context: Context,
        sourceUri: Uri,
        onReopenDatabase: (MamoDatabase) -> Unit
    ): RestoreDbResult = dbOperationMutex.withLock {
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val inspection = inspectBackupUri(appContext, sourceUri)
            if (!inspection.isReadyToRestore) {
                return@withContext RestoreDbResult(
                    success = false,
                    message = inspection.errorMessage ?: "ملف النسخة الاحتياطية غير صالح أو غير متوافق.",
                    restoredFileName = inspection.fileName
                )
            }

            val stageDir = File(appContext.cacheDir, "restore_stage").apply { mkdirs() }
            val stagedCandidate = File(stageDir, "candidate_${System.currentTimeMillis()}.db")
            val emergencyDir = File(appContext.filesDir, "pre_restore_emergency").apply { mkdirs() }
            val emergencyBackup = File(emergencyDir, "pre_restore_${System.currentTimeMillis()}.db")

            val liveDbFile = appContext.getDatabasePath(MamoDatabase.DB_NAME)
            val walFile = File(liveDbFile.parentFile, "${MamoDatabase.DB_NAME}-wal")
            val shmFile = File(liveDbFile.parentFile, "${MamoDatabase.DB_NAME}-shm")

            return@withContext try {
                // 1) Copy candidate from SAF URI into private cache
                appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(stagedCandidate).use { output ->
                        input.copyTo(output)
                        output.fd.sync()
                    }
                } ?: throw IllegalStateException("تعذر قراءة ملف النسخة الاحتياطية.")

                // 2) Create clean emergency snapshot of the CURRENT database before replacing
                runCatching {
                    val currentDb = MamoDatabase.getInstance(appContext).openHelper.writableDatabase
                    currentDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                    val escapedEmergency = emergencyBackup.absolutePath.replace("'", "''")
                    currentDb.execSQL("VACUUM INTO '$escapedEmergency'")
                }.onFailure {
                    if (liveDbFile.exists()) {
                        liveDbFile.copyTo(emergencyBackup, overwrite = true)
                    }
                }

                // 3) Close Room safely before swapping files
                MamoDatabase.closeForRestore()

                // 4) Delete stale WAL/SHM and atomically overwrite mamo_accounting.db
                if (walFile.exists()) walFile.delete()
                if (shmFile.exists()) shmFile.delete()

                liveDbFile.parentFile?.mkdirs()
                FileInputStream(stagedCandidate).use { input ->
                    FileOutputStream(liveDbFile).use { output ->
                        input.copyTo(output)
                        output.fd.sync()
                    }
                }

                // 5) Reopen Room and run post-restore verification (integrity + foreign keys)
                val reopened = MamoDatabase.reopenAfterRestore(appContext)
                val writable = reopened.openHelper.writableDatabase
                val integrityOk = writable.query("PRAGMA integrity_check").use { c ->
                    c.moveToFirst() && c.getString(0).equals("ok", ignoreCase = true)
                }
                val fkViolations = writable.query("PRAGMA foreign_key_check").use { c ->
                    c.count
                }

                if (!integrityOk || fkViolations > 0) {
                    throw IllegalStateException(
                        "فشل التحقق بعد الاستعادة (integrity=$integrityOk, fkViolations=$fkViolations)"
                    )
                }

                onReopenDatabase(reopened)

                RestoreDbResult(
                    success = true,
                    message = "تمت استعادة قاعدة البيانات بنجاح من (${inspection.fileName}) والتحقق من سلامتها.",
                    restoredFileName = inspection.fileName,
                    emergencyBackupPath = emergencyBackup.absolutePath,
                    rolledBack = false
                )
            } catch (t: Throwable) {
                // Rollback automatically from emergency snapshot
                var rolledBack = false
                if (emergencyBackup.exists() && emergencyBackup.length() > 0L) {
                    runCatching {
                        MamoDatabase.closeForRestore()
                        if (walFile.exists()) walFile.delete()
                        if (shmFile.exists()) shmFile.delete()
                        emergencyBackup.copyTo(liveDbFile, overwrite = true)
                        val restoredPrev = MamoDatabase.reopenAfterRestore(appContext)
                        onReopenDatabase(restoredPrev)
                        rolledBack = true
                    }
                }
                RestoreDbResult(
                    success = false,
                    message = "فشلت عملية الاستعادة وتم التراجع للنسخة الطارئة: ${t.message ?: "خطأ غير معروف"}",
                    restoredFileName = inspection.fileName,
                    emergencyBackupPath = emergencyBackup.takeIf { it.exists() }?.absolutePath,
                    rolledBack = rolledBack
                )
            } finally {
                runCatching { stagedCandidate.delete() }
            }
        }
    }

    suspend fun runFullHealthCheck(context: Context): SqliteHealthResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath(MamoDatabase.DB_NAME)
        val walFile = File(dbFile.parentFile, "${MamoDatabase.DB_NAME}-wal")
        val shmFile = File(dbFile.parentFile, "${MamoDatabase.DB_NAME}-shm")

        val db = MamoDatabase.getInstance(appContext).openHelper.writableDatabase
        val integrityMessages = mutableListOf<String>()
        runCatching {
            db.query("PRAGMA integrity_check").use { c ->
                while (c.moveToNext()) {
                    integrityMessages.add(c.getString(0) ?: "")
                }
            }
        }
        val integrityOk = integrityMessages.size == 1 &&
            integrityMessages.first().equals("ok", ignoreCase = true)

        val fkViolations = runCatching {
            db.query("PRAGMA foreign_key_check").use { it.count }
        }.getOrDefault(0)

        val schemaVersion = runCatching {
            db.query("PRAGMA user_version").use { if (it.moveToFirst()) it.getInt(0) else 0 }
        }.getOrDefault(0)

        val totalRecords = listOf(
            "products", "parties", "invoices", "invoice_items",
            "expenses", "cash_transactions", "debt_payments", "staff_users", "audit_logs"
        ).sumOf { table ->
            runCatching {
                db.query("SELECT COUNT(*) FROM $table").use { if (it.moveToFirst()) it.getInt(0) else 0 }
            }.getOrDefault(0)
        }

        SqliteHealthResult(
            integrityOk = integrityOk,
            integrityMessages = integrityMessages,
            foreignKeyViolations = fkViolations,
            schemaVersion = schemaVersion,
            dbBytes = if (dbFile.exists()) dbFile.length() else 0L,
            walBytes = if (walFile.exists()) walFile.length() else 0L,
            shmBytes = if (shmFile.exists()) shmFile.length() else 0L,
            dbPath = dbFile.absolutePath,
            totalRecords = totalRecords
        )
    }

    private fun runQuickCheckOnFile(file: File): Boolean {
        return runCatching {
            SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { sqlite ->
                sqlite.rawQuery("PRAGMA quick_check", null).use { c ->
                    c.moveToFirst() && c.getString(0).equals("ok", ignoreCase = true)
                }
            }
        }.getOrDefault(false)
    }
}
