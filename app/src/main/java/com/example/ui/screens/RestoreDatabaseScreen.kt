package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.StaffRole
import com.example.security.VerifiedStoreAccess
import com.example.ui.MamoMainUiState
import com.example.ui.MamoViewModel
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalMamoColors
import com.example.utils.ArabicFormatters
import java.util.Locale

@Composable
fun RestoreDatabaseScreen(
    state: MamoMainUiState,
    viewModel: MamoViewModel,
    verifiedAccess: VerifiedStoreAccess,
    onBackToSettings: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val mamoColors = LocalMamoColors.current
    val isOwner = state.activeStaff?.role == StaffRole.OWNER ||
        state.activeStaff?.canManageSettings == true ||
        verifiedAccess.isVerifiedOwner

    if (!isOwner) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = Icons.Default.AdminPanelSettings,
                    contentDescription = null,
                    tint = mamoColors.loss,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("استعادة قاعدة البيانات متاحة للمالك فقط", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "لا يُسمح إلا لصاحب المتجر (Owner) بفحص أو استعادة ملفات قاعدة البيانات المحلية.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val backupPrefs by viewModel.backupAndCloudPrefs.collectAsStateWithLifecycle()
    val safBackups by viewModel.safBackupsList.collectAsStateWithLifecycle()
    val inspected by viewModel.inspectedRestoreDb.collectAsStateWithLifecycle()
    val isSafBusy by viewModel.isSafBusy.collectAsStateWithLifecycle()
    val isDbBusy by viewModel.isDbBusy.collectAsStateWithLifecycle()
    val healthResult by viewModel.sqliteHealthResult.collectAsStateWithLifecycle()

    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var pendingRestoreName by remember { mutableStateOf("") }
    var pendingDeleteUri by remember { mutableStateOf<String?>(null) }
    var pendingDeleteName by remember { mutableStateOf("") }

    LaunchedEffect(backupPrefs.safBackupTreeUri) {
        viewModel.refreshSafBackupsList(context)
        viewModel.runFullSqliteHealthCheck(context)
    }

    val dbFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectRestoreDatabaseFile(context, uri)
        }
    }

    val legacyJsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importJsonFromUri(context, uri, passphrase = null)
        }
    }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onSafFolderPicked(context, uri)
        }
    }

    val dateFmt = state.settings.dateFormatPattern

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("restore_database_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = null,
                        tint = mamoColors.gold,
                        modifier = Modifier.size(30.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "استعادة قاعدة البيانات المحلية (SQLite .db)",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "فحص ملف .db والتحقق من سلامة الجداول (PRAGMA integrity_check) قبل الاستبدال مع أخذ نسخة طوارئ تلقائية قبل الاستعادة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isSafBusy || isDbBusy) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { dbFilePickerLauncher.launch(arrayOf("application/octet-stream", "*/*")) },
                        enabled = !isSafBusy && !isDbBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("restore_pick_db_file_btn")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("اختيار ملف .db", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            legacyJsonImportLauncher.launch(arrayOf("application/json", "application/gzip", "*/*"))
                        },
                        enabled = !isSafBusy && !isDbBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("restore_pick_legacy_btn")
                    ) {
                        Text("استيراد (.json/.gz)", maxLines = 1)
                    }
                }
                if (onBackToSettings != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onBackToSettings) {
                        Text("العودة إلى الإعدادات")
                    }
                }
            }
        }

        // Pre-Restore Inspection & Validation Result Card
        inspected?.let { info ->
            item {
                val ready = info.isReadyToRestore
                GlassCard(
                    highlightGold = ready,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restore_inspection_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (ready) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (ready) mamoColors.profit else mamoColors.loss,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "معاينة وفحص الملف: ${info.fileName}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${formatRestoreSize(info.sizeBytes)} • إصدار المخطط v${info.schemaVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (ready) mamoColors.profitContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        border = BorderStroke(
                            1.dp,
                            if (ready) mamoColors.profit.copy(alpha = 0.5f) else mamoColors.loss.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "• ترويسة SQLite 3: ${if (info.isValidSqliteHeader) "صحيحة" else "غير صالحة"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "• فحص السلامة PRAGMA integrity_check: ${if (info.integrityOk) "سليم (${info.integrityDetail})" else "فشل (${info.integrityDetail})"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "• توافق الجداول والمخطط: ${if (info.isCompatibleSchema) "متوافق بالكامل" else "جداول ناقصة: ${info.missingTables.joinToString(", ")}"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (!info.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = "تنبيه: ${info.errorMessage}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = mamoColors.loss,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (ready) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "محتوى النسخة الاحتياطية (${info.totalKeyRecords} سجل رئيسي):",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "الأصناف: ${info.productsCount} • الفواتير: ${info.invoicesCount} (بيع ${info.salesCount} / شراء ${info.purchasesCount})",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "العملاء والموردون: ${info.partiesCount} • الموظفون: ${info.staffCount}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    pendingRestoreUri = Uri.parse(info.sourceUri)
                                    pendingRestoreName = info.fileName
                                },
                                enabled = !isSafBusy && !isDbBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("restore_confirm_open_dialog_btn")
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تأكيد استعادة هذه النسخة")
                            }
                            OutlinedButton(
                                onClick = { viewModel.clearInspectedRestoreDatabase() },
                                enabled = !isSafBusy && !isDbBusy
                            ) {
                                Text("إلغاء")
                            }
                        }
                    }
                }
            }
        }

        // SAF Folder Backups List
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "النسخ المحفوظة في مجلد SAF (${safBackups.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (backupPrefs.safBackupTreeUri.isNullOrBlank()) {
                                "لم يتم اختيار مجلد نسخ احتياطي بعد — اختر مجلداً لعرض النسخ."
                            } else {
                                "المجلد: ${backupPrefs.safBackupFolderLabel}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!backupPrefs.safBackupTreeUri.isNullOrBlank()) {
                        IconButton(onClick = { viewModel.refreshSafBackupsList(context) }) {
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث قائمة النسخ")
                        }
                    }
                }
                if (backupPrefs.safBackupTreeUri.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { safFolderLauncher.launch(null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("اختيار مجلد النسخ الاحتياطي (SAF)")
                    }
                }
            }
        }

        if (safBackups.isEmpty() && !backupPrefs.safBackupTreeUri.isNullOrBlank()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "لا توجد ملفات .db في المجلد المختار حالياً.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(safBackups, key = { it.uriString }) { entry ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storage,
                                contentDescription = null,
                                tint = mamoColors.gold,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${formatRestoreSize(entry.sizeBytes)} • ${ArabicFormatters.formatDateTime(entry.lastModifiedMs, dateFmt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                pendingDeleteUri = entry.uriString
                                pendingDeleteName = entry.name
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "حذف ${entry.name}",
                                tint = mamoColors.loss
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.inspectRestoreDatabaseFile(context, Uri.parse(entry.uriString)) },
                        enabled = !isSafBusy && !isDbBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("فحص ومعاينة قبل الاستعادة")
                    }
                }
            }
        }

        // Current Live SQLite Health Banner
        healthResult?.let { h ->
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (h.integrityOk && h.foreignKeyViolations == 0) Icons.Default.HealthAndSafety else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (h.integrityOk && h.foreignKeyViolations == 0) mamoColors.profit else mamoColors.warning
                        )
                        Text("حالة قاعدة SQLite الحالية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "integrity_check: ${h.integrityMessages.joinToString()} • أخطاء العلاقات الأجنبية: ${h.foreignKeyViolations}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "الحجم: ${formatRestoreSize(h.dbBytes)} (WAL: ${formatRestoreSize(h.walBytes)}) • السجلات: ${h.totalRecords} • الإصدار v${h.schemaVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            title = { Text("تأكيد استبدال قاعدة البيانات", color = mamoColors.warning) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "سيتم استبدال قاعدة البيانات الحالية بالملف:\n$pendingRestoreName",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "قبل الاستبدال سيتم أخذ نسخة طوارئ تلقائية للقاعدة الحالية. وفي حال فشل التحقق بعد الفتح سيتم التراجع تلقائياً إلى نسخة الطوارئ.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = uri
                        pendingRestoreUri = null
                        viewModel.executeSafeDatabaseRestore(context, target)
                    },
                    modifier = Modifier.testTag("restore_dialog_confirm_btn")
                ) {
                    Text("استعادة الآن")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreUri = null }) {
                    Text("إلغاء")
                }
            }
        )
    }

    pendingDeleteUri?.let { uriStr ->
        AlertDialog(
            onDismissRequest = { pendingDeleteUri = null },
            title = { Text("حذف ملف النسخة الاحتياطية", color = mamoColors.loss) },
            text = { Text("هل تريد حذف ملف النسخة الاحتياطية ($pendingDeleteName) نهائياً من المجلد؟") },
            confirmButton = {
                Button(
                    onClick = {
                        val target = uriStr
                        pendingDeleteUri = null
                        viewModel.deleteSafBackupFile(context, target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = mamoColors.loss)
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteUri = null }) { Text("إلغاء") }
            }
        )
    }
}

private fun formatRestoreSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes بايت"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${String.format(Locale.US, "%.1f", kb)} KB"
    val mb = kb / 1024.0
    return "${String.format(Locale.US, "%.2f", mb)} MB"
}
