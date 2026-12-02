package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.Mamo3dThemeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.mamoDataStore: DataStore<Preferences> by preferencesDataStore(name = "mamo_prefs")

enum class BackupFrequency(val id: String, val arabicLabel: String) {
    DAILY("DAILY", "يومياً"),
    WEEKLY("WEEKLY", "أسبوعياً"),
    CUSTOM_HOURS("CUSTOM_HOURS", "كل عدد ساعات مخصص");

    companion object {
        fun fromId(id: String?): BackupFrequency =
            entries.firstOrNull { it.id == id } ?: DAILY
    }
}

data class BackupAndCloudPrefs(
    val firebaseCloudEnabled: Boolean = false,
    val lastCloudSyncAtMs: Long = 0L,
    val lastCloudError: String? = null,
    val cloudMigrationCompleted: Boolean = false,
    val safBackupTreeUri: String? = null,
    val safBackupFolderLabel: String = "",
    val autoBackupEnabled: Boolean = true,
    val autoBackupFrequency: BackupFrequency = BackupFrequency.DAILY,
    val autoBackupIntervalHours: Int = 24,
    val autoBackupRetentionCount: Int = 10,
    val lastLocalSafBackupAtMs: Long = 0L,
    val lastLocalSafBackupFile: String? = null,
    val lastLocalSafBackupError: String? = null,
    val biometricUnlockEnabled: Boolean = true,
    val googleDriveBackupEmail: String? = null,
    val lastGoogleDriveBackupAtMs: Long = 0L,
    val lastGoogleDriveBackupFile: String? = null,
    val lastGoogleDriveBackupError: String? = null
)

object StoreCategoryCatalog {
    val DEFAULT_CATEGORIES: List<String> = listOf(
        "كهرباء",
        "كهربائيات",
        "صحية",
        "أدوات بناء",
        "خردوات عامة"
    )

    fun mergeCategories(
        customCategories: List<String>,
        productCategories: List<String>
    ): List<String> {
        val result = linkedSetOf<String>()
        DEFAULT_CATEGORIES.forEach { cat ->
            val trimmed = cat.trim()
            if (trimmed.isNotEmpty()) result.add(trimmed)
        }
        customCategories.forEach { cat ->
            val trimmed = cat.trim()
            if (trimmed.isNotEmpty()) result.add(trimmed)
        }
        productCategories.forEach { cat ->
            val trimmed = cat.trim()
            if (trimmed.isNotEmpty()) result.add(trimmed)
        }
        return result.toList()
    }
}

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        // Default is Light Mode (false) per user selection
        val IS_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val THEME_STYLE_ID = stringPreferencesKey("mamo_3d_theme_style")
        val ACTIVE_STAFF_ID = longPreferencesKey("active_staff_id")
        val LAST_UNLOCKED_STAFF_ID = longPreferencesKey("last_unlocked_staff_id")
        val IS_APP_LOCKED = booleanPreferencesKey("is_app_locked")
        val BIOMETRIC_UNLOCK_ENABLED = booleanPreferencesKey("biometric_unlock_enabled")
        val REMEMBER_ME = booleanPreferencesKey("remember_me")
        val SAVED_IDENTIFIER = stringPreferencesKey("saved_login_identifier")
        val ACCOUNT_IDENTIFIERS_JSON = stringPreferencesKey("account_identifiers_json")
        val IS_GUEST_SESSION = booleanPreferencesKey("is_guest_session")
        val INTRUDER_CAMERA_ENABLED = booleanPreferencesKey("intruder_camera_enabled")
        val LOCAL_ONLY_STORAGE_MODE = booleanPreferencesKey("local_only_storage_mode")
        val FIREBASE_CLOUD_ENABLED = booleanPreferencesKey("firebase_cloud_enabled")
        val LAST_CLOUD_SYNC_AT_MS = longPreferencesKey("last_cloud_sync_at_ms")
        val LAST_CLOUD_ERROR = stringPreferencesKey("last_cloud_error")
        val CLOUD_MIGRATION_COMPLETED = booleanPreferencesKey("cloud_migration_completed")
        val SAF_BACKUP_TREE_URI = stringPreferencesKey("saf_backup_tree_uri")
        val SAF_BACKUP_FOLDER_LABEL = stringPreferencesKey("saf_backup_folder_label")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_FREQUENCY = stringPreferencesKey("auto_backup_frequency")
        val AUTO_BACKUP_INTERVAL_HOURS = intPreferencesKey("auto_backup_interval_hours")
        val AUTO_BACKUP_RETENTION_COUNT = intPreferencesKey("auto_backup_retention_count")
        val LAST_LOCAL_SAF_BACKUP_AT_MS = longPreferencesKey("last_local_saf_backup_at_ms")
        val LAST_LOCAL_SAF_BACKUP_FILE = stringPreferencesKey("last_local_saf_backup_file")
        val LAST_LOCAL_SAF_BACKUP_ERROR = stringPreferencesKey("last_local_saf_backup_error")
        val WATERMARK_SETTINGS_MS = longPreferencesKey("cloud_watermark_settings_ms")
        val WATERMARK_PRODUCTS_MS = longPreferencesKey("cloud_watermark_products_ms")
        val WATERMARK_PARTIES_MS = longPreferencesKey("cloud_watermark_parties_ms")
        val WATERMARK_INVOICES_MS = longPreferencesKey("cloud_watermark_invoices_ms")
        val WATERMARK_LEDGER_MS = longPreferencesKey("cloud_watermark_ledger_ms")
        val GOOGLE_DRIVE_BACKUP_EMAIL = stringPreferencesKey("google_drive_backup_email")
        val LAST_GDRIVE_BACKUP_AT_MS = longPreferencesKey("last_gdrive_backup_at_ms")
        val LAST_GDRIVE_BACKUP_FILE = stringPreferencesKey("last_gdrive_backup_file")
        val LAST_GDRIVE_BACKUP_ERROR = stringPreferencesKey("last_gdrive_backup_error")
        val CUSTOM_CATEGORIES_JSON = stringPreferencesKey("custom_store_categories_json")
        val SPLASH_WELCOME_AUDIO_URI = stringPreferencesKey("splash_welcome_audio_uri")
        val SPLASH_AUDIO_MUTED = booleanPreferencesKey("splash_audio_muted")
    }

    data class CloudSyncWatermarks(
        val settingsMs: Long = 0L,
        val productsMs: Long = 0L,
        val partiesMs: Long = 0L,
        val invoicesMs: Long = 0L,
        val ledgerMs: Long = 0L
    )

    val backupAndCloudPrefs: Flow<BackupAndCloudPrefs> = context.mamoDataStore.data.map { prefs ->
        val cloudEnabled = prefs[Keys.FIREBASE_CLOUD_ENABLED] ?: false
        BackupAndCloudPrefs(
            firebaseCloudEnabled = cloudEnabled,
            lastCloudSyncAtMs = prefs[Keys.LAST_CLOUD_SYNC_AT_MS] ?: 0L,
            lastCloudError = prefs[Keys.LAST_CLOUD_ERROR]?.takeIf { it.isNotBlank() },
            cloudMigrationCompleted = prefs[Keys.CLOUD_MIGRATION_COMPLETED] ?: false,
            safBackupTreeUri = prefs[Keys.SAF_BACKUP_TREE_URI]?.takeIf { it.isNotBlank() },
            safBackupFolderLabel = prefs[Keys.SAF_BACKUP_FOLDER_LABEL] ?: "",
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: true,
            autoBackupFrequency = BackupFrequency.fromId(prefs[Keys.AUTO_BACKUP_FREQUENCY]),
            autoBackupIntervalHours = (prefs[Keys.AUTO_BACKUP_INTERVAL_HOURS] ?: 24).coerceIn(1, 168),
            autoBackupRetentionCount = (prefs[Keys.AUTO_BACKUP_RETENTION_COUNT] ?: 10).coerceIn(1, 100),
            lastLocalSafBackupAtMs = prefs[Keys.LAST_LOCAL_SAF_BACKUP_AT_MS] ?: 0L,
            lastLocalSafBackupFile = prefs[Keys.LAST_LOCAL_SAF_BACKUP_FILE]?.takeIf { it.isNotBlank() },
            lastLocalSafBackupError = prefs[Keys.LAST_LOCAL_SAF_BACKUP_ERROR]?.takeIf { it.isNotBlank() },
            biometricUnlockEnabled = prefs[Keys.BIOMETRIC_UNLOCK_ENABLED] ?: true,
            googleDriveBackupEmail = prefs[Keys.GOOGLE_DRIVE_BACKUP_EMAIL]?.takeIf { it.isNotBlank() },
            lastGoogleDriveBackupAtMs = prefs[Keys.LAST_GDRIVE_BACKUP_AT_MS] ?: 0L,
            lastGoogleDriveBackupFile = prefs[Keys.LAST_GDRIVE_BACKUP_FILE]?.takeIf { it.isNotBlank() },
            lastGoogleDriveBackupError = prefs[Keys.LAST_GDRIVE_BACKUP_ERROR]?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun getBackupAndCloudPrefs(): BackupAndCloudPrefs = backupAndCloudPrefs.first()

    val isAppLocked: Flow<Boolean> = context.mamoDataStore.data.map { prefs ->
        prefs[Keys.IS_APP_LOCKED] ?: false
    }

    val lastUnlockedStaffId: Flow<Long?> = context.mamoDataStore.data.map { prefs ->
        val id = prefs[Keys.LAST_UNLOCKED_STAFF_ID] ?: prefs[Keys.ACTIVE_STAFF_ID] ?: 0L
        if (id > 0L) id else null
    }

    val cloudSyncWatermarks: Flow<CloudSyncWatermarks> = context.mamoDataStore.data.map { prefs ->
        CloudSyncWatermarks(
            settingsMs = prefs[Keys.WATERMARK_SETTINGS_MS] ?: 0L,
            productsMs = prefs[Keys.WATERMARK_PRODUCTS_MS] ?: 0L,
            partiesMs = prefs[Keys.WATERMARK_PARTIES_MS] ?: 0L,
            invoicesMs = prefs[Keys.WATERMARK_INVOICES_MS] ?: 0L,
            ledgerMs = prefs[Keys.WATERMARK_LEDGER_MS] ?: 0L
        )
    }

    suspend fun getCloudSyncWatermarks(): CloudSyncWatermarks = cloudSyncWatermarks.first()

    suspend fun updateCloudSyncWatermarks(watermarks: CloudSyncWatermarks) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.WATERMARK_SETTINGS_MS] = watermarks.settingsMs
            prefs[Keys.WATERMARK_PRODUCTS_MS] = watermarks.productsMs
            prefs[Keys.WATERMARK_PARTIES_MS] = watermarks.partiesMs
            prefs[Keys.WATERMARK_INVOICES_MS] = watermarks.invoicesMs
            prefs[Keys.WATERMARK_LEDGER_MS] = watermarks.ledgerMs
        }
    }

    suspend fun resetCloudSyncWatermarks(
        resetProducts: Boolean = true,
        resetParties: Boolean = true,
        resetInvoices: Boolean = true,
        resetLedger: Boolean = true,
        resetSettings: Boolean = true
    ) {
        context.mamoDataStore.edit { prefs ->
            if (resetSettings) prefs[Keys.WATERMARK_SETTINGS_MS] = 0L
            if (resetProducts) prefs[Keys.WATERMARK_PRODUCTS_MS] = 0L
            if (resetParties) prefs[Keys.WATERMARK_PARTIES_MS] = 0L
            if (resetInvoices) prefs[Keys.WATERMARK_INVOICES_MS] = 0L
            if (resetLedger) prefs[Keys.WATERMARK_LEDGER_MS] = 0L
        }
    }

    val isDarkTheme: Flow<Boolean> = context.mamoDataStore.data.map { prefs ->
        val explicit = Mamo3dThemeStyle.fromId(prefs[Keys.THEME_STYLE_ID])
        explicit?.isDark ?: (prefs[Keys.IS_DARK_THEME] ?: false)
    }

    val selectedTheme: Flow<Mamo3dThemeStyle> = context.mamoDataStore.data.map { prefs ->
        Mamo3dThemeStyle.fromId(prefs[Keys.THEME_STYLE_ID])
            ?: if (prefs[Keys.IS_DARK_THEME] == true) Mamo3dThemeStyle.MIDNIGHT_GOLD_3D else Mamo3dThemeStyle.ROYAL_NAVY_LIGHT
    }

    val activeStaffId: Flow<Long?> = context.mamoDataStore.data.map { prefs ->
        val id = prefs[Keys.ACTIVE_STAFF_ID] ?: 0L
        if (id > 0L) id else null
    }

    val rememberMe: Flow<Boolean> = context.mamoDataStore.data.map { prefs ->
        prefs[Keys.REMEMBER_ME] ?: false
    }

    val savedLoginIdentifier: Flow<String> = context.mamoDataStore.data.map { prefs ->
        prefs[Keys.SAVED_IDENTIFIER] ?: ""
    }

    val isGuestSession: Flow<Boolean> = context.mamoDataStore.data.map { prefs ->
        prefs[Keys.IS_GUEST_SESSION] ?: false
    }

    val intruderCameraEnabled: Flow<Boolean> = context.mamoDataStore.data.map { prefs ->
        prefs[Keys.INTRUDER_CAMERA_ENABLED] ?: true
    }

    val localOnlyStorageMode: Flow<Boolean> = context.mamoDataStore.data.map { prefs ->
        !(prefs[Keys.FIREBASE_CLOUD_ENABLED] ?: false)
    }

    suspend fun setFirebaseCloudEnabled(enabled: Boolean) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.FIREBASE_CLOUD_ENABLED] = enabled
            prefs[Keys.LOCAL_ONLY_STORAGE_MODE] = !enabled
            if (!enabled) {
                prefs.remove(Keys.LAST_CLOUD_ERROR)
            }
        }
    }

    suspend fun recordCloudSyncResult(success: Boolean, timestampMs: Long = System.currentTimeMillis(), errorMessage: String? = null) {
        context.mamoDataStore.edit { prefs ->
            if (success) {
                prefs[Keys.LAST_CLOUD_SYNC_AT_MS] = timestampMs
                prefs.remove(Keys.LAST_CLOUD_ERROR)
            } else if (!errorMessage.isNullOrBlank()) {
                prefs[Keys.LAST_CLOUD_ERROR] = errorMessage.take(300)
            }
        }
    }

    suspend fun setCloudMigrationCompleted(completed: Boolean) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.CLOUD_MIGRATION_COMPLETED] = completed
        }
    }

    suspend fun setSafBackupFolder(treeUri: String?, folderLabel: String) {
        context.mamoDataStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) {
                prefs.remove(Keys.SAF_BACKUP_TREE_URI)
                prefs.remove(Keys.SAF_BACKUP_FOLDER_LABEL)
            } else {
                prefs[Keys.SAF_BACKUP_TREE_URI] = treeUri
                prefs[Keys.SAF_BACKUP_FOLDER_LABEL] = folderLabel.ifBlank { treeUri }
            }
        }
    }

    suspend fun updateAutoBackupConfig(
        enabled: Boolean,
        frequency: BackupFrequency,
        intervalHours: Int,
        retentionCount: Int
    ) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.AUTO_BACKUP_ENABLED] = enabled
            prefs[Keys.AUTO_BACKUP_FREQUENCY] = frequency.id
            prefs[Keys.AUTO_BACKUP_INTERVAL_HOURS] = intervalHours.coerceIn(1, 168)
            prefs[Keys.AUTO_BACKUP_RETENTION_COUNT] = retentionCount.coerceIn(1, 100)
        }
    }

    suspend fun recordLocalSafBackupResult(
        success: Boolean,
        fileName: String? = null,
        timestampMs: Long = System.currentTimeMillis(),
        errorMessage: String? = null
    ) {
        context.mamoDataStore.edit { prefs ->
            if (success) {
                prefs[Keys.LAST_LOCAL_SAF_BACKUP_AT_MS] = timestampMs
                if (!fileName.isNullOrBlank()) {
                    prefs[Keys.LAST_LOCAL_SAF_BACKUP_FILE] = fileName
                }
                prefs.remove(Keys.LAST_LOCAL_SAF_BACKUP_ERROR)
            } else if (!errorMessage.isNullOrBlank()) {
                prefs[Keys.LAST_LOCAL_SAF_BACKUP_ERROR] = errorMessage.take(300)
            }
        }
    }

    suspend fun setBiometricUnlockEnabled(enabled: Boolean) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_UNLOCK_ENABLED] = enabled
        }
    }

    suspend fun setGoogleDriveBackupEmail(email: String?) {
        val clean = email?.trim().orEmpty()
        context.mamoDataStore.edit { prefs ->
            if (clean.isBlank()) {
                prefs.remove(Keys.GOOGLE_DRIVE_BACKUP_EMAIL)
                prefs.remove(Keys.LAST_GDRIVE_BACKUP_ERROR)
            } else {
                prefs[Keys.GOOGLE_DRIVE_BACKUP_EMAIL] = clean
                prefs.remove(Keys.LAST_GDRIVE_BACKUP_ERROR)
            }
        }
    }

    suspend fun recordGoogleDriveBackupResult(
        success: Boolean,
        fileName: String? = null,
        timestampMs: Long = System.currentTimeMillis(),
        errorMessage: String? = null
    ) {
        context.mamoDataStore.edit { prefs ->
            if (success) {
                prefs[Keys.LAST_GDRIVE_BACKUP_AT_MS] = timestampMs
                if (!fileName.isNullOrBlank()) {
                    prefs[Keys.LAST_GDRIVE_BACKUP_FILE] = fileName
                }
                prefs.remove(Keys.LAST_GDRIVE_BACKUP_ERROR)
            } else if (!errorMessage.isNullOrBlank()) {
                prefs[Keys.LAST_GDRIVE_BACKUP_ERROR] = errorMessage.take(300)
            }
        }
    }

    suspend fun setAppLocked(locked: Boolean) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.IS_APP_LOCKED] = locked
            if (locked) {
                val active = prefs[Keys.ACTIVE_STAFF_ID] ?: 0L
                if (active > 0L) {
                    prefs[Keys.LAST_UNLOCKED_STAFF_ID] = active
                }
            }
        }
    }

    suspend fun setIntruderCameraEnabled(enabled: Boolean) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.INTRUDER_CAMERA_ENABLED] = enabled
        }
    }

    suspend fun setLocalOnlyStorageMode(enabled: Boolean) {
        setFirebaseCloudEnabled(!enabled)
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.IS_DARK_THEME] = enabled
            val fallback = if (enabled) Mamo3dThemeStyle.MIDNIGHT_GOLD_3D else Mamo3dThemeStyle.ROYAL_NAVY_LIGHT
            prefs[Keys.THEME_STYLE_ID] = fallback.id
        }
    }

    suspend fun setSelectedTheme(style: Mamo3dThemeStyle) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.THEME_STYLE_ID] = style.id
            prefs[Keys.IS_DARK_THEME] = style.isDark
        }
    }

    suspend fun setActiveStaffId(staffId: Long?) {
        context.mamoDataStore.edit { prefs ->
            if (staffId == null) {
                prefs.remove(Keys.ACTIVE_STAFF_ID)
            } else {
                prefs[Keys.ACTIVE_STAFF_ID] = staffId
                prefs[Keys.LAST_UNLOCKED_STAFF_ID] = staffId
                prefs[Keys.IS_GUEST_SESSION] = false
                prefs[Keys.IS_APP_LOCKED] = false
            }
        }
    }

    suspend fun setGuestSession(enabled: Boolean) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.IS_GUEST_SESSION] = enabled
            if (enabled) {
                prefs.remove(Keys.ACTIVE_STAFF_ID)
            }
        }
    }

    suspend fun setRememberMe(enabled: Boolean, identifier: String) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.REMEMBER_ME] = enabled
            if (enabled && identifier.isNotBlank()) {
                prefs[Keys.SAVED_IDENTIFIER] = identifier.trim()
            } else {
                prefs.remove(Keys.SAVED_IDENTIFIER)
            }
        }
    }

    suspend fun bindAccountIdentifier(identifier: String, staffId: Long) {
        val normalized = identifier.trim().lowercase()
        if (normalized.isEmpty() || staffId <= 0L) return
        context.mamoDataStore.edit { prefs ->
            val current = runCatching {
                JSONObject(prefs[Keys.ACCOUNT_IDENTIFIERS_JSON] ?: "{}")
            }.getOrElse { JSONObject() }
            current.put(normalized, staffId)
            prefs[Keys.ACCOUNT_IDENTIFIERS_JSON] = current.toString()
        }
    }

    suspend fun findStaffIdByIdentifier(identifier: String): Long? {
        val normalized = identifier.trim().lowercase()
        if (normalized.isEmpty()) return null
        val raw = context.mamoDataStore.data.first()[Keys.ACCOUNT_IDENTIFIERS_JSON] ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            if (obj.has(normalized)) obj.getLong(normalized) else null
        }.getOrNull()
    }

    val customCategories: Flow<List<String>> = context.mamoDataStore.data.map { prefs ->
        val raw = prefs[Keys.CUSTOM_CATEGORIES_JSON] ?: "[]"
        runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty() && !contains(v)) add(v)
                }
            }
        }.getOrElse { emptyList() }
    }

    suspend fun addCustomCategory(categoryName: String) {
        val clean = categoryName.trim()
        if (clean.isEmpty()) return
        context.mamoDataStore.edit { prefs ->
            val current = runCatching {
                val arr = org.json.JSONArray(prefs[Keys.CUSTOM_CATEGORIES_JSON] ?: "[]")
                mutableListOf<String>().apply {
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i).trim()
                        if (v.isNotEmpty()) add(v)
                    }
                }
            }.getOrElse { mutableListOf() }
            if (current.none { it.equals(clean, ignoreCase = true) } &&
                StoreCategoryCatalog.DEFAULT_CATEGORIES.none { it.equals(clean, ignoreCase = true) }
            ) {
                current.add(clean)
            }
            val arr = org.json.JSONArray().apply { current.forEach { put(it) } }
            prefs[Keys.CUSTOM_CATEGORIES_JSON] = arr.toString()
        }
    }

    suspend fun removeCustomCategory(categoryName: String) {
        val clean = categoryName.trim()
        context.mamoDataStore.edit { prefs ->
            val current = runCatching {
                val arr = org.json.JSONArray(prefs[Keys.CUSTOM_CATEGORIES_JSON] ?: "[]")
                mutableListOf<String>().apply {
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i).trim()
                        if (v.isNotEmpty() && !v.equals(clean, ignoreCase = true)) add(v)
                    }
                }
            }.getOrElse { mutableListOf() }
            val arr = org.json.JSONArray().apply { current.forEach { put(it) } }
            prefs[Keys.CUSTOM_CATEGORIES_JSON] = arr.toString()
        }
    }

    val splashWelcomeAudioUri: Flow<String?> = context.mamoDataStore.data.map { prefs ->
        prefs[Keys.SPLASH_WELCOME_AUDIO_URI]?.takeIf { it.isNotBlank() }
    }

    suspend fun setSplashWelcomeAudioUri(uriOrPath: String?) {
        context.mamoDataStore.edit { prefs ->
            val clean = uriOrPath?.trim().orEmpty()
            if (clean.isEmpty()) {
                prefs.remove(Keys.SPLASH_WELCOME_AUDIO_URI)
            } else {
                prefs[Keys.SPLASH_WELCOME_AUDIO_URI] = clean
            }
        }
    }

    val splashAudioMuted: Flow<Boolean> = context.mamoDataStore.data.map { prefs ->
        prefs[Keys.SPLASH_AUDIO_MUTED] ?: false
    }

    suspend fun setSplashAudioMuted(muted: Boolean) {
        context.mamoDataStore.edit { prefs ->
            prefs[Keys.SPLASH_AUDIO_MUTED] = muted
        }
    }

    private object VoiceKeys {
        val TTS_ENABLED = booleanPreferencesKey("voice_tts_enabled")
        val AUTO_SPEAK = booleanPreferencesKey("voice_auto_speak")
        val TTS_RATE_PCT = intPreferencesKey("voice_tts_rate_pct")
        val QUALITY_PRESET = stringPreferencesKey("voice_quality_preset")
        val IDLE_UNLOAD_SEC = intPreferencesKey("voice_idle_unload_sec")
        val SAVE_AUDIO_CONSENT = booleanPreferencesKey("voice_save_audio_consent")
        val ACTIVE_STT_ID = stringPreferencesKey("voice_active_stt_id")
        val ACTIVE_LLM_ID = stringPreferencesKey("voice_active_llm_id")
        val MIC_X_PCT = intPreferencesKey("voice_mic_x_pct")
        val MIC_Y_PCT = intPreferencesKey("voice_mic_y_pct")
        val CUSTOM_MODELS_JSON = stringPreferencesKey("voice_custom_models_json")
    }

    val voiceSettingsState: Flow<com.example.voice.VoiceSettingsState> = context.mamoDataStore.data.map { prefs ->
        com.example.voice.VoiceSettingsState(
            ttsEnabled = prefs[VoiceKeys.TTS_ENABLED] ?: true,
            autoSpeakResponses = prefs[VoiceKeys.AUTO_SPEAK] ?: true,
            ttsSpeechRate = ((prefs[VoiceKeys.TTS_RATE_PCT] ?: 100).coerceIn(60, 150)) / 100f,
            qualityPreset = com.example.voice.VoiceQualityPreset.fromId(prefs[VoiceKeys.QUALITY_PRESET]),
            idleUnloadSeconds = (prefs[VoiceKeys.IDLE_UNLOAD_SEC] ?: 180).coerceIn(30, 1800),
            saveAudioConsent = prefs[VoiceKeys.SAVE_AUDIO_CONSENT] ?: false,
            activeSttModelId = prefs[VoiceKeys.ACTIVE_STT_ID] ?: "whisper-tiny-q5",
            activeLlmModelId = prefs[VoiceKeys.ACTIVE_LLM_ID] ?: "qwen2.5-0.5b-q4",
            floatingMicXFraction = ((prefs[VoiceKeys.MIC_X_PCT] ?: 86).coerceIn(5, 92)) / 100f,
            floatingMicYFraction = ((prefs[VoiceKeys.MIC_Y_PCT] ?: 74).coerceIn(10, 88)) / 100f,
            customModelPathsJson = prefs[VoiceKeys.CUSTOM_MODELS_JSON] ?: "[]"
        )
    }

    suspend fun updateVoiceSettings(transform: (com.example.voice.VoiceSettingsState) -> com.example.voice.VoiceSettingsState) {
        context.mamoDataStore.edit { prefs ->
            val current = com.example.voice.VoiceSettingsState(
                ttsEnabled = prefs[VoiceKeys.TTS_ENABLED] ?: true,
                autoSpeakResponses = prefs[VoiceKeys.AUTO_SPEAK] ?: true,
                ttsSpeechRate = ((prefs[VoiceKeys.TTS_RATE_PCT] ?: 100).coerceIn(60, 150)) / 100f,
                qualityPreset = com.example.voice.VoiceQualityPreset.fromId(prefs[VoiceKeys.QUALITY_PRESET]),
                idleUnloadSeconds = (prefs[VoiceKeys.IDLE_UNLOAD_SEC] ?: 180).coerceIn(30, 1800),
                saveAudioConsent = prefs[VoiceKeys.SAVE_AUDIO_CONSENT] ?: false,
                activeSttModelId = prefs[VoiceKeys.ACTIVE_STT_ID] ?: "whisper-tiny-q5",
                activeLlmModelId = prefs[VoiceKeys.ACTIVE_LLM_ID] ?: "qwen2.5-0.5b-q4",
                floatingMicXFraction = ((prefs[VoiceKeys.MIC_X_PCT] ?: 86).coerceIn(5, 92)) / 100f,
                floatingMicYFraction = ((prefs[VoiceKeys.MIC_Y_PCT] ?: 74).coerceIn(10, 88)) / 100f,
                customModelPathsJson = prefs[VoiceKeys.CUSTOM_MODELS_JSON] ?: "[]"
            )
            val next = transform(current)
            prefs[VoiceKeys.TTS_ENABLED] = next.ttsEnabled
            prefs[VoiceKeys.AUTO_SPEAK] = next.autoSpeakResponses
            prefs[VoiceKeys.TTS_RATE_PCT] = (next.ttsSpeechRate * 100f).toInt().coerceIn(60, 150)
            prefs[VoiceKeys.QUALITY_PRESET] = next.qualityPreset.id
            prefs[VoiceKeys.IDLE_UNLOAD_SEC] = next.idleUnloadSeconds.coerceIn(30, 1800)
            prefs[VoiceKeys.SAVE_AUDIO_CONSENT] = next.saveAudioConsent
            prefs[VoiceKeys.ACTIVE_STT_ID] = next.activeSttModelId
            prefs[VoiceKeys.ACTIVE_LLM_ID] = next.activeLlmModelId
            prefs[VoiceKeys.MIC_X_PCT] = (next.floatingMicXFraction * 100f).toInt().coerceIn(5, 92)
            prefs[VoiceKeys.MIC_Y_PCT] = (next.floatingMicYFraction * 100f).toInt().coerceIn(10, 88)
            prefs[VoiceKeys.CUSTOM_MODELS_JSON] = next.customModelPathsJson
        }
    }
}
