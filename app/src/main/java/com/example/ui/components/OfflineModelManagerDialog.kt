package com.example.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMamoColors
import com.example.voice.InstalledOfflineModel
import com.example.voice.OfflineAiModelType
import com.example.voice.OfflineModelCatalog
import com.example.voice.OfflineModelSpec
import com.example.voice.VoiceAssistantUiState
import com.example.voice.VoiceQualityPreset
import com.example.voice.VoiceSettingsState

@Composable
fun OfflineModelManagerDialog(
    voiceState: VoiceAssistantUiState,
    onDismiss: () -> Unit,
    onDownloadModel: (OfflineModelSpec) -> Unit,
    onCancelDownload: () -> Unit,
    onImportLocalModel: (Uri, String, OfflineAiModelType) -> Unit,
    onSelectModel: (InstalledOfflineModel) -> Unit,
    onDeleteModel: (InstalledOfflineModel) -> Unit,
    onUnloadFromRam: () -> Unit,
    onUpdateSettings: ((VoiceSettingsState) -> VoiceSettingsState) -> Unit
) {
    val context = LocalContext.current
    val mamoColors = LocalMamoColors.current
    var pendingImportType by remember { mutableStateOf(OfflineAiModelType.STT_WHISPER) }
    var showDocsSheet by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment ?: "model"
            onImportLocalModel(uri, fileName, pendingImportType)
        }
    }

    val totalUsedMb = remember(voiceState.installedModels) {
        voiceState.installedModels.sumOf { it.sizeBytes } / (1024L * 1024L)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Memory, contentDescription = null, tint = mamoColors.gold)
                    Text("مركز النماذج المحلية والأداء", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { showDocsSheet = true }) {
                    Icon(Icons.Default.Info, contentDescription = "التوثيق والدليل التقني")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // RAM & Storage Hardware Advice
                voiceState.ramRecommendation?.let { rec ->
                    GlassCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(rec.tierLabelAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "الذاكرة المتاحة: ${rec.availableRamMb} MB • المساحة الحرة: ${rec.freeStorageMb} MB • المستخدم للنماذج: $totalUsedMb MB",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = rec.adviceAr,
                                style = MaterialTheme.typography.labelMedium,
                                color = mamoColors.profit
                            )
                        }
                    }
                }

                // Download progress banner
                voiceState.downloadProgress?.let { prog ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(prog.statusText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                IconButton(onClick = onCancelDownload, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "إلغاء التنزيل")
                                }
                            }
                            LinearProgressIndicator(progress = { prog.fraction }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }

                // Active Memory & Battery Management
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = mamoColors.gold, modifier = Modifier.size(18.dp))
                            Text("إدارة الذاكرة (RAM) والبطارية والنطق", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "محمّل حالياً في RAM: الصوت (${voiceState.loadedSttModelId ?: "مفرّغ"}) • الذكاء (${voiceState.loadedLlmModelId ?: "مفرّغ"})",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(
                            onClick = onUnloadFromRam,
                            enabled = voiceState.loadedSttModelId != null || voiceState.loadedLlmModelId != null,
                            modifier = Modifier.fillMaxWidth().testTag("unload_ram_models_btn")
                        ) {
                            Text("تفريغ النماذج من الذاكرة الآن لتوفير البطارية")
                        }

                        Text("جودة وسرعة المعالجة:", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            VoiceQualityPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = voiceState.settings.qualityPreset == preset,
                                    onClick = { onUpdateSettings { it.copy(qualityPreset = preset) } },
                                    label = { Text(preset.arabicLabel, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تفعيل الرد الصوتي العربي (TTS)", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = voiceState.settings.ttsEnabled,
                                onCheckedChange = { enabled -> onUpdateSettings { it.copy(ttsEnabled = enabled) } }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("قراءة الردود تلقائياً بالصوت", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = voiceState.settings.autoSpeakResponses,
                                onCheckedChange = { auto -> onUpdateSettings { it.copy(autoSpeakResponses = auto) } }
                            )
                        }
                        Text(
                            text = "سرعة النطق: ${String.format(java.util.Locale.US, "%.1fx", voiceState.settings.ttsSpeechRate)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Slider(
                            value = voiceState.settings.ttsSpeechRate,
                            onValueChange = { rate -> onUpdateSettings { it.copy(ttsSpeechRate = rate) } },
                            valueRange = 0.7f..1.4f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("الاحتفاظ بنسخة من التسجيل الصوتي", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "الافتراضي معطّل (تُحذف المقاطع المؤقتة فوراً لحماية الخصوصية).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = voiceState.settings.saveAudioConsent,
                                onCheckedChange = { consent -> onUpdateSettings { it.copy(saveAudioConsent = consent) } }
                            )
                        }
                    }
                }

                // Local File Import (SAF OpenDocument - Zero Storage Permissions)
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = mamoColors.gold, modifier = Modifier.size(18.dp))
                            Text("استيراد نموذج من ذاكرة الهاتف", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "إذا نسخت ملفات .bin أو .gguf مسبقاً إلى هاتفك، يمكنك استيرادها دون اتصال بالإنترنت.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    pendingImportType = OfflineAiModelType.STT_WHISPER
                                    filePickerLauncher.launch(arrayOf("*/*"))
                                },
                                modifier = Modifier.weight(1f).testTag("import_whisper_bin_btn")
                            ) {
                                Text("استيراد Whisper (.bin)", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    pendingImportType = OfflineAiModelType.LLM_GGUF
                                    filePickerLauncher.launch(arrayOf("*/*"))
                                },
                                modifier = Modifier.weight(1f).testTag("import_gguf_llm_btn")
                            ) {
                                Text("استيراد GGUF (.gguf)", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                // Curated One-Time Download Catalog
                Text("النماذج الجاهزة للتنزيل لمرة واحدة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OfflineModelCatalog.SUPPORTED_MODELS.forEach { spec ->
                    val installed = voiceState.installedModels.firstOrNull { it.specId == spec.id }
                    val isSelected = if (spec.type == OfflineAiModelType.STT_WHISPER) {
                        voiceState.settings.activeSttModelId == spec.id
                    } else {
                        voiceState.settings.activeLlmModelId == spec.id
                    }
                    val isRecommended = voiceState.ramRecommendation?.recommendedSttId == spec.id ||
                        voiceState.ramRecommendation?.recommendedLlmId == spec.id

                    GlassCard(highlightGold = isSelected, modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(spec.titleAr, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${spec.estimatedSizeMb} MB • يتطلب ${spec.minRamGb} GB RAM" +
                                            if (isRecommended) " • موصى به لجهازك" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isRecommended) mamoColors.profit else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (installed != null) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "مثبت", tint = mamoColors.profit)
                                }
                            }
                            Text(spec.subtitleAr, style = MaterialTheme.typography.bodySmall)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (installed == null) {
                                    Button(
                                        onClick = { onDownloadModel(spec) },
                                        enabled = voiceState.downloadProgress == null,
                                        modifier = Modifier.weight(1f).testTag("download_model_${spec.id}")
                                    ) {
                                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("تنزيل (${spec.estimatedSizeMb} MB)")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onSelectModel(installed) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (isSelected) "نشط حالياً" else "اعتماد هذا النموذج")
                                    }
                                    IconButton(onClick = { onDeleteModel(installed) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف النموذج", tint = mamoColors.loss)
                                    }
                                }
                            }
                        }
                    }
                }

                // Custom imported models list
                val customModels = voiceState.installedModels.filter { it.isCustomImported }
                if (customModels.isNotEmpty()) {
                    HorizontalDivider()
                    Text("النماذج المستوردة محلياً", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    customModels.forEach { custom ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(custom.titleAr, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text("${custom.sizeBytes / (1024 * 1024)} MB", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = { onSelectModel(custom) }) {
                                Text("تفعيل")
                            }
                            IconButton(onClick = { onDeleteModel(custom) }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = mamoColors.loss)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )

    if (showDocsSheet) {
        AlertDialog(
            onDismissRequest = { showDocsSheet = false },
            title = { Text("الدليل التقني والمكتبات المستخدمة", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "• التعرف الصوتي المحلي (STT): مكتبة whisper.cpp للأندرويد (dev.ffmpegkit-maintained:whisper-android) باستخدام نماذج Whisper Multilingual Int8/Q5 (.bin) بمعدل 16kHz.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• النموذج اللغوي المحلي (GGUF LLM): مكتبة llama.cpp للأندرويد (dev.ffmpegkit-maintained:llama-android) لنماذج Qwen 2.5 Instruct Q4_K_M دون أي خوادم خارجية.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• النطق العربي (TTS): محرك Android TextToSpeech المدمج بنطق عربي واضح للأرقام والعملات.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• الأمان والخصوصية: الصلاحيات محكومة ببيانات StaffUserEntity، وكل عملية كتابة/حذف تمر ببطاقة تأكيد إلزامية وتُسجل في سجل التدقيق دون أي أوامر SQL حرة.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• التحديث مستقبلاً: استبدل ملف .bin أو .gguf أو استورد أحدث نسخة عبر زر الاستيراد المحلي في هذه الشاشة.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showDocsSheet = false }) {
                    Text("حسناً")
                }
            }
        )
    }
}
