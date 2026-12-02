package com.example.ui.screens

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.rememberCoroutineScope
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.CostingMethod
import com.example.data.local.StaffRole
import com.example.data.local.StaffUserEntity
import com.example.data.repository.BackupFrequency
import com.example.security.FIXED_STORE_ID
import com.example.security.VerifiedStoreAccess
import com.example.ui.MamoMainUiState
import com.example.ui.MamoViewModel
import com.example.ui.auth.pickGoogleAccountEmailOnly
import com.example.ui.components.GlassCard
import com.example.ui.components.IntruderSecuritySettingsCard
import com.example.ui.components.PdfArchiveShowcaseCard
import com.example.ui.components.Theme3dStudioSectionCard
import com.example.ui.theme.LocalMamoColors
import com.example.utils.ArabicFormatters
import com.example.utils.GoogleDriveBackupManager
import com.example.utils.SqliteSafBackupManager
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

@Composable
fun SettingsAndSecurityScreen(
    state: MamoMainUiState,
    viewModel: MamoViewModel,
    verifiedAccess: VerifiedStoreAccess,
    googleEmail: String?,
    focusSecurityCameraNonce: Int = 0,
    onOpenUserManagement: (() -> Unit)? = null,
    onOpenDatabaseAdmin: (() -> Unit)? = null,
    onOpenRestoreDatabase: (() -> Unit)? = null,
    onOpenShaFingerprints: (() -> Unit)? = null,
    onOpenCloudQuotaStats: (() -> Unit)? = null,
    onLockStaff: () -> Unit,
    onSignOutGoogle: () -> Unit
) {
    val context = LocalContext.current
    val mamoColors = LocalMamoColors.current
    val isLocalOwner = state.activeStaff?.role == StaffRole.OWNER ||
        state.activeStaff?.canManageSettings == true ||
        verifiedAccess.isVerifiedOwner
    val canManage = isLocalOwner || verifiedAccess.canManageStoreSettings
    val isVerifiedOwner = isLocalOwner
    val canViewFinancialLedgers = isLocalOwner ||
        state.activeStaff?.canViewProfits == true ||
        verifiedAccess.canViewFinancialReports

    val backups by viewModel.backups.collectAsStateWithLifecycle()
    val syncQueue by viewModel.syncQueue.collectAsStateWithLifecycle()
    val journalEntries by viewModel.journalEntries.collectAsStateWithLifecycle()
    val accountingPeriods by viewModel.accountingPeriods.collectAsStateWithLifecycle()
    val deviceBackupStatus by viewModel.deviceBackupStatus.collectAsStateWithLifecycle()
    val accountVaults by viewModel.accountVaults.collectAsStateWithLifecycle()
    val localOnlyStorageMode by viewModel.localOnlyStorageMode.collectAsStateWithLifecycle()
    val intruderCameraEnabled by viewModel.intruderCameraEnabled.collectAsStateWithLifecycle()
    val intruderCaptures by viewModel.intruderCaptures.collectAsStateWithLifecycle()
    val backupPrefs by viewModel.backupAndCloudPrefs.collectAsStateWithLifecycle()
    val safBackupsList by viewModel.safBackupsList.collectAsStateWithLifecycle()
    val driveBackupsList by viewModel.driveBackupsList.collectAsStateWithLifecycle()
    val isDriveBusy by viewModel.isDriveBusy.collectAsStateWithLifecycle()
    val pendingDriveResolution by viewModel.pendingDriveResolution.collectAsStateWithLifecycle()
    val sqliteHealthResult by viewModel.sqliteHealthResult.collectAsStateWithLifecycle()
    val dbStorageInfo by viewModel.dbStorageInfo.collectAsStateWithLifecycle()
    val isSafBusy by viewModel.isSafBusy.collectAsStateWithLifecycle()
    val isDbBusy by viewModel.isDbBusy.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(Unit) {
        viewModel.refreshDeviceBackupStatus(context)
        viewModel.refreshIntruderCaptures(context)
        viewModel.refreshSafBackupsList(context)
        viewModel.refreshDatabaseStorageInfo(context)
    }

    var storeName by remember(state.settings) { mutableStateOf(state.settings.storeName) }
    var managerName by remember(state.settings) { mutableStateOf(state.settings.managerName) }
    var storePhone by remember(state.settings) { mutableStateOf(state.settings.storePhone) }
    var storeAddress by remember(state.settings) { mutableStateOf(state.settings.storeAddress) }
    var currencyCode by remember(state.settings) { mutableStateOf(state.settings.currencyCode) }
    var currencySymbol by remember(state.settings) { mutableStateOf(state.settings.currencySymbol) }
    var costingMethod by remember(state.settings) { mutableStateOf(state.settings.costingMethod) }
    var taxEnabled by remember(state.settings) { mutableStateOf(state.settings.taxEnabled) }
    var taxRateInput by remember(state.settings) { mutableStateOf(state.settings.taxRatePercent.toString()) }
    var staleDaysInput by remember(state.settings) { mutableStateOf(state.settings.staleDaysThreshold.toString()) }
    var printPaperSize by remember(state.settings) { mutableStateOf(state.settings.printPaperSize) }
    var printShowStamp by remember(state.settings) { mutableStateOf(state.settings.printShowStamp) }
    var printShowSignature by remember(state.settings) { mutableStateOf(state.settings.printShowSignature) }
    var footer by remember(state.settings) { mutableStateOf(state.settings.invoiceFooter) }
    var autoBackup by remember(state.settings) { mutableStateOf(state.settings.autoBackupEnabled) }
    var logoUri by remember(state.settings) { mutableStateOf(state.settings.logoUri) }

    var editingStaff by remember { mutableStateOf<StaffUserEntity?>(null) }
    var showStaffDialog by remember { mutableStateOf(false) }

    var showExportEncryptDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var exportCompressGzip by remember { mutableStateOf(true) }
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var pendingExportGzip by remember { mutableStateOf(false) }

    var showImportPassphraseDialog by remember { mutableStateOf(false) }
    var importPassphrase by remember { mutableStateOf("") }
    var pendingImportPassphrase by remember { mutableStateOf<String?>(null) }

    var showSyncQueueCard by remember { mutableStateOf(false) }
    var showJournalCard by remember { mutableStateOf(false) }
    var showPeriodsCard by remember { mutableStateOf(false) }
    var showPeriodDialog by remember { mutableStateOf(false) }
    var showDeleteLocalDbDialog by remember { mutableStateOf(false) }
    var showManualDriveEmailDialog by remember { mutableStateOf(false) }
    var selectedAuditStaffFilter by remember { mutableStateOf<String?>(null) }

    var autoSafEnabled by remember(backupPrefs.autoBackupEnabled) { mutableStateOf(backupPrefs.autoBackupEnabled) }
    var autoSafFreq by remember(backupPrefs.autoBackupFrequency) { mutableStateOf(backupPrefs.autoBackupFrequency) }
    var autoSafIntervalHours by remember(backupPrefs.autoBackupIntervalHours) { mutableIntStateOf(backupPrefs.autoBackupIntervalHours) }
    var autoSafRetention by remember(backupPrefs.autoBackupRetentionCount) { mutableIntStateOf(backupPrefs.autoBackupRetentionCount) }

    val listState = rememberLazyListState()
    LaunchedEffect(focusSecurityCameraNonce) {
        if (focusSecurityCameraNonce > 0) {
            listState.animateScrollToItem(4)
        }
    }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val token = GoogleDriveBackupManager.extractTokenFromResolutionIntent(context, result.data)
            viewModel.onDriveConsentResolutionResult(context, token)
        } else {
            viewModel.onDriveConsentResolutionResult(context, null)
        }
    }

    LaunchedEffect(pendingDriveResolution) {
        val pending = pendingDriveResolution ?: return@LaunchedEffect
        viewModel.clearPendingDriveResolution()
        driveResolutionLauncher.launch(IntentSenderRequest.Builder(pending).build())
    }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) logoUri = uri.toString()
    }

    val safFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onSafFolderPicked(context, uri)
        }
    }

    val safDriveCreateDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            viewModel.exportConsistentSnapshotToSafFile(context, uri)
        }
    }

    val importLocalDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectRestoreDatabaseFile(context, uri)
            onOpenRestoreDatabase?.invoke()
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            viewModel.exportJsonToUri(
                context = context,
                uri = uri,
                passphrase = pendingExportPassphrase,
                compressGzip = pendingExportGzip
            )
            pendingExportPassphrase = null
            pendingExportGzip = false
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importJsonFromUri(context, uri, passphrase = pendingImportPassphrase)
            pendingImportPassphrase = null
        }
    }

    val auditEmployeeOptions = remember(state.staffUsers, state.auditLogs) {
        (state.staffUsers.map { it.name } + state.auditLogs.map { it.staffName })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }
    val filteredAuditLogs = remember(state.auditLogs, selectedAuditStaffFilter) {
        if (selectedAuditStaffFilter == null) state.auditLogs
        else state.auditLogs.filter { it.staffName.equals(selectedAuditStaffFilter, ignoreCase = true) }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Theme & Session Controls
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("المظهر والجلسة", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DarkMode, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("الوضع الليلي (كحلي وذهبي)")
                    }
                    Switch(
                        checked = state.isDarkTheme,
                        onCheckedChange = { viewModel.toggleDarkTheme() },
                        modifier = Modifier.testTag("theme_switch")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                val activeName = state.activeStaff?.name
                    ?: verifiedAccess.firebaseDisplayName.ifBlank { "المستخدم النشط" }
                val roleLabel = if (state.activeStaff != null) {
                    ArabicFormatters.staffRoleLabel(state.activeStaff.role)
                } else {
                    verifiedAccess.role?.arabicLabel ?: "مستخدم"
                }
                Text(
                    text = "الحساب النشط (SQLite): $activeName — $roleLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "المتجر: $FIXED_STORE_ID • وضع قاعدة البيانات: SQLite محلي 100%",
                    style = MaterialTheme.typography.bodySmall,
                    color = mamoColors.profit
                )
                val cloudMail = verifiedAccess.firebaseEmail.ifBlank { googleEmail.orEmpty() }
                if (cloudMail.isNotBlank()) {
                    Text("حساب Google الاختياري: $cloudMail", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = mamoColors.gold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("فتح التطبيق ببصمة الجهاز", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("عند القفل أو الدخول السريع", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = backupPrefs.biometricUnlockEnabled,
                        onCheckedChange = { viewModel.setBiometricUnlockEnabled(it) },
                        modifier = Modifier.testTag("settings_biometric_switch")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onLockStaff,
                        modifier = Modifier.weight(1f).testTag("settings_lock_app_btn")
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("قفل التطبيق", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.switchAccountSignOut() },
                        modifier = Modifier.weight(1f).testTag("settings_switch_account_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تبديل الحساب", maxLines = 1)
                    }
                }
                if (!googleEmail.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onSignOutGoogle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("فصل / خروج حساب Google")
                    }
                }
                if (isLocalOwner && onOpenUserManagement != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onOpenUserManagement,
                        modifier = Modifier.fillMaxWidth().testTag("settings_open_user_mgmt_btn")
                    ) {
                        Icon(Icons.Default.ManageAccounts, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("إدارة الموظفين وصلاحيات المتجر (Owner)")
                    }
                }
                if (isLocalOwner && onOpenDatabaseAdmin != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onOpenDatabaseAdmin,
                        modifier = Modifier.fillMaxWidth().testTag("settings_open_db_admin_btn")
                    ) {
                        Icon(Icons.Default.Storage, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("لوحة إدارة قاعدة البيانات SQLite (Owner)")
                    }
                }
                if (isLocalOwner && onOpenRestoreDatabase != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenRestoreDatabase,
                        modifier = Modifier.fillMaxWidth().testTag("settings_open_restore_db_btn")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("شاشة استعادة قاعدة البيانات (.db)")
                    }
                }
                if (verifiedAccess.canViewShaDiagnostics && onOpenShaFingerprints != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenShaFingerprints,
                        modifier = Modifier.fillMaxWidth().testTag("settings_firebase_sha_btn")
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("شاشة بصمات SHA-1 / SHA-256 (Owner فقط)")
                    }
                }
                if (onOpenCloudQuotaStats != null && backupPrefs.firebaseCloudEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenCloudQuotaStats,
                        modifier = Modifier.fillMaxWidth().testTag("settings_open_cloud_quota_btn")
                    ) {
                        Icon(Icons.Default.QueryStats, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("إحصائيات قراءة وكتابة Firestore (Spark)")
                    }
                }
            }
        }

        // 1) Local SAF Backup Settings Dashboard ("إعداد النسخ الاحتياطي المحلي SQLite")
        item {
            GlassCard(highlightGold = true, modifier = Modifier.fillMaxWidth().testTag("settings_saf_backup_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Storage, contentDescription = null, tint = mamoColors.gold, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("إعداد النسخ الاحتياطي المحلي (SQLite + SAF)", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "المصدر الأساسي: mamo_accounting.db (WAL + ForeignKeys ON)",
                                style = MaterialTheme.typography.labelSmall,
                                color = mamoColors.profit
                            )
                        }
                    }
                    if (isSafBusy || isDbBusy) {
                        LinearProgressIndicator(modifier = Modifier.width(56.dp))
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                // Live SQLite status summary box
                val totalRecs = sqliteHealthResult?.totalRecords ?: (
                    state.products.size + state.invoices.size + state.parties.size + state.staffUsers.size
                )
                val dbBytes = dbStorageInfo?.totalBytes ?: sqliteHealthResult?.dbBytes ?: 0L
                val lastBakLabel = if (backupPrefs.lastLocalSafBackupAtMs > 0L) {
                    ArabicFormatters.formatDateTime(backupPrefs.lastLocalSafBackupAtMs, state.settings.dateFormatPattern)
                } else "لم يُنشأ بعد"

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "حالة القاعدة: ${if (sqliteHealthResult?.integrityOk != false) "سليمة ونشطة" else "تحتاج فحص"} • السجلات: $totalRecs • الحجم: ${formatSettingsBytes(dbBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (dbStorageInfo != null) {
                            Text(
                                text = "db: ${formatSettingsBytes(dbStorageInfo!!.dbFileBytes)} | WAL: ${formatSettingsBytes(dbStorageInfo!!.walFileBytes)} | SHM: ${formatSettingsBytes(dbStorageInfo!!.shmFileBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "مجلد SAF المختار: ${backupPrefs.safBackupFolderLabel.ifBlank { "غير محدد بعد (اضغط لاختيار مجلد)" }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "آخر نسخة محلية: $lastBakLabel (${backupPrefs.lastLocalSafBackupFile ?: "-"}) • النسخ المحفوظة: ${safBackupsList.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        backupPrefs.lastLocalSafBackupError?.let { err ->
                            Text("آخر خطأ نسخ: $err", style = MaterialTheme.typography.labelSmall, color = mamoColors.loss)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { safFolderPickerLauncher.launch(null) },
                        enabled = canManage && !isSafBusy,
                        modifier = Modifier.weight(1f).testTag("saf_pick_folder_btn")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("اختيار مجلد SAF", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.testSafFolderPermissions(context) },
                        enabled = !backupPrefs.safBackupTreeUri.isNullOrBlank() && !isSafBusy,
                        modifier = Modifier.weight(1f).testTag("saf_test_perm_btn")
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("اختبار الصلاحية", maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.createManualSafSqliteBackup(context) },
                        enabled = !backupPrefs.safBackupTreeUri.isNullOrBlank() && !isSafBusy,
                        modifier = Modifier.weight(1f).testTag("saf_backup_now_btn")
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("نسخ .db الآن", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onOpenRestoreDatabase?.invoke() },
                        enabled = isLocalOwner && !isSafBusy && onOpenRestoreDatabase != null,
                        modifier = Modifier.weight(1f).testTag("saf_open_restore_btn")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("استعادة نسخة", maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.runFullSqliteHealthCheck(context) },
                        enabled = !isDbBusy,
                        modifier = Modifier.weight(1f).testTag("saf_health_check_btn")
                    ) {
                        Icon(Icons.Default.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("فحص SQLite الشامل", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { importLocalDbLauncher.launch(arrayOf("application/octet-stream", "*/*")) },
                        enabled = isLocalOwner && !isSafBusy,
                        modifier = Modifier.weight(1f).testTag("saf_import_db_btn")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("استيراد قاعدة محلية", maxLines = 1)
                    }
                }

                // Auto-backup schedule & retention controls
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("جدولة النسخ التلقائي + النسخ عند الخروج", fontWeight = FontWeight.SemiBold)
                        Text("يعمل بالخلفية عبر WorkManager ويحتفظ بآخر $autoSafRetention نسخ .db", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = autoSafEnabled,
                        onCheckedChange = { if (canManage) autoSafEnabled = it }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BackupFrequency.entries) { freq ->
                        FilterChip(
                            selected = autoSafFreq == freq,
                            onClick = { if (canManage) autoSafFreq = freq },
                            label = { Text(freq.arabicLabel) }
                        )
                    }
                }
                if (autoSafFreq == BackupFrequency.CUSTOM_HOURS) {
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(4, 6, 12, 24, 48)) { hrs ->
                            FilterChip(
                                selected = autoSafIntervalHours == hrs,
                                onClick = { if (canManage) autoSafIntervalHours = hrs },
                                label = { Text("كل $hrs ساعة") }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("عدد النسخ المحتفظ بها:", style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (canManage && autoSafRetention > 3) autoSafRetention-- },
                            enabled = canManage && autoSafRetention > 3
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "تقليل")
                        }
                        Text("$autoSafRetention", fontWeight = FontWeight.Bold)
                        IconButton(
                            onClick = { if (canManage && autoSafRetention < 50) autoSafRetention++ },
                            enabled = canManage && autoSafRetention < 50
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "زيادة")
                        }
                    }
                }
                if (canManage) {
                    Button(
                        onClick = {
                            viewModel.updateAutoBackupConfiguration(
                                context = context,
                                enabled = autoSafEnabled,
                                frequency = autoSafFreq,
                                intervalHours = autoSafIntervalHours,
                                retentionCount = autoSafRetention
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("saf_save_schedule_btn")
                    ) {
                        Text("حفظ وتطبيق جدولة النسخ التلقائي")
                    }
                }

                // Saved .db Backups Quick List
                if (safBackupsList.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("ملفات النسخ الاحتياطي المحفوظة (.db): ${safBackupsList.size}", style = MaterialTheme.typography.labelLarge)
                    safBackupsList.take(5).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${formatSettingsBytes(entry.sizeBytes)} • ${ArabicFormatters.formatDateTime(entry.lastModifiedMs, state.settings.dateFormatPattern)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = {
                                    viewModel.inspectRestoreDatabaseFile(context, Uri.parse(entry.uriString))
                                    onOpenRestoreDatabase?.invoke()
                                }
                            ) { Text("استعادة") }
                            if (isLocalOwner) {
                                IconButton(onClick = { viewModel.deleteSafBackupFile(context, entry.uriString) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف ${entry.name}", tint = mamoColors.loss)
                                }
                            }
                        }
                    }
                }

                if (isLocalOwner) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showDeleteLocalDbDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = mamoColors.loss),
                        modifier = Modifier.fillMaxWidth().testTag("settings_delete_local_db_btn")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("حذف قواعد البيانات المحلية في المتجر (تصفير مع PIN)")
                    }
                }
            }
        }

        // 1B) Google Drive Backup Card ("النسخ الاحتياطي عبر Google Drive — اختيار البريد من الإعدادات")
        item {
            GlassCard(
                highlightGold = true,
                modifier = Modifier.fillMaxWidth().testTag("settings_gdrive_backup_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.AddToDrive,
                            contentDescription = null,
                            tint = mamoColors.gold,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "النسخ الاحتياطي عبر Google Drive",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "ارفع نسخ SQLite (.db) إلى مجلد MAMO_Accounting_Backups على بريد Google الذي تختاره هنا فقط",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (isDriveBusy) {
                        LinearProgressIndicator(modifier = Modifier.width(56.dp))
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                val linkedDriveEmail = backupPrefs.googleDriveBackupEmail
                val lastDriveBakLabel = if (backupPrefs.lastGoogleDriveBackupAtMs > 0L) {
                    ArabicFormatters.formatDateTime(backupPrefs.lastGoogleDriveBackupAtMs, state.settings.dateFormatPattern)
                } else "لم يُرفع بعد"

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (linkedDriveEmail.isNullOrBlank()) {
                                "البريد المرتبط بالنسخ الاحتياطي: غير محدد بعد"
                            } else {
                                "البريد المرتبط بالنسخ الاحتياطي: $linkedDriveEmail"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = if (linkedDriveEmail.isNullOrBlank()) mamoColors.warning else mamoColors.profit
                        )
                        Text(
                            text = "آخر نسخة على Drive: $lastDriveBakLabel (${backupPrefs.lastGoogleDriveBackupFile ?: "-"})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "ملاحظة: اختيار بريد للنسخ الاحتياطي اختياري ولا يؤثر على تسجيل دخول الموظفين بالاسم وكلمة السر.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        backupPrefs.lastGoogleDriveBackupError?.let { err ->
                            Text("تنبيه Google Drive: $err", style = MaterialTheme.typography.labelSmall, color = mamoColors.loss)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            pickGoogleAccountEmailOnly(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onEmailSelected = { picked ->
                                    viewModel.setGoogleDriveBackupEmail(picked)
                                },
                                onError = { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    showManualDriveEmailDialog = true
                                },
                                onCancelled = {
                                    Toast.makeText(context, "تم إلغاء اختيار الحساب", Toast.LENGTH_SHORT).show()
                                }
                            )
                        },
                        enabled = !isDriveBusy,
                        modifier = Modifier.weight(1f).testTag("gdrive_pick_email_btn")
                    ) {
                        Icon(Icons.Default.AlternateEmail, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (linkedDriveEmail.isNullOrBlank()) "اختيار بريد Google" else "تغيير البريد",
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = { showManualDriveEmailDialog = true },
                        enabled = !isDriveBusy,
                        modifier = Modifier.testTag("gdrive_manual_email_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "إدخال البريد يدوياً", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("كتابة إيميل", maxLines = 1)
                    }
                }

                if (!linkedDriveEmail.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.uploadBackupToGoogleDrive(context) },
                            enabled = !isDriveBusy && !isSafBusy,
                            modifier = Modifier.weight(1f).testTag("gdrive_upload_now_btn")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("رفع نسخة إلى Drive الآن", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { viewModel.refreshGoogleDriveBackupsList(context) },
                            enabled = !isDriveBusy,
                            modifier = Modifier.testTag("gdrive_refresh_list_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث قائمة نسخ Drive", modifier = Modifier.size(18.dp))
                        }
                        OutlinedButton(
                            onClick = { viewModel.setGoogleDriveBackupEmail(null) },
                            enabled = !isDriveBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = mamoColors.loss),
                            modifier = Modifier.testTag("gdrive_unlink_email_btn")
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = "فصل بريد Google Drive", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        safDriveCreateDocLauncher.launch(SqliteSafBackupManager.buildBackupFileName())
                    },
                    enabled = !isSafBusy && !isDriveBusy,
                    modifier = Modifier.fillMaxWidth().testTag("gdrive_saf_export_btn")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("حفظ نسخة .db في Google Drive عبر منتقي الملفات (SAF)")
                }

                if (driveBackupsList.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("نسخ Google Drive المحفوظة (${driveBackupsList.size}):", style = MaterialTheme.typography.labelLarge)
                    driveBackupsList.take(8).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${formatSettingsBytes(entry.sizeBytes)} • ${ArabicFormatters.formatDateTime(entry.modifiedAtMs, state.settings.dateFormatPattern)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isLocalOwner) {
                                TextButton(
                                    onClick = {
                                        viewModel.restoreFromGoogleDriveBackup(context, entry) {
                                            onOpenRestoreDatabase?.invoke()
                                        }
                                    },
                                    enabled = !isDriveBusy
                                ) { Text("استعادة") }
                                IconButton(
                                    onClick = { viewModel.deleteGoogleDriveBackup(context, entry) },
                                    enabled = !isDriveBusy
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف ${entry.name}", tint = mamoColors.loss)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2) Optional Cloud Connection Management Card ("إدارة الاتصال السحابي Firebase")
        item {
            GlassCard(modifier = Modifier.fillMaxWidth().testTag("settings_cloud_connection_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (backupPrefs.firebaseCloudEnabled) Icons.Default.CloudDone else Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = if (backupPrefs.firebaseCloudEnabled) mamoColors.profit else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("إدارة الاتصال السحابي (Firebase اختياري)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (backupPrefs.firebaseCloudEnabled) {
                                    "الحالة: مفعّل (المتجر يعمل من SQLite أولاً مع مزامنة اختيارية)"
                                } else {
                                    "الحالة: موقوف — التطبيق يعمل محلياً 100% على SQLite دون إنترنت"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (backupPrefs.firebaseCloudEnabled) mamoColors.profit else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val syncTimeText = if (backupPrefs.lastCloudSyncAtMs > 0L) {
                    ArabicFormatters.formatDateTime(backupPrefs.lastCloudSyncAtMs, state.settings.dateFormatPattern)
                } else "لا توجد مزامنة مسجلة"
                Text("آخر مزامنة سحابية: $syncTimeText", style = MaterialTheme.typography.bodySmall)
                backupPrefs.lastCloudError?.let { cloudErr ->
                    Text("آخر خطأ سحابي: $cloudErr", style = MaterialTheme.typography.labelSmall, color = mamoColors.loss)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.enableFirebaseCloud() },
                        enabled = !backupPrefs.firebaseCloudEnabled && isLocalOwner,
                        modifier = Modifier.weight(1f).testTag("cloud_enable_btn")
                    ) {
                        Text("تفعيل Firebase", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.disableFirebaseCloud() },
                        enabled = backupPrefs.firebaseCloudEnabled && isLocalOwner,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = mamoColors.loss),
                        modifier = Modifier.weight(1f).testTag("cloud_disable_btn")
                    ) {
                        Text("إيقاف Firebase", maxLines = 1)
                    }
                }
                if (backupPrefs.firebaseCloudEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.runNonDestructiveCloudToSqliteMigration(context) },
                        enabled = isLocalOwner && !isDbBusy,
                        modifier = Modifier.fillMaxWidth().testTag("cloud_migrate_to_sqlite_btn")
                    ) {
                        Icon(Icons.Default.CloudSync, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("دمج آمن لمرة واحدة (Firebase ← SQLite) دون مسح")
                    }
                }
            }
        }

        // 3D Multi-Theme Studio Showcase
        item {
            Theme3dStudioSectionCard(
                currentTheme = state.themeStyle,
                onSelectTheme = { viewModel.selectThemeStyle(it) }
            )
        }

        // Splash Welcome Music & Real Human Commercial Voice Greeting Card
        item {
            val splashAudioUri by viewModel.splashWelcomeAudioUri.collectAsStateWithLifecycle()
            val splashAudioMuted by viewModel.splashAudioMuted.collectAsStateWithLifecycle()
            val previewScope = rememberCoroutineScope()
            val previewPlayer = remember(previewScope) { com.example.utils.SplashAudioPlayer(previewScope) }
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose { previewPlayer.stopAll() }
            }
            val audioPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.importSplashWelcomeAudio(context, uri)
                }
            }
            GlassCard(
                highlightGold = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_splash_audio_card")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = mamoColors.gold,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "موسيقى الترحيب والصوت الإعلاني لشاشة البداية",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (splashAudioUri != null) {
                                "مفعّل: مقطع إعلاني بشري محفوظ داخل التطبيق + موسيقى البداية"
                            } else {
                                "يعمل بموسيقى ترحيبية تلقائية عند الإقلاع؛ يمكنك إرفاق تسجيل صوتي بشري حقيقي: «أهلاً بكم في متجر خردوات المامو»"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setSplashAudioMuted(!splashAudioMuted) },
                        modifier = Modifier.testTag("settings_splash_audio_mute_btn")
                    ) {
                        Icon(
                            imageVector = if (splashAudioMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (splashAudioMuted) "إلغاء كتم صوت الترحيب" else "كتم صوت الترحيب",
                            tint = if (splashAudioMuted) MaterialTheme.colorScheme.onSurfaceVariant else mamoColors.gold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        enabled = canManage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_import_splash_audio_btn")
                    ) {
                        Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (splashAudioUri != null) "تغيير الصوت البشري" else "إرفاق صوت بشري إعلاني",
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            previewPlayer.playWelcomeSequence(
                                context = context,
                                customHumanAudioPathOrUri = splashAudioUri,
                                muted = false
                            )
                        },
                        modifier = Modifier.testTag("settings_preview_splash_audio_btn")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("معاينة")
                    }
                }
                if (splashAudioUri != null && canManage) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = { viewModel.clearSplashWelcomeAudio() },
                        colors = ButtonDefaults.textButtonColors(contentColor = mamoColors.loss)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("إزالة المقطع الصوتي والعودة للموسيقى الافتراضية")
                    }
                }
            }
        }

        // Intruder Security Camera & Captured Photos Gallery
        item {
            IntruderSecuritySettingsCard(
                intruderCameraEnabled = intruderCameraEnabled,
                captures = intruderCaptures,
                canManage = isVerifiedOwner,
                datePattern = state.settings.dateFormatPattern,
                onToggleEnabled = { viewModel.setIntruderCameraEnabled(it) },
                onRefreshCaptures = { viewModel.refreshIntruderCaptures(context) },
                onDeleteCapture = { id -> viewModel.deleteIntruderCapture(context, id) },
                onClearAll = { viewModel.clearAllIntruderCaptures(context) }
            )
        }

        // Store Settings (Complete ERP Configuration)
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("إعدادات المتجر والضريبة والطباعة", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = storeName,
                    onValueChange = { storeName = it },
                    label = { Text("اسم المتجر") },
                    enabled = canManage,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = managerName,
                    onValueChange = { managerName = it },
                    label = { Text("المسؤول / المدير") },
                    enabled = canManage,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = storePhone,
                        onValueChange = { storePhone = it },
                        label = { Text("هاتف المتجر") },
                        enabled = canManage,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = storeAddress,
                        onValueChange = { storeAddress = it },
                        label = { Text("عنوان المتجر") },
                        enabled = canManage,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("العملة:", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ArabicFormatters.supportedCurrencies) { (code, sym) ->
                        FilterChip(
                            selected = currencyCode == code,
                            onClick = {
                                if (canManage) {
                                    currencyCode = code
                                    currencySymbol = sym
                                }
                            },
                            label = { Text("$code ($sym)") }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("طريقة حساب تكلفة البضاعة المباعة:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = costingMethod == CostingMethod.WEIGHTED_AVERAGE,
                        onClick = { if (canManage) costingMethod = CostingMethod.WEIGHTED_AVERAGE },
                        label = { Text("المتوسط المرجح") }
                    )
                    FilterChip(
                        selected = costingMethod == CostingMethod.LAST_COST,
                        onClick = { if (canManage) costingMethod = CostingMethod.LAST_COST },
                        label = { Text("آخر سعر شراء") }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("تفعيل ضريبة القيمة المضافة على المبيعات")
                    Switch(checked = taxEnabled, onCheckedChange = { if (canManage) taxEnabled = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = taxRateInput,
                        onValueChange = { taxRateInput = it },
                        label = { Text("نسبة الضريبة %") },
                        enabled = canManage && taxEnabled,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = staleDaysInput,
                        onValueChange = { staleDaysInput = it },
                        label = { Text("تنبيه الركود (يوم)") },
                        enabled = canManage,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("حجم ورق طباعة الفاتورة:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = printPaperSize == "A4",
                        onClick = { if (canManage) printPaperSize = "A4" },
                        label = { Text("ورق رسمي A4") }
                    )
                    FilterChip(
                        selected = printPaperSize == "THERMAL_80",
                        onClick = { if (canManage) printPaperSize = "THERMAL_80" },
                        label = { Text("حراري 80mm") }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = printShowStamp, onCheckedChange = { if (canManage) printShowStamp = it })
                        Text("الختم", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = printShowSignature, onCheckedChange = { if (canManage) printShowSignature = it })
                        Text("التوقيع", style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedTextField(
                    value = footer,
                    onValueChange = { footer = it },
                    label = { Text("تذييل الفاتورة للطباعة") },
                    enabled = canManage,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (logoUri.isNotBlank()) {
                        AsyncImage(
                            model = logoUri,
                            contentDescription = "شعار المتجر",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            logoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = canManage
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("اختيار شعار المتجر")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("نسخ تلقائي ومزامنة تلقائية")
                    Switch(checked = autoBackup, onCheckedChange = { if (canManage) autoBackup = it })
                }

                if (canManage) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val parsedTax = ArabicFormatters.parseDoubleOrNull(taxRateInput)?.coerceIn(0.0, 50.0) ?: 0.0
                            val parsedStale = ArabicFormatters.parseLongOrNull(staleDaysInput)?.toInt()?.coerceIn(7, 365) ?: 60
                            viewModel.updateStoreSettings(
                                state.settings.copy(
                                    storeName = storeName.ifBlank { "خردوات المامو" },
                                    managerName = managerName.ifBlank { "أحمد نوار المامو" },
                                    storePhone = storePhone.trim(),
                                    storeAddress = storeAddress.trim(),
                                    currencyCode = currencyCode,
                                    currencySymbol = currencySymbol,
                                    costingMethod = costingMethod,
                                    taxEnabled = taxEnabled,
                                    taxRatePercent = parsedTax,
                                    staleDaysThreshold = parsedStale,
                                    printPaperSize = printPaperSize,
                                    printShowStamp = printShowStamp,
                                    printShowSignature = printShowSignature,
                                    invoiceFooter = footer,
                                    logoUri = logoUri,
                                    autoBackupEnabled = autoBackup
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_settings_btn")
                    ) { Text("حفظ إعدادات المتجر") }
                }
            }
        }

        // Encrypted AES-256 Backups, Per-User/Admin On-Device Vaults & Cloud Sync
        item {
            GlassCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                Text("التخزين المحلي لكل مستخدم والأدمن (توفير Firebase)", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "حفظ الفواتير والبيانات على الجهاز نفسه أولاً",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (localOnlyStorageMode) {
                                "مفعّل: تُحفظ فواتير كل مستخدم والأدمن محلياً داخل التطبيق لتوفير مساحة Firebase"
                            } else {
                                "موقوف: يرفع التطبيق تلقائياً للسحابة عند تفعيل النسخ السحابي"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = localOnlyStorageMode,
                        onCheckedChange = { viewModel.setLocalOnlyStorageMode(it) },
                        modifier = Modifier.testTag("local_only_storage_switch")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = mamoColors.profitContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth().testTag("device_persistence_status_box")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "خزينة الحساب النشط: ${deviceBackupStatus.activeAccountLabel}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = mamoColors.profit
                        )
                        Text(
                            text = "المسار الداخلي: user_local_vaults/${deviceBackupStatus.activeAccountKey}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = if (deviceBackupStatus.internalSnapshotExists) {
                                val sizeKb = (deviceBackupStatus.activeVaultTotalBytes.coerceAtLeast(deviceBackupStatus.internalSnapshotBytes) / 1024.0).coerceAtLeast(0.1)
                                val timeText = if (deviceBackupStatus.lastSavedAtMs > 0L) {
                                    ArabicFormatters.formatDateTime(deviceBackupStatus.lastSavedAtMs, state.settings.dateFormatPattern)
                                } else "الآن"
                                "المحفوظ محلياً: ${deviceBackupStatus.activeSalesCount} مبيعات • ${deviceBackupStatus.activePurchasesCount} مشتريات • ${String.format(java.util.Locale.US, "%.1f", sizeKb)} KB ($timeText)"
                            } else {
                                "يتم حفظ كل فاتورة بيع وشراء تلقائياً داخل ذاكرة التطبيق لهذا الحساب دون استهلاك مساحة Firebase"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (accountVaults.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "خزائن الحسابات المحفوظة على هذا الجهاز (${accountVaults.size}):",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    accountVaults.take(6).forEach { vault ->
                        val vaultKb = (vault.totalBytes / 1024.0).coerceAtLeast(0.1)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${vault.displayName} (${vault.roleLabel})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${vault.salesCount} مبيعات • ${vault.purchasesCount} مشتريات • ${String.format(java.util.Locale.US, "%.1f", vaultKb)} KB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (canManage) {
                                TextButton(onClick = { viewModel.restoreFromAccountVault(context, vault.accountKey) }) {
                                    Text("استعادة")
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (state.settings.lastSyncAtMs > 0L)
                        "آخر مزامنة سحابية: ${ArabicFormatters.formatDateTime(state.settings.lastSyncAtMs)}"
                    else "البيانات والفواتير مخزنة على الجهاز نفسه (0 بايت مستهلك من السحابة التلقائية)",
                    style = MaterialTheme.typography.bodySmall
                )
                if (state.settings.lastAutoBackupAtMs > 0L) {
                    Text(
                        text = "آخر نسخ تلقائي: ${ArabicFormatters.formatDateTime(state.settings.lastAutoBackupAtMs)} (${state.settings.lastAutoBackupStatus})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.backupNowToDeviceStorage(context) },
                    modifier = Modifier.fillMaxWidth().testTag("save_device_snapshot_btn")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("حفظ فواتير وبيانات الحساب الحالي على الجهاز الآن")
                }
                if (deviceBackupStatus.internalSnapshotExists && canManage) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { viewModel.restoreFromDeviceSnapshot(context) },
                        modifier = Modifier.fillMaxWidth().testTag("restore_device_snapshot_btn")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("استعادة آخر نسخة من خزينة الحساب على الجهاز")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.syncCloudNow() },
                    enabled = !state.isSyncing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("مزامنة يدوية اختيارية مع Firebase")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showExportEncryptDialog = true },
                        modifier = Modifier.weight(1f).testTag("export_backup_btn")
                    ) {
                        Icon(Icons.Default.EnhancedEncryption, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تصدير مضغوط / مشفر", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showImportPassphraseDialog = true },
                        enabled = canManage,
                        modifier = Modifier.weight(1f).testTag("import_backup_btn")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("استعادة (.gz / .json)", maxLines = 1)
                    }
                }
                if (backups.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("سجل النسخ الاحتياطي (${backups.size})", style = MaterialTheme.typography.labelLarge)
                    backups.take(4).forEach { bak ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${if (bak.isEncrypted) "🔐 " else ""}${bak.fileName}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${bak.status} • #${bak.checksumSha256.take(8)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (bak.status == "SUCCESS") mamoColors.profit else mamoColors.loss
                            )
                        }
                    }
                }
            }
        }

        // PDF Archive for Operations, Sales & Full Database
        item {
            PdfArchiveShowcaseCard(
                viewModel = viewModel
            )
        }

        // Staff Users & Granular Permissions
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("المستخدمون والصلاحيات المحلية", style = MaterialTheme.typography.titleLarge)
                    if (isVerifiedOwner && onOpenUserManagement != null) {
                        OutlinedButton(onClick = onOpenUserManagement) {
                            Icon(Icons.Default.ManageAccounts, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إدارة العضويات")
                        }
                    } else if (canManage) {
                        OutlinedButton(onClick = {
                            editingStaff = null
                            showStaffDialog = true
                        }) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إضافة")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                state.staffUsers.forEachIndexed { idx, staff ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${staff.name} ${if (!staff.isActive) "(معطل)" else ""}",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = buildString {
                                    append(ArabicFormatters.staffRoleLabel(staff.role))
                                    if (staff.canEditPrices) append(" • تعديل الأسعار")
                                    if (staff.canApproveStocktake) append(" • اعتماد الجرد")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (canManage) {
                            IconButton(onClick = {
                                editingStaff = staff
                                showStaffDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "تعديل صلاحيات ${staff.name}")
                            }
                        }
                    }
                    if (idx < state.staffUsers.lastIndex) HorizontalDivider()
                }
            }
        }

        // Card 1: Offline Sync Queue Viewer
        item {
            val pendingCount = syncQueue.count { it.status == "PENDING" }
            val failedCount = syncQueue.count { it.status == "FAILED" }
            val syncedCount = syncQueue.count { it.status == "SYNCED" }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("طابور المزامنة السحابية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "معلق: $pendingCount | فاشل: $failedCount | متزامن: $syncedCount",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (failedCount > 0) mamoColors.loss else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { showSyncQueueCard = !showSyncQueueCard }) {
                        Icon(
                            imageVector = if (showSyncQueueCard) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "عرض طابور المزامنة"
                        )
                    }
                }
                if (showSyncQueueCard) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { viewModel.syncCloudNow() },
                        enabled = !state.isSyncing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CloudSync, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إعادة محاولة المزامنة الآن")
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    syncQueue.take(10).forEach { sq ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${sq.entityType} (${sq.operation})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(
                                text = "${sq.status}${if (sq.lastError.isNotBlank()) " — ${sq.lastError.take(20)}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = when (sq.status) {
                                    "SYNCED" -> mamoColors.profit
                                    "FAILED", "CONFLICT" -> mamoColors.loss
                                    else -> mamoColors.warning
                                }
                            )
                        }
                    }
                }
            }
        }

        // Card 2: Double-Entry Journal Ledger Viewer
        if (canViewFinancialLedgers) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("دفتر قيود اليومية المزدوجة (${journalEntries.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("مدين = دائن تلقائياً لكل عملية", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        IconButton(onClick = { showJournalCard = !showJournalCard }) {
                            Icon(
                                imageVector = if (showJournalCard) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "عرض دفتر القيود"
                            )
                        }
                    }
                    if (showJournalCard) {
                        Spacer(modifier = Modifier.height(6.dp))
                        journalEntries.take(15).forEachIndexed { idx, j ->
                            val balanced = abs(j.entry.totalDebit - j.entry.totalCredit) < 0.01
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${j.entry.entryNumber} — ${j.entry.description}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Text(
                                        text = if (balanced) "متوازن (${ArabicFormatters.formatNumber(j.entry.totalDebit)})" else "فرق!",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (balanced) mamoColors.profit else mamoColors.loss
                                    )
                                }
                                j.lines.forEach { ln ->
                                    Text(
                                        text = "  • ${ln.accountCode} ${ln.accountName}: مدين ${ArabicFormatters.formatNumber(ln.debit)} | دائن ${ArabicFormatters.formatNumber(ln.credit)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (idx < minOf(14, journalEntries.lastIndex)) HorizontalDivider()
                        }
                    }
                }
            }
        }

        // Card 3: Accounting Periods Lock Control
        if (canManage) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.EventBusy, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("الفترات المحاسبية المقفلة (${accountingPeriods.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("منع التعديل أو الإلغاء بعد الإقفال", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        IconButton(onClick = { showPeriodsCard = !showPeriodsCard }) {
                            Icon(
                                imageVector = if (showPeriodsCard) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "عرض الفترات المحاسبية"
                            )
                        }
                    }
                    if (showPeriodsCard) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(onClick = { showPeriodDialog = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("إقفال فترة محاسبية جديدة")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        accountingPeriods.forEach { p ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${p.name} (${ArabicFormatters.formatDate(p.startMs)} - ${ArabicFormatters.formatDate(p.endMs)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (p.isClosed) "مقفلة (${p.closedBy})" else "مفتوحة",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (p.isClosed) mamoColors.warning else mamoColors.profit
                                )
                            }
                        }
                    }
                }
            }
        }

        // Audit Log with Employee Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "سجل التدقيق لجميع العمليات (${filteredAuditLogs.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedAuditStaffFilter == null,
                            onClick = { selectedAuditStaffFilter = null },
                            label = { Text("كل الموظفين") },
                            modifier = Modifier.testTag("audit_filter_all")
                        )
                    }
                    items(auditEmployeeOptions) { staffName ->
                        FilterChip(
                            selected = selectedAuditStaffFilter == staffName,
                            onClick = {
                                selectedAuditStaffFilter = if (selectedAuditStaffFilter == staffName) null else staffName
                            },
                            label = { Text(staffName) }
                        )
                    }
                }
            }
        }
        items(filteredAuditLogs.take(40), key = { it.id }) { log ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(log.action, fontWeight = FontWeight.Bold)
                    Text(log.staffName, style = MaterialTheme.typography.labelSmall)
                }
                Text(log.details, style = MaterialTheme.typography.bodySmall)
                Text(
                    ArabicFormatters.formatDateTime(log.occurredAtMs, state.settings.dateFormatPattern),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showDeleteLocalDbDialog) {
        var ownerPinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDeleteLocalDbDialog = false },
            title = { Text("حذف قواعد البيانات المحلية في المتجر", color = mamoColors.loss) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "سيتم حذف جميع الفواتير والأصناف والعملاء والموردين وحركات الصندوق والمصروفات وسجل التدقيق من SQLite مع إبقاء حسابات الموظفين وإعدادات المتجر.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = ownerPinInput,
                        onValueChange = { if (it.length <= 12) ownerPinInput = it },
                        label = { Text("رمز PIN أو كلمة مرور المالك للتأكيد") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("delete_local_db_pin_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteLocalStoreDatabases(context, ownerPinInput) {
                            showDeleteLocalDbDialog = false
                        }
                    },
                    enabled = ownerPinInput.length >= 4,
                    colors = ButtonDefaults.buttonColors(containerColor = mamoColors.loss),
                    modifier = Modifier.testTag("delete_local_db_confirm_btn")
                ) { Text("تأكيد الحذف النهائي") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteLocalDbDialog = false }) { Text("إلغاء") }
            }
        )
    }

    // Export Backup Passphrase & GZIP Dialog
    if (showExportEncryptDialog) {
        AlertDialog(
            onDismissRequest = { showExportEncryptDialog = false },
            title = { Text("تصدير النسخة الاحتياطية") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أدخل كلمة مرور (4 أحرف+) لتشفير الملف بتقنية AES-256، أو اتركه فارغاً لتصدير نسخة قياسية:")
                    OutlinedTextField(
                        value = exportPassphrase,
                        onValueChange = { exportPassphrase = it },
                        label = { Text("كلمة مرور التشفير (اختياري)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ضغط النسخة بـ GZIP لتوفير المساحة (~75%)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(
                            checked = exportCompressGzip,
                            onCheckedChange = { exportCompressGzip = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val pass = exportPassphrase.trim().takeIf { it.length >= 4 }
                    val gz = exportCompressGzip
                    pendingExportPassphrase = pass
                    pendingExportGzip = gz
                    showExportEncryptDialog = false
                    val ext = when {
                        gz && pass != null -> "mamo.gz.enc.json"
                        gz -> "mamo.gz"
                        pass != null -> "mamo.json"
                        else -> "json"
                    }
                    exportJsonLauncher.launch("mamo_backup_${System.currentTimeMillis()}.$ext")
                    exportPassphrase = ""
                }) {
                    val label = when {
                        exportCompressGzip && exportPassphrase.trim().length >= 4 -> "تصدير مضغوط ومشفر"
                        exportCompressGzip -> "تصدير مضغوط GZIP"
                        exportPassphrase.trim().length >= 4 -> "تصدير مشفر AES-256"
                        else -> "تصدير JSON"
                    }
                    Text(label)
                }
            },
            dismissButton = { TextButton(onClick = { showExportEncryptDialog = false }) { Text("إلغاء") } }
        )
    }

    // Import Backup Passphrase Dialog
    if (showImportPassphraseDialog) {
        AlertDialog(
            onDismissRequest = { showImportPassphraseDialog = false },
            title = { Text("استعادة نسخة احتياطية") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إذا كانت النسخة مشفرة AES-256، أدخل كلمة مرور فك التشفير أولاً ثم اختر الملف:")
                    OutlinedTextField(
                        value = importPassphrase,
                        onValueChange = { importPassphrase = it },
                        label = { Text("كلمة مرور فك التشفير (إن وجدت)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    pendingImportPassphrase = importPassphrase.trim().takeIf { it.isNotBlank() }
                    showImportPassphraseDialog = false
                    importPassphrase = ""
                    importJsonLauncher.launch(arrayOf("application/json", "*/*"))
                }) { Text("اختيار الملف") }
            },
            dismissButton = { TextButton(onClick = { showImportPassphraseDialog = false }) { Text("إلغاء") } }
        )
    }

    // Accounting Period Dialog
    if (showPeriodDialog) {
        var periodName by remember { mutableStateOf("إقفال الشهر الحالي") }
        AlertDialog(
            onDismissRequest = { showPeriodDialog = false },
            title = { Text("إقفال فترة محاسبية") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("سيتم إقفال الفترة حتى تاريخ اليوم ومنع تعديل أو إلغاء الفواتير داخلها إلا بواسطة المدير العام.")
                    OutlinedTextField(
                        value = periodName,
                        onValueChange = { periodName = it },
                        label = { Text("اسم الفترة المحاسبية") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cal = Calendar.getInstance()
                        cal.set(Calendar.DAY_OF_MONTH, 1)
                        cal.set(Calendar.HOUR_OF_DAY, 0)
                        cal.set(Calendar.MINUTE, 0)
                        val start = cal.timeInMillis
                        val end = System.currentTimeMillis()
                        viewModel.createOrCloseAccountingPeriod(periodName, start, end, closeNow = true)
                        showPeriodDialog = false
                    },
                    enabled = periodName.isNotBlank()
                ) { Text("اعتماد الإقفال") }
            },
            dismissButton = { TextButton(onClick = { showPeriodDialog = false }) { Text("إلغاء") } }
        )
    }

    // Staff Add / Edit Dialog (All 5 Roles + Granular Flags)
    if (showStaffDialog) {
        val current = editingStaff
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        var role by remember(current) { mutableStateOf(current?.role ?: StaffRole.CASHIER) }
        var pin by remember(current) { mutableStateOf("") }
        var canProfits by remember(current) { mutableStateOf(current?.canViewProfits ?: false) }
        var canCancel by remember(current) { mutableStateOf(current?.canCancelInvoices ?: false) }
        var canInv by remember(current) { mutableStateOf(current?.canManageInventory ?: false) }
        var canExp by remember(current) { mutableStateOf(current?.canManageExpenses ?: false) }
        var canEditPrices by remember(current) { mutableStateOf(current?.canEditPrices ?: false) }
        var canWithdrawDeposit by remember(current) { mutableStateOf(current?.canWithdrawDeposit ?: false) }
        var canApproveStocktake by remember(current) { mutableStateOf(current?.canApproveStocktake ?: false) }
        var isActive by remember(current) { mutableStateOf(current?.isActive ?: true) }

        AlertDialog(
            onDismissRequest = { showStaffDialog = false },
            title = { Text(if (current == null) "إضافة موظف جديد" else "تعديل صلاحيات ${current.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الموظف") }, singleLine = true)
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin = it },
                        label = { Text(if (current == null) "رمز المرور PIN (4 أرقام+)" else "رمز PIN جديد (اتركه فارغاً للإبقاء)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    Text("الدور الوظيفي:", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(
                            listOf(
                                StaffRole.OWNER to "مدير عام",
                                StaffRole.ACCOUNTANT to "محاسب",
                                StaffRole.CASHIER to "بائع / كاشير",
                                StaffRole.WAREHOUSE_KEEPER to "أمين مخزن",
                                StaffRole.AUDITOR to "مراقب فقط"
                            )
                        ) { (r, label) ->
                            FilterChip(
                                selected = role == r,
                                onClick = {
                                    role = r
                                    when (r) {
                                        StaffRole.OWNER -> {
                                            canProfits = true; canCancel = true; canInv = true; canExp = true
                                            canEditPrices = true; canWithdrawDeposit = true; canApproveStocktake = true
                                        }
                                        StaffRole.ACCOUNTANT -> {
                                            canProfits = true; canCancel = true; canInv = true; canExp = true
                                            canEditPrices = true; canWithdrawDeposit = true; canApproveStocktake = false
                                        }
                                        StaffRole.WAREHOUSE_KEEPER -> {
                                            canProfits = false; canCancel = false; canInv = true; canExp = false
                                            canEditPrices = false; canWithdrawDeposit = false; canApproveStocktake = false
                                        }
                                        else -> {
                                            canProfits = false; canCancel = false; canInv = false; canExp = false
                                            canEditPrices = false; canWithdrawDeposit = false; canApproveStocktake = false
                                        }
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    PermissionCheckboxRow("عرض الأرباح ورأس المال", canProfits) { canProfits = it }
                    PermissionCheckboxRow("إلغاء وتعديل الفواتير", canCancel) { canCancel = it }
                    PermissionCheckboxRow("إدارة المخزون والمشتريات", canInv) { canInv = it }
                    PermissionCheckboxRow("تسجيل المصاريف", canExp) { canExp = it }
                    PermissionCheckboxRow("تعديل أسعار البيع ومنح خصومات", canEditPrices) { canEditPrices = it }
                    PermissionCheckboxRow("الإيداع والسحب وإغلاق الصندوق", canWithdrawDeposit) { canWithdrawDeposit = it }
                    PermissionCheckboxRow("اعتماد تسويات الجرد المخزني", canApproveStocktake) { canApproveStocktake = it }
                    if (current != null && current.id != state.activeStaff?.id) {
                        PermissionCheckboxRow("الحساب نشط", isActive) { isActive = it }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveStaffUser(
                            existingId = current?.id,
                            name = name,
                            role = role,
                            pin = pin.takeIf { it.isNotBlank() },
                            canViewProfits = canProfits,
                            canCancelInvoices = canCancel,
                            canManageInventory = canInv,
                            canManageExpenses = canExp,
                            canManageSettings = role == StaffRole.OWNER,
                            isActive = isActive,
                            canEditPrices = canEditPrices,
                            canWithdrawDeposit = canWithdrawDeposit,
                            canApproveStocktake = canApproveStocktake
                        )
                        showStaffDialog = false
                    },
                    enabled = name.isNotBlank() && (current != null || pin.length >= 4)
                ) { Text("حفظ الموظف") }
            },
            dismissButton = { TextButton(onClick = { showStaffDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showManualDriveEmailDialog) {
        var emailInput by remember(backupPrefs.googleDriveBackupEmail) {
            mutableStateOf(backupPrefs.googleDriveBackupEmail.orEmpty())
        }
        val isEmailValid = emailInput.trim().contains("@") && emailInput.trim().contains(".")
        AlertDialog(
            onDismissRequest = { showManualDriveEmailDialog = false },
            title = { Text("تحديد بريد Google للنسخ الاحتياطي") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "أدخل البريد الإلكتروني لحساب Google الذي تريد حفظ نسخ قاعدة البيانات على Google Drive الخاص به.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text("بريد Google (مثال: name@gmail.com)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("gdrive_manual_email_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setGoogleDriveBackupEmail(emailInput.trim())
                        showManualDriveEmailDialog = false
                    },
                    enabled = isEmailValid,
                    modifier = Modifier.testTag("gdrive_manual_email_save_btn")
                ) { Text("حفظ البريد") }
            },
            dismissButton = {
                TextButton(onClick = { showManualDriveEmailDialog = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun PermissionCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

private fun formatSettingsBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes بايت"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${String.format(Locale.US, "%.1f", kb)} KB"
    val mb = kb / 1024.0
    return "${String.format(Locale.US, "%.2f", mb)} MB"
}
