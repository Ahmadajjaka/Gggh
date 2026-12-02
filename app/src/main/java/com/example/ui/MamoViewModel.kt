package com.example.ui

import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.AccountingPeriodEntity
import com.example.data.local.AiLogEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.ApprovalStatus
import com.example.data.local.BackupRecordEntity
import com.example.data.local.CashAccountEntity
import com.example.data.local.CashTransactionEntity
import com.example.data.local.CashTxType
import com.example.data.local.CashboxClosingEntity
import com.example.data.local.CustomerSpecialPriceEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.JournalEntryWithLines
import com.example.data.local.MamoDatabase
import com.example.data.local.MeasureUnit
import com.example.data.local.PartyEntity
import com.example.data.local.ProductEntity
import com.example.data.local.ProductPriceHistoryEntity
import com.example.data.local.ProductUnitEntity
import com.example.data.local.ReturnEntity
import com.example.data.local.StaffRole
import com.example.data.local.StaffUserEntity
import com.example.data.local.StockCountEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.StoreSettingsEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.remote.AiChatMessage
import com.example.data.remote.CloudCollectionKind
import com.example.data.remote.CloudDatabaseSnapshot
import com.example.data.remote.CloudDeleteResult
import com.example.data.remote.CloudSyncSummary
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.FirestoreUsageCalculator
import com.example.data.remote.FirestoreUsageSummary
import com.example.data.remote.FirestoreUsageTracker
import com.example.data.remote.GroqAiResult
import com.example.data.remote.GroqAiService
import com.example.data.remote.LegacyMigrationPreview
import com.example.data.remote.LegacyMigrationResult
import com.example.data.remote.MamoAiTools
import com.example.data.remote.SyncedInvoiceDoc
import com.example.data.remote.SyncedInvoiceItemDoc
import com.example.data.remote.SyncedLedgerEntryDoc
import com.example.data.remote.SyncedPartyDoc
import com.example.data.remote.SyncedProductDoc
import com.example.data.repository.AccountingEngine
import com.example.data.repository.AccountingRepository
import com.example.data.repository.BalanceSheetSummary
import com.example.data.repository.CapitalSummary
import com.example.data.repository.CashFlowSummary
import com.example.data.repository.ChartPoint
import com.example.data.repository.ChartRange
import com.example.data.repository.DashboardMetrics
import com.example.data.repository.DashboardProfitPeriod
import com.example.data.repository.DatabaseCompressionReport
import com.example.data.repository.DatabaseIntegrityReport
import com.example.data.repository.DatabaseStorageInfo
import com.example.data.repository.InvoiceLineDraft
import com.example.data.repository.LoginAuthResult
import com.example.data.repository.PartyStatement
import com.example.data.repository.PeriodFilter
import com.example.data.repository.PeriodProfitSnapshot
import com.example.data.repository.ProductProfitabilityRow
import com.example.data.repository.ProfitLossSummary
import com.example.data.repository.ResolvedPriceQuote
import com.example.data.repository.BackupAndCloudPrefs
import com.example.data.repository.BackupFrequency
import com.example.data.repository.StoreCategoryCatalog
import com.example.data.repository.UserPreferencesRepository
import com.example.security.MembershipStatus
import com.example.security.StoreAccessGovernance
import com.example.security.StoreMemberDoc
import com.example.security.StoreRole
import com.example.security.StoreSecuritySettingsDoc
import com.example.security.VerifiedStoreAccess
import com.example.ui.auth.authStateFlow
import com.example.ui.theme.Mamo3dThemeStyle
import com.example.utils.AccountLocalVaultInfo
import com.example.utils.ArabicFormatters
import com.example.utils.BarcodeLabelHelper
import com.example.utils.DatabaseAndOperationsPdfExporter
import com.example.utils.DeviceBackupStatus
import com.example.utils.DeviceLocalBackupManager
import com.example.utils.DriveAuthOutcome
import com.example.utils.ExportAndShareHelper
import com.example.utils.GoogleDriveBackupEntry
import com.example.utils.GoogleDriveBackupManager
import com.example.utils.InspectedDbBackup
import com.example.utils.IntruderCaptureManager
import com.example.utils.IntruderCaptureRecord
import com.example.utils.NetworkConnectivityMonitor
import com.example.utils.PdfExportScope
import com.example.utils.InvoiceOcrParser
import com.example.utils.ParsedPurchaseOcrDraft
import com.example.utils.RoomInvoicePdfExporter
import com.example.utils.SafBackupFileEntry
import com.example.utils.SqliteBackupScheduler
import com.example.utils.SqliteHealthResult
import com.example.data.local.MonthlyReportArchiveEntity
import com.example.data.repository.ComprehensiveReportsBundle
import com.example.data.repository.FinancialReportEngine
import com.example.data.repository.ReportPeriodPreset
import com.example.utils.MamoXlsxExporter
import com.example.utils.XlsxSheetData
import com.example.utils.SqliteSafBackupManager
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.UUID

sealed interface UiMessage {
    data class Info(val text: String) : UiMessage
    data class Error(val text: String) : UiMessage
}

data class IntruderCaptureTrigger(
    val eventId: Long = System.nanoTime(),
    val attemptedIdentifier: String,
    val reason: String
)

data class MamoMainUiState(
    val settings: StoreSettingsEntity = StoreSettingsEntity(),
    val staffUsers: List<StaffUserEntity> = emptyList(),
    val activeStaff: StaffUserEntity? = null,
    val isDarkTheme: Boolean = false,
    val themeStyle: Mamo3dThemeStyle = Mamo3dThemeStyle.ROYAL_NAVY_LIGHT,
    val products: List<ProductEntity> = emptyList(),
    val parties: List<PartyEntity> = emptyList(),
    val invoices: List<InvoiceWithItems> = emptyList(),
    val stockMovements: List<StockMovementEntity> = emptyList(),
    val cashTransactions: List<CashTransactionEntity> = emptyList(),
    val cashboxBalance: Double = 0.0,
    val expenses: List<ExpenseEntity> = emptyList(),
    val debtPayments: List<DebtPaymentEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val dashboardMetrics: DashboardMetrics = DashboardMetrics(),
    val chartRange: ChartRange = ChartRange.WEEKLY,
    val isSyncing: Boolean = false,
    val lastSyncSummary: CloudSyncSummary? = null
)

class MamoViewModel(
    private val repo: AccountingRepository,
    private val syncRepo: FirestoreSyncRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val currentUserId: String,
    private val appContext: Context? = null,
    private val firebaseAuth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull(),
    private val usageTracker: FirestoreUsageTracker? = null,
    private val connectivityMonitor: NetworkConnectivityMonitor? = null
) : ViewModel() {

    private val autoPersistMutex = Mutex()
    private val sharedReconcileMutex = Mutex()
    private val membershipSyncMutex = Mutex()
    private val syncOpsMutex = Mutex()
    private val invoiceSubmitMutex = Mutex()
    private val _deviceBackupStatus = MutableStateFlow(
        DeviceBackupStatus(
            locationLabel = DeviceLocalBackupManager.defaultLocationLabel()
        )
    )
    val deviceBackupStatus: StateFlow<DeviceBackupStatus> = _deviceBackupStatus.asStateFlow()

    val isOnline: StateFlow<Boolean> = connectivityMonitor?.isOnline ?: MutableStateFlow(true)
    val firestoreUsageSummary: StateFlow<FirestoreUsageSummary> = usageTracker?.summary ?: MutableStateFlow(
        FirestoreUsageSummary(
            today = com.example.data.remote.DailyFirestoreUsageRecord(
                dateKey = FirestoreUsageCalculator.todayDateKey()
            )
        )
    )
    val cloudWatermarks: StateFlow<UserPreferencesRepository.CloudSyncWatermarks> =
        prefsRepo.cloudSyncWatermarks.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserPreferencesRepository.CloudSyncWatermarks()
        )

    private val _isPostingInvoice = MutableStateFlow(false)
    val isPostingInvoice: StateFlow<Boolean> = _isPostingInvoice.asStateFlow()

    private val _verifiedAccess = MutableStateFlow(
        StoreAccessGovernance.evaluateStoreAccess(
            user = firebaseAuth?.currentUser,
            membership = null,
            membershipLoaded = false
        )
    )
    val verifiedAccess: StateFlow<VerifiedStoreAccess> = _verifiedAccess.asStateFlow()

    private val _storeMembers = MutableStateFlow<List<StoreMemberDoc>>(emptyList())
    val storeMembers: StateFlow<List<StoreMemberDoc>> = _storeMembers.asStateFlow()

    private val _isMembersBusy = MutableStateFlow(false)
    val isMembersBusy: StateFlow<Boolean> = _isMembersBusy.asStateFlow()

    private val _legacyMigrationPreview = MutableStateFlow<LegacyMigrationPreview?>(null)
    val legacyMigrationPreview: StateFlow<LegacyMigrationPreview?> = _legacyMigrationPreview.asStateFlow()

    private val _legacyMigrationResult = MutableStateFlow<LegacyMigrationResult?>(null)
    val legacyMigrationResult: StateFlow<LegacyMigrationResult?> = _legacyMigrationResult.asStateFlow()

    private val _isMigratingLegacyData = MutableStateFlow(false)
    val isMigratingLegacyData: StateFlow<Boolean> = _isMigratingLegacyData.asStateFlow()

    private var membershipObserveJob: Job? = null
    private var membersObserveJob: Job? = null
    private var sharedStoreDeltaJob: Job? = null
    private var activeSharedStoreUid: String? = null

    private val _dashboardProfitPeriod = MutableStateFlow(DashboardProfitPeriod.TODAY)
    val dashboardProfitPeriod: StateFlow<DashboardProfitPeriod> = _dashboardProfitPeriod.asStateFlow()
    private val _customProfitRange = MutableStateFlow<Pair<Long, Long>?>(null)
    val customProfitRange: StateFlow<Pair<Long, Long>?> = _customProfitRange.asStateFlow()

    val backupAndCloudPrefs: StateFlow<BackupAndCloudPrefs> = prefsRepo.backupAndCloudPrefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, BackupAndCloudPrefs())

    val isAppLocked: StateFlow<Boolean> = prefsRepo.isAppLocked
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val lastUnlockedStaffId: StateFlow<Long?> = prefsRepo.lastUnlockedStaffId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val customCategories: StateFlow<List<String>> = prefsRepo.customCategories
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allProductCategories: StateFlow<List<String>> = combine(
        customCategories,
        repo.products
    ) { custom, prods ->
        StoreCategoryCatalog.mergeCategories(
            customCategories = custom,
            productCategories = prods.map { it.category }
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, StoreCategoryCatalog.DEFAULT_CATEGORIES)

    val splashWelcomeAudioUri: StateFlow<String?> = prefsRepo.splashWelcomeAudioUri
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val splashAudioMuted: StateFlow<Boolean> = prefsRepo.splashAudioMuted
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _safBackupsList = MutableStateFlow<List<SafBackupFileEntry>>(emptyList())
    val safBackupsList: StateFlow<List<SafBackupFileEntry>> = _safBackupsList.asStateFlow()

    private val _inspectedRestoreDb = MutableStateFlow<InspectedDbBackup?>(null)
    val inspectedRestoreDb: StateFlow<InspectedDbBackup?> = _inspectedRestoreDb.asStateFlow()

    private val _sqliteHealthResult = MutableStateFlow<SqliteHealthResult?>(null)
    val sqliteHealthResult: StateFlow<SqliteHealthResult?> = _sqliteHealthResult.asStateFlow()

    private val _isSafBusy = MutableStateFlow(false)
    val isSafBusy: StateFlow<Boolean> = _isSafBusy.asStateFlow()

    private val _driveBackupsList = MutableStateFlow<List<GoogleDriveBackupEntry>>(emptyList())
    val driveBackupsList: StateFlow<List<GoogleDriveBackupEntry>> = _driveBackupsList.asStateFlow()

    private val _isDriveBusy = MutableStateFlow(false)
    val isDriveBusy: StateFlow<Boolean> = _isDriveBusy.asStateFlow()

    private val _pendingDriveResolution = MutableStateFlow<PendingIntent?>(null)
    val pendingDriveResolution: StateFlow<PendingIntent?> = _pendingDriveResolution.asStateFlow()

    private var pendingDriveAction: PendingDriveAction? = null

    private val _chartRange = MutableStateFlow(ChartRange.WEEKLY)
    private val _firestoreReportRange = MutableStateFlow(defaultMonthWindow())
    private val _firestoreReportRefreshTick = MutableStateFlow(0)
    private val _reportPeriodPreset = MutableStateFlow(ReportPeriodPreset.THIS_MONTH)
    val reportPeriodPreset: StateFlow<ReportPeriodPreset> = _reportPeriodPreset.asStateFlow()
    private val _selectedReportMonth = MutableStateFlow(FinancialReportEngine.formatYearMonth(System.currentTimeMillis()))
    val selectedReportMonth: StateFlow<String> = _selectedReportMonth.asStateFlow()
    private val _customReportRange = MutableStateFlow<Pair<Long, Long>?>(null)
    val customReportRange: StateFlow<Pair<Long, Long>?> = _customReportRange.asStateFlow()
    private val _selectedCashAccountId = MutableStateFlow<Long?>(null)
    val selectedCashAccountId: StateFlow<Long?> = _selectedCashAccountId.asStateFlow()
    private val _isSyncing = MutableStateFlow(false)
    private val _lastSyncSummary = MutableStateFlow<CloudSyncSummary?>(null)
    private val _cloudSnapshot = MutableStateFlow<CloudDatabaseSnapshot?>(null)
    val cloudSnapshot: StateFlow<CloudDatabaseSnapshot?> = _cloudSnapshot.asStateFlow()
    private val _integrityReport = MutableStateFlow<DatabaseIntegrityReport?>(null)
    val integrityReport: StateFlow<DatabaseIntegrityReport?> = _integrityReport.asStateFlow()
    private val _dbStorageInfo = MutableStateFlow<DatabaseStorageInfo?>(null)
    val dbStorageInfo: StateFlow<DatabaseStorageInfo?> = _dbStorageInfo.asStateFlow()
    private val _compressionReport = MutableStateFlow<DatabaseCompressionReport?>(null)
    val compressionReport: StateFlow<DatabaseCompressionReport?> = _compressionReport.asStateFlow()
    private val _cloudDeleteResult = MutableStateFlow<CloudDeleteResult?>(null)
    val cloudDeleteResult: StateFlow<CloudDeleteResult?> = _cloudDeleteResult.asStateFlow()
    private val _isDbBusy = MutableStateFlow(false)
    val isDbBusy: StateFlow<Boolean> = _isDbBusy.asStateFlow()
    private val _isPdfExporting = MutableStateFlow(false)
    val isPdfExporting: StateFlow<Boolean> = _isPdfExporting.asStateFlow()
    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()
    private val _loginInfoMessage = MutableStateFlow<String?>(null)
    val loginInfoMessage: StateFlow<String?> = _loginInfoMessage.asStateFlow()
    private val _loginShakeTick = MutableStateFlow(0)
    val loginShakeTick: StateFlow<Int> = _loginShakeTick.asStateFlow()
    private val _loginWelcomeMessage = MutableStateFlow<String?>(null)
    val loginWelcomeMessage: StateFlow<String?> = _loginWelcomeMessage.asStateFlow()

    private val _accountVaults = MutableStateFlow<List<AccountLocalVaultInfo>>(emptyList())
    val accountVaults: StateFlow<List<AccountLocalVaultInfo>> = _accountVaults.asStateFlow()

    val localOnlyStorageMode: StateFlow<Boolean> = prefsRepo.localOnlyStorageMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val intruderCameraEnabled: StateFlow<Boolean> = prefsRepo.intruderCameraEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)
    private val _intruderCaptures = MutableStateFlow<List<IntruderCaptureRecord>>(emptyList())
    val intruderCaptures: StateFlow<List<IntruderCaptureRecord>> = _intruderCaptures.asStateFlow()
    private val _wrongPasswordCaptureTrigger = MutableSharedFlow<IntruderCaptureTrigger>(extraBufferCapacity = 4)
    val wrongPasswordCaptureTrigger = _wrongPasswordCaptureTrigger.asSharedFlow()

    val rememberMe: StateFlow<Boolean> = prefsRepo.rememberMe
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)
    val savedLoginIdentifier: StateFlow<String> = prefsRepo.savedLoginIdentifier
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")
    private val _isGuestSession = MutableStateFlow(false)
    val isGuestSession: StateFlow<Boolean> = _isGuestSession.asStateFlow()

    // SQLite-First: session readiness depends strictly on Room + DataStore loading, never blocked on Firebase.
    val isSessionReady: StateFlow<Boolean> = combine(
        repo.storeSettings,
        repo.staffUsers,
        prefsRepo.activeStaffId,
        prefsRepo.isAppLocked,
        prefsRepo.backupAndCloudPrefs
    ) { _, _, _, _, _ ->
        true
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // Ultimate Domain StateFlows
    val productUnits: StateFlow<List<ProductUnitEntity>> = repo.productUnits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val customerSpecialPrices: StateFlow<List<CustomerSpecialPriceEntity>> = repo.customerSpecialPrices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val priceHistory: StateFlow<List<ProductPriceHistoryEntity>> = repo.priceHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val cashAccounts: StateFlow<List<CashAccountEntity>> = repo.cashAccounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val cashboxClosings: StateFlow<List<CashboxClosingEntity>> = repo.cashboxClosings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val journalEntries: StateFlow<List<JournalEntryWithLines>> = repo.journalEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val stockCounts: StateFlow<List<StockCountEntity>> = repo.stockCounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val returns: StateFlow<List<ReturnEntity>> = repo.returns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val accountingPeriods: StateFlow<List<AccountingPeriodEntity>> = repo.accountingPeriods
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val syncQueue: StateFlow<List<SyncQueueEntity>> = repo.syncQueue
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val backups: StateFlow<List<BackupRecordEntity>> = repo.backups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val aiLogs: StateFlow<List<AiLogEntity>> = repo.aiLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val monthlyReportArchives: StateFlow<List<MonthlyReportArchiveEntity>> = repo.monthlyReportArchives
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _ocrDraft = MutableStateFlow<ParsedPurchaseOcrDraft?>(null)
    val ocrDraft: StateFlow<ParsedPurchaseOcrDraft?> = _ocrDraft.asStateFlow()
    private val _isOcrParsing = MutableStateFlow(false)
    val isOcrParsing: StateFlow<Boolean> = _isOcrParsing.asStateFlow()

    private val groqAiService = GroqAiService()
    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()
    private val _isAiLoading = MutableStateFlow(false)
    val isAiLoading: StateFlow<Boolean> = _isAiLoading.asStateFlow()
    private val _selectedAiModel = MutableStateFlow(GroqAiService.DEFAULT_MODEL_ID)
    val selectedAiModel: StateFlow<String> = _selectedAiModel.asStateFlow()
    val isGroqKeyConfigured: Boolean get() = groqAiService.hasConfiguredKey()

    val voiceCoordinator = com.example.voice.VoiceSessionCoordinator(
        context = appContext,
        repo = repo,
        prefsRepo = prefsRepo,
        scope = viewModelScope
    )
    val voiceState = voiceCoordinator.voiceState
    val voiceNavigationRequests = voiceCoordinator.navigationRequests
    val voiceScreenCommandEvents = voiceCoordinator.screenCommandEvents

    val allProductsForAdmin: StateFlow<List<ProductEntity>> = repo.allProductsForAdmin
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminUserId: String get() = _verifiedAccess.value.firebaseUid.ifBlank { currentUserId }

    private val _messages = MutableSharedFlow<UiMessage>()
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            prefsRepo.setGuestSession(false)
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.ensureDefaultStoreSettings()
            runCatching { repo.ensureCompletedMonthsAutoArchived("أرشفة تلقائية") }
            appContext?.let { ctx ->
                _deviceBackupStatus.value = DeviceLocalBackupManager.inspectStatus(ctx)
                _accountVaults.value = DeviceLocalBackupManager.listAllAccountVaults(ctx)
                _intruderCaptures.value = IntruderCaptureManager.loadCaptures(ctx)
                _sqliteHealthResult.value = runCatching { SqliteSafBackupManager.runFullHealthCheck(ctx) }.getOrNull()
                _dbStorageInfo.value = runCatching { repo.measureDatabaseSize(ctx) }.getOrNull()
                val bp = prefsRepo.getBackupAndCloudPrefs()
                if (!bp.safBackupTreeUri.isNullOrBlank()) {
                    _safBackupsList.value = SqliteSafBackupManager.listSafBackups(ctx, bp.safBackupTreeUri)
                }
                SqliteBackupScheduler.syncSchedule(
                    context = ctx,
                    enabled = bp.autoBackupEnabled && !bp.safBackupTreeUri.isNullOrBlank(),
                    frequency = bp.autoBackupFrequency,
                    intervalHours = bp.autoBackupIntervalHours
                )
            }
        }
        startCloudGovernancePipeline()
        startConnectivityAutoFlush()
    }

    private fun startConnectivityAutoFlush() {
        val monitor = connectivityMonitor ?: return
        viewModelScope.launch {
            var wasOffline = !monitor.isOnline.value
            monitor.isOnline
                .collect { onlineNow ->
                    if (onlineNow && wasOffline) {
                        delay(800L)
                        val access = _verifiedAccess.value
                        if (backupAndCloudPrefs.value.firebaseCloudEnabled && access.canAccessStoreData) {
                            val hasPending = withContext(Dispatchers.IO) {
                                repo.uDao.getPendingSyncItems().isNotEmpty()
                            }
                            if (hasPending || access.canWriteOperationalData) {
                                runCatching { syncNowInternal() }
                                    .onFailure { err ->
                                        Log.w("MamoSync", "Reconnect auto-flush deferred: ${err.message}")
                                    }
                            }
                        }
                    }
                    wasOffline = !onlineNow
                }
        }
        viewModelScope.launch {
            voiceCoordinator.themeToggleRequests.collect { dark ->
                prefsRepo.setDarkTheme(dark)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun startCloudGovernancePipeline() {
        val authInstance = firebaseAuth ?: return
        viewModelScope.launch {
            prefsRepo.backupAndCloudPrefs
                .map { it.firebaseCloudEnabled }
                .distinctUntilChanged()
                .flatMapLatest { enabled ->
                    if (!enabled) {
                        handleFirebaseUserChanged(null)
                        flowOf<FirebaseUser?>(null)
                    } else {
                        authInstance.authStateFlow()
                    }
                }
                .collect { user ->
                    if (backupAndCloudPrefs.value.firebaseCloudEnabled) {
                        handleFirebaseUserChanged(user)
                    }
                }
        }
        viewModelScope.launch {
            combine(_verifiedAccess, backupAndCloudPrefs) { access, cloudPrefs ->
                access to cloudPrefs.firebaseCloudEnabled
            }.collect { (access, cloudEnabled) ->
                if (!cloudEnabled) {
                    stopSharedStoreRealtimeSync()
                    membersObserveJob?.cancel()
                    membersObserveJob = null
                    _storeMembers.value = emptyList()
                    return@collect
                }
                if (access.canAccessStoreData) {
                    if (activeSharedStoreUid != access.firebaseUid) {
                        startSharedStoreRealtimeSync(access)
                    }
                } else {
                    stopSharedStoreRealtimeSync()
                }
                if (access.isVerifiedOwner) {
                    if (membersObserveJob == null) {
                        startOwnerMembersObserver()
                    }
                } else {
                    membersObserveJob?.cancel()
                    membersObserveJob = null
                    _storeMembers.value = emptyList()
                }
            }
        }
    }

    private fun handleFirebaseUserChanged(user: FirebaseUser?) {
        membershipObserveJob?.cancel()
        membershipObserveJob = null
        membersObserveJob?.cancel()
        membersObserveJob = null
        stopSharedStoreRealtimeSync()
        _storeMembers.value = emptyList()
        _legacyMigrationPreview.value = null
        _legacyMigrationResult.value = null

        if (user == null) {
            _verifiedAccess.value = StoreAccessGovernance.evaluateStoreAccess(
                user = null,
                membership = null,
                membershipLoaded = false
            )
            return
        }

        _verifiedAccess.value = StoreAccessGovernance.evaluateStoreAccess(
            user = user,
            membership = null,
            membershipLoaded = false
        )

        membershipObserveJob = viewModelScope.launch {
            val ensured = membershipSyncMutex.withLock {
                syncRepo.ensureMyMembershipRecord()
            }
            ensured.onSuccess { doc ->
                _verifiedAccess.value = StoreAccessGovernance.evaluateStoreAccess(
                    user = user,
                    membership = doc,
                    membershipLoaded = true,
                    membershipError = null
                )
            }.onFailure { err ->
                val isOwnerUidMatch = StoreAccessGovernance.isConfiguredOwnerUid(user.uid)
                val friendlyError = if (isOwnerUidMatch && err.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true) {
                    "تم رفض تفعيل حساب المالك من Firestore. تأكد من مطابقة OWNER_UID في firestore.rules ونشر القواعد."
                } else {
                    err.localizedMessage ?: "تعذر التحقق من عضوية المتجر في الخادم"
                }
                _verifiedAccess.value = StoreAccessGovernance.evaluateStoreAccess(
                    user = user,
                    membership = null,
                    membershipLoaded = true,
                    membershipError = friendlyError
                )
                return@launch
            }

            syncRepo.observeMyMembership()
                .catch { err ->
                    _verifiedAccess.value = StoreAccessGovernance.evaluateStoreAccess(
                        user = user,
                        membership = _verifiedAccess.value.membership,
                        membershipLoaded = true,
                        membershipError = err.localizedMessage ?: "تعذر قراءة عضوية المتجر من Firestore"
                    )
                }
                .collect { memberDoc ->
                    if (memberDoc != null) {
                        _verifiedAccess.value = StoreAccessGovernance.evaluateStoreAccess(
                            user = user,
                            membership = memberDoc,
                            membershipLoaded = true,
                            membershipError = null
                        )
                    }
                }
        }
    }

    fun refreshMyMembership() {
        val user = firebaseAuth?.currentUser ?: return
        viewModelScope.launch {
            _verifiedAccess.value = _verifiedAccess.value.copy(membershipError = null)
            val res = membershipSyncMutex.withLock {
                syncRepo.ensureMyMembershipRecord()
            }
            res.onSuccess { doc ->
                val evaluated = StoreAccessGovernance.evaluateStoreAccess(
                    user = user,
                    membership = doc,
                    membershipLoaded = true,
                    membershipError = null
                )
                _verifiedAccess.value = evaluated
                if (membershipObserveJob?.isActive != true) {
                    membershipObserveJob = viewModelScope.launch {
                        syncRepo.observeMyMembership()
                            .catch { err ->
                                _verifiedAccess.value = StoreAccessGovernance.evaluateStoreAccess(
                                    user = user,
                                    membership = _verifiedAccess.value.membership,
                                    membershipLoaded = true,
                                    membershipError = err.localizedMessage ?: "تعذر قراءة عضوية المتجر من Firestore"
                                )
                            }
                            .collect { memberDoc ->
                                if (memberDoc != null) {
                                    _verifiedAccess.value = StoreAccessGovernance.evaluateStoreAccess(
                                        user = user,
                                        membership = memberDoc,
                                        membershipLoaded = true,
                                        membershipError = null
                                    )
                                }
                            }
                    }
                }
                when {
                    evaluated.isApprovedMember ->
                        _messages.emit(UiMessage.Info("تم تفعيل عضويتك بصلاحية: ${evaluated.role?.arabicLabel.orEmpty()}"))
                    evaluated.isPendingApproval ->
                        _messages.emit(UiMessage.Info(StoreAccessGovernance.PENDING_APPROVAL_MESSAGE_AR))
                    evaluated.isSuspended ->
                        _messages.emit(UiMessage.Error(StoreAccessGovernance.SUSPENDED_MESSAGE_AR))
                    evaluated.isRejected ->
                        _messages.emit(UiMessage.Error(StoreAccessGovernance.REJECTED_MESSAGE_AR))
                }
            }.onFailure { err ->
                _verifiedAccess.value = _verifiedAccess.value.copy(
                    membershipLoaded = true,
                    membershipError = err.localizedMessage ?: "تعذر تحديث حالة العضوية"
                )
                _messages.emit(UiMessage.Error(err.localizedMessage ?: "تعذر تحديث حالة العضوية"))
            }
        }
    }

    private fun startOwnerMembersObserver() {
        membersObserveJob?.cancel()
        membersObserveJob = viewModelScope.launch {
            syncRepo.observeAllMembers()
                .catch { err ->
                    Log.w("MamoRbac", "Failed observing members: ${err.message}")
                }
                .collect { members ->
                    _storeMembers.value = members
                }
        }
    }

    private fun startSharedStoreRealtimeSync(access: VerifiedStoreAccess) {
        stopSharedStoreRealtimeSync()
        activeSharedStoreUid = access.firebaseUid
        // Economical Spark Strategy: run one incremental delta pull per session instead of 5 always-on listeners.
        sharedStoreDeltaJob = viewModelScope.launch {
            runCatching {
                runIncrementalDeltaPullLocked(forceSettings = false)
            }.onFailure { err ->
                Log.w("MamoSync", "Initial incremental delta pull skipped: ${err.message}")
            }
        }
    }

    private fun stopSharedStoreRealtimeSync() {
        sharedStoreDeltaJob?.cancel()
        sharedStoreDeltaJob = null
        activeSharedStoreUid = null
    }

    private suspend fun runIncrementalDeltaPullLocked(forceSettings: Boolean = false): Int {
        if (!isOnline.value) return 0
        val watermarks = prefsRepo.getCloudSyncWatermarks()
        val delta = syncRepo.pullIncrementalDeltaFromCloud(
            watermarks = watermarks,
            forceFetchSettings = forceSettings
        ).getOrNull() ?: return 0

        if (delta.totalDeltaDocs > 0) {
            withContext(Dispatchers.IO) {
                sharedReconcileMutex.withLock {
                    repo.reconcileSharedStoreSnapshot(
                        cloudSettings = delta.settings,
                        cloudProducts = delta.products,
                        cloudParties = delta.parties,
                        cloudInvoices = delta.invoices,
                        cloudLedgerEntries = delta.ledgerEntries
                    )
                }
            }
        }
        prefsRepo.updateCloudSyncWatermarks(delta.updatedWatermarks)
        return delta.totalDeltaDocs
    }

    private val corePart1 = combine(
        repo.storeSettings,
        repo.staffUsers,
        prefsRepo.activeStaffId,
        prefsRepo.selectedTheme,
        repo.products
    ) { settings, staff, activeStaffId, selectedTheme, products ->
        CorePart1(settings ?: StoreSettingsEntity(), staff, activeStaffId, selectedTheme, products)
    }

    private val corePart2 = combine(
        repo.parties,
        repo.invoices,
        repo.stockMovements,
        repo.cashTransactions,
        repo.cashboxBalance
    ) { parties, invoices, movements, cashTxs, cashBalance ->
        CorePart2(parties, invoices, movements, cashTxs, cashBalance)
    }

    private val corePart3 = combine(
        repo.expenses,
        repo.debtPayments,
        repo.auditLogs,
        _chartRange,
        _isSyncing
    ) { expenses, payments, logs, chartRange, syncing ->
        CorePart3(expenses, payments, logs, chartRange, syncing)
    }

    val uiState: StateFlow<MamoMainUiState> = combine(
        corePart1,
        corePart2,
        corePart3,
        combine(_lastSyncSummary, syncQueue) { s, q -> s to q },
        combine(_verifiedAccess, isAppLocked, backupAndCloudPrefs) { a, l, b -> Triple(a, l, b) }
    ) { p1, p2, p3, (syncSummary, queue), (access, appLocked, cloudPrefs) ->
        // SQLite-First: Local staff_users in Room is the primary session authority; lock clears activeStaff until PIN/Biometric.
        val localActive = if (!appLocked && p1.activeStaffId != null) {
            p1.staffUsers.firstOrNull {
                it.id == p1.activeStaffId && it.isActive && it.approvalStatus == ApprovalStatus.APPROVED
            }
        } else {
            null
        }
        val activeStaff = when {
            appLocked -> null
            localActive != null -> localActive
            cloudPrefs.firebaseCloudEnabled && access.isSignedIn && access.isApprovedMember ->
                access.effectiveCloudStaff(localStaffId = p1.activeStaffId ?: 1L)
            else -> null
        }
        val pendingCount = queue.count { it.status == "PENDING" || it.status == "FAILED" }
        val metrics = MamoReportCalculators.computeDashboardMetrics(
            products = p1.products,
            parties = p2.parties,
            invoices = p2.invoices,
            cashTransactions = p2.cashTransactions,
            cashboxBalance = p2.cashboxBalance,
            expenses = p3.expenses,
            pendingSyncCount = pendingCount,
            staleDaysThreshold = p1.settings.staleDaysThreshold
        )
        MamoMainUiState(
            settings = p1.settings,
            staffUsers = p1.staffUsers,
            activeStaff = activeStaff,
            isDarkTheme = p1.selectedTheme.isDark,
            themeStyle = p1.selectedTheme,
            products = p1.products,
            parties = p2.parties,
            invoices = p2.invoices,
            stockMovements = p2.stockMovements,
            cashTransactions = p2.cashTransactions,
            cashboxBalance = p2.cashboxBalance,
            expenses = p3.expenses,
            debtPayments = p3.debtPayments,
            auditLogs = p3.auditLogs,
            dashboardMetrics = metrics,
            chartRange = p3.chartRange,
            isSyncing = p3.isSyncing,
            lastSyncSummary = syncSummary
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = MamoMainUiState()
        )

    val dashboardProfitSnapshot: StateFlow<PeriodProfitSnapshot> = combine(
        uiState,
        returns,
        _dashboardProfitPeriod,
        _customProfitRange
    ) { state, returnsList, period, customRange ->
        MamoReportCalculators.computeDashboardProfitSnapshot(
            invoices = state.invoices,
            expenses = state.expenses,
            cashTransactions = state.cashTransactions,
            stockMovements = state.stockMovements,
            returns = returnsList,
            auditLogs = state.auditLogs,
            period = period,
            customStartMs = customRange?.first,
            customEndMs = customRange?.second
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = PeriodProfitSnapshot()
        )

    val firestoreReportsState: StateFlow<FirestoreReportsUiState> = combine(
        _firestoreReportRange,
        _firestoreReportRefreshTick,
        repo.invoices,
        uiState
    ) { range, _, localInvoices, state ->
        val (startMs, endMs) = range
        if (state.activeStaff == null) {
            FirestoreReportsUiState.Unauthenticated
        } else {
            val syncedDocs = localInvoices.map { wi ->
                val inv = wi.invoice
                SyncedInvoiceDoc(
                    syncId = inv.syncId,
                    invoiceNumber = inv.invoiceNumber,
                    invoiceType = inv.invoiceType,
                    partySyncId = inv.partySyncId.ifBlank { null },
                    partyName = inv.partyName,
                    status = inv.status,
                    paymentMethod = inv.paymentMethod,
                    subtotal = inv.subtotal,
                    discountAmount = inv.discountAmount,
                    netTotal = inv.netTotal,
                    paidAmount = inv.paidAmount,
                    remainingAmount = inv.remainingAmount,
                    totalCost = inv.totalCost,
                    staffName = inv.staffName,
                    invoiceDateMs = inv.invoiceDateMs,
                    items = wi.items.map { item ->
                        SyncedInvoiceItemDoc(
                            productSyncId = item.productSyncId,
                            productName = item.productName,
                            quantity = item.quantity,
                            unitPrice = item.unitPrice,
                            discountAmount = item.discountAmount,
                            lineTotal = item.lineTotal,
                            unitCostAtPosting = item.unitCostAtPosting,
                            unitName = item.unitName,
                            conversionFactor = item.conversionFactor,
                            baseQuantity = item.baseQuantity,
                            pricingTier = item.pricingTier
                        )
                    }
                )
            }
            MamoReportCalculators.buildFirestoreSalesPurchasesReport(syncedDocs, startMs, endMs)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = FirestoreReportsUiState.Loading
        )

    val activeReportPeriod: StateFlow<PeriodFilter> = combine(
        _reportPeriodPreset,
        _selectedReportMonth,
        _customReportRange
    ) { preset, yearMonth, customRange ->
        FinancialReportEngine.resolvePeriodFilter(
            preset = preset,
            selectedYearMonth = yearMonth,
            customStartMs = customRange?.first,
            customEndMs = customRange?.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = FinancialReportEngine.resolvePeriodFilter(ReportPeriodPreset.THIS_MONTH)
    )

    private val reportsUltimateInputs = combine(
        combine(productUnits, cashAccounts, cashboxClosings) { u, acc, cl -> Triple(u, acc, cl) },
        combine(stockCounts, returns, monthlyReportArchives) { sc, ret, arch -> Triple(sc, ret, arch) }
    ) { a, b -> a to b }

    val comprehensiveReportsBundle: StateFlow<ComprehensiveReportsBundle> = combine(
        uiState,
        reportsUltimateInputs,
        activeReportPeriod,
        _selectedCashAccountId
    ) { state, ultimatePair, period, cashAccountId ->
        val (uTuple, sTuple) = ultimatePair
        val (pUnits, cAccounts, cClosings) = uTuple
        val (sCounts, returnsList, archivesList) = sTuple
        FinancialReportEngine.buildComprehensiveBundle(
            products = state.products,
            productUnits = pUnits,
            parties = state.parties,
            invoices = state.invoices,
            cashTransactions = state.cashTransactions,
            cashAccounts = cAccounts,
            cashboxClosings = cClosings,
            expenses = state.expenses,
            debtPayments = state.debtPayments,
            stockMovements = state.stockMovements,
            stockCounts = sCounts,
            returns = returnsList,
            auditLogs = state.auditLogs,
            archives = archivesList,
            cashboxBalance = state.cashboxBalance,
            staleDaysThreshold = state.settings.staleDaysThreshold,
            activePeriodFilter = period,
            selectedCashAccountId = cashAccountId,
            currencySymbol = state.settings.currencySymbol
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = FinancialReportEngine.buildComprehensiveBundle(
                products = emptyList(),
                productUnits = emptyList(),
                parties = emptyList(),
                invoices = emptyList(),
                cashTransactions = emptyList(),
                cashAccounts = emptyList(),
                cashboxClosings = emptyList(),
                expenses = emptyList(),
                debtPayments = emptyList(),
                stockMovements = emptyList(),
                stockCounts = emptyList(),
                returns = emptyList(),
                auditLogs = emptyList(),
                archives = emptyList(),
                cashboxBalance = 0.0,
                staleDaysThreshold = 45,
                activePeriodFilter = FinancialReportEngine.resolvePeriodFilter(ReportPeriodPreset.THIS_MONTH)
            )
        )

    fun selectReportPeriodPreset(
        preset: ReportPeriodPreset,
        yearMonth: String? = null,
        customStartMs: Long? = null,
        customEndMs: Long? = null
    ) {
        _reportPeriodPreset.value = preset
        if (!yearMonth.isNullOrBlank()) {
            _selectedReportMonth.value = yearMonth
        }
        if (customStartMs != null && customEndMs != null) {
            _customReportRange.value = minOf(customStartMs, customEndMs) to maxOf(customStartMs, customEndMs)
        }
    }

    fun selectReportCashAccount(accountId: Long?) {
        _selectedCashAccountId.value = accountId
    }

    fun toggleDarkTheme() {
        viewModelScope.launch { prefsRepo.setDarkTheme(!uiState.value.isDarkTheme) }
    }

    fun selectThemeStyle(style: Mamo3dThemeStyle) {
        viewModelScope.launch {
            prefsRepo.setSelectedTheme(style)
            _messages.emit(UiMessage.Info("تم تطبيق ثيم: ${style.titleAr}"))
        }
    }

    fun setChartRange(range: ChartRange) {
        _chartRange.value = range
    }

    fun selectDashboardProfitPeriod(
        period: DashboardProfitPeriod,
        customStartMs: Long? = null,
        customEndMs: Long? = null
    ) {
        _dashboardProfitPeriod.value = period
        if (period == DashboardProfitPeriod.CUSTOM && customStartMs != null && customEndMs != null) {
            _customProfitRange.value = minOf(customStartMs, customEndMs) to maxOf(customStartMs, customEndMs)
        }
    }

    fun updateFirestoreReportRange(startMs: Long, endMs: Long) {
        val normalizedEnd = maxOf(startMs, endMs)
        if (_firestoreReportRange.value != (startMs to normalizedEnd)) {
            _firestoreReportRange.value = startMs to normalizedEnd
        }
    }

    fun refreshFirestoreReport() {
        _firestoreReportRefreshTick.value += 1
        val access = _verifiedAccess.value
        if (backupAndCloudPrefs.value.firebaseCloudEnabled && access.canAccessStoreData && isOnline.value) {
            viewModelScope.launch {
                runCatching { runIncrementalDeltaPullLocked(forceSettings = false) }
            }
        }
    }

    private fun defaultMonthWindow(): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis to (System.currentTimeMillis() + 86_400_000L)
    }

    // Auth & Session (SQLite-First Offline Local Auth + Optional Cloud Sync)
    fun createOwner(name: String, pin: String) {
        viewModelScope.launch {
            runAction("تم تهيئة حساب المالك الرئيسي على الجهاز بنجاح") {
                val owner = repo.createOwnerProfile(name, pin)
                prefsRepo.bindAccountIdentifier(owner.name, owner.id)
                prefsRepo.setActiveStaffId(owner.id)
                _loginWelcomeMessage.value = "مرحباً بك في خردوات المامو، ${owner.name}"
                if (backupAndCloudPrefs.value.firebaseCloudEnabled && _verifiedAccess.value.canAccessStoreData) {
                    runCatching { syncNowInternal() }
                }
            }
        }
    }

    fun setLocalOnlyStorageMode(enabled: Boolean) {
        if (enabled) {
            disableFirebaseCloud()
        } else {
            enableFirebaseCloud()
        }
    }

    fun enableFirebaseCloud() {
        viewModelScope.launch {
            prefsRepo.setFirebaseCloudEnabled(true)
            scheduleInstantDeviceSave("تفعيل الاتصال السحابي Firebase")
            _messages.emit(
                UiMessage.Info("تم تفعيل الاتصال السحابي الاختياري Firebase — بياناتك المحلية في SQLite محفوظة ولن يتم استبدالها تلقائياً.")
            )
        }
    }

    fun disableFirebaseCloud() {
        viewModelScope.launch {
            prefsRepo.setFirebaseCloudEnabled(false)
            stopSharedStoreRealtimeSync()
            membershipObserveJob?.cancel()
            membershipObserveJob = null
            membersObserveJob?.cancel()
            membersObserveJob = null
            _storeMembers.value = emptyList()
            _isSyncing.value = false
            scheduleInstantDeviceSave("إيقاف الاتصال السحابي Firebase")
            _messages.emit(
                UiMessage.Info("تم إيقاف المزامنة السحابية Firebase — التطبيق يعمل محلياً 100% عبر SQLite دون الحاجة للإنترنت.")
            )
        }
    }

    fun setIntruderCameraEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setIntruderCameraEnabled(enabled)
            _messages.emit(
                UiMessage.Info(
                    if (enabled) "تم تفعيل كاميرا الحماية عند إدخال كلمة سر خاطئة"
                    else "تم إيقاف كاميرا الحماية عند كلمة السر الخاطئة"
                )
            )
        }
    }

    fun refreshIntruderCaptures(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            _intruderCaptures.value = IntruderCaptureManager.loadCaptures(context.applicationContext)
        }
    }

    fun onIntruderPhotoCaptured(record: IntruderCaptureRecord) {
        val updated = (listOf(record) + _intruderCaptures.value.filterNot { it.id == record.id })
            .sortedByDescending { it.capturedAtMs }
        _intruderCaptures.value = updated
    }

    fun deleteIntruderCapture(context: Context, id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _intruderCaptures.value = IntruderCaptureManager.deleteCapture(context.applicationContext, id)
            _messages.emit(UiMessage.Info("تم حذف صورة المحاولة المسجلة"))
        }
    }

    fun clearAllIntruderCaptures(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            _intruderCaptures.value = IntruderCaptureManager.clearAllCaptures(context.applicationContext)
            _messages.emit(UiMessage.Info("تم مسح جميع صور محاولات الدخول الخاطئة"))
        }
    }

    fun unlockStaff(staffId: Long, pin: String) {
        viewModelScope.launch {
            val verified = repo.verifyStaffPin(staffId, pin)
            if (verified != null) {
                _pinError.value = null
                _loginError.value = null
                prefsRepo.setActiveStaffId(verified.id)
                _loginWelcomeMessage.value = "أهلاً بعودتك، ${verified.name}!"
                scheduleInstantDeviceSave("فتح جلسة ${verified.name}")
            } else {
                _pinError.value = "رمز المرور غير صحيح أو الحساب معطل"
                _wrongPasswordCaptureTrigger.tryEmit(
                    IntruderCaptureTrigger(
                        attemptedIdentifier = "حساب #$staffId",
                        reason = "رمز PIN غير صحيح"
                    )
                )
            }
        }
    }

    fun loginWithAccessCode(selectedStaffId: Long?, code: String) {
        val cleanCode = code.trim()
        if (cleanCode.isBlank()) {
            _loginInfoMessage.value = null
            _loginError.value = "يرجى إدخال كود الدخول السريع أولاً"
            _loginShakeTick.value++
            return
        }
        viewModelScope.launch {
            val staffList = uiState.value.staffUsers
            if (staffList.isEmpty()) {
                _loginInfoMessage.value = null
                _loginError.value = "لا توجد حسابات مسجلة بعد. اضغط «إنشاء حساب جديد» أو سجّل بحساب Google."
                _loginShakeTick.value++
                return@launch
            }
            val matched = if (selectedStaffId != null) {
                repo.verifyStaffPin(selectedStaffId, cleanCode)
            } else {
                staffList
                    .filter { it.isActive && it.approvalStatus == ApprovalStatus.APPROVED }
                    .firstNotNullOfOrNull { staff -> repo.verifyStaffPin(staff.id, cleanCode) }
            }
            if (matched != null) {
                _loginError.value = null
                _loginInfoMessage.value = null
                _pinError.value = null
                prefsRepo.setActiveStaffId(matched.id)
                _loginWelcomeMessage.value = "Welcome to Al-Mamo Hardware, ${matched.name}!"
            } else {
                _loginInfoMessage.value = null
                _loginError.value = "كود الدخول غير صحيح. تأكد من الرمز والمحاولة مجدداً."
                _loginShakeTick.value++
                val attemptTarget = selectedStaffId?.let { id ->
                    staffList.firstOrNull { it.id == id }?.name ?: "حساب #$id"
                } ?: "دخول بالكود 3D"
                _wrongPasswordCaptureTrigger.tryEmit(
                    IntruderCaptureTrigger(
                        attemptedIdentifier = attemptTarget,
                        reason = "كود دخول 3D خاطئ"
                    )
                )
            }
        }
    }

    fun loginWithStaffIdAndPassword(staffId: Long, password: String) {
        if (password.isBlank()) {
            _loginInfoMessage.value = null
            _loginError.value = "يرجى إدخال كلمة المرور"
            _loginShakeTick.value++
            return
        }
        viewModelScope.launch {
            val staffList = uiState.value.staffUsers
            val target = staffList.firstOrNull { it.id == staffId }
            if (target == null) {
                _loginInfoMessage.value = null
                _loginError.value = "الحساب المحدد غير موجود."
                _loginShakeTick.value++
                return@launch
            }
            if (target.approvalStatus == ApprovalStatus.PENDING) {
                _loginInfoMessage.value = null
                _loginError.value = "حسابك (${target.name}) بانتظار موافقة مدير النظام."
                _loginShakeTick.value++
                return@launch
            }
            if (!target.isActive) {
                _loginInfoMessage.value = null
                _loginError.value = "تم تعطيل هذا الحساب (${target.name}). يرجى مراجعة المدير العام."
                _loginShakeTick.value++
                return@launch
            }
            val matched = repo.verifyStaffPin(staffId, password)
            if (matched != null) {
                _loginError.value = null
                _loginInfoMessage.value = null
                _pinError.value = null
                prefsRepo.setActiveStaffId(matched.id)
                _loginWelcomeMessage.value = "أهلاً بك، ${matched.name}!"
            } else {
                _loginInfoMessage.value = null
                _loginError.value = "كلمة المرور غير صحيحة لحساب (${target.name})."
                _loginShakeTick.value++
                _wrongPasswordCaptureTrigger.tryEmit(
                    IntruderCaptureTrigger(
                        attemptedIdentifier = target.name,
                        reason = "كلمة مرور خاطئة للدخول المباشر"
                    )
                )
            }
        }
    }

    fun loginWithCredentials(identifier: String, password: String, rememberMe: Boolean, googleEmail: String?) {
        val cleanId = identifier.trim()
        if (cleanId.isBlank() || password.isBlank()) {
            _loginInfoMessage.value = null
            _loginError.value = "يرجى إدخال اسم المستخدم وكلمة المرور"
            _loginShakeTick.value++
            return
        }
        viewModelScope.launch {
            val staffList = uiState.value.staffUsers
            if (staffList.isEmpty()) {
                _loginInfoMessage.value = null
                _loginError.value = "لا توجد حسابات مسجلة بعد. اضغط «إنشاء حساب جديد» أو سجّل بحساب Google."
                _loginShakeTick.value++
                return@launch
            }
            val mappedId = prefsRepo.findStaffIdByIdentifier(cleanId)
            when (val result = repo.authenticateWithStatus(cleanId, password, mappedId, googleEmail)) {
                is LoginAuthResult.Success -> {
                    _loginError.value = null
                    _loginInfoMessage.value = null
                    _pinError.value = null
                    prefsRepo.setRememberMe(rememberMe, cleanId)
                    prefsRepo.setActiveStaffId(result.staff.id)
                    _loginWelcomeMessage.value = "Welcome to Al-Mamo Hardware, ${result.staff.name}!"
                }
                is LoginAuthResult.PendingApproval -> {
                    _loginInfoMessage.value = null
                    val roleLabel = ArabicFormatters.staffRoleLabel(result.requestedRole)
                    _loginError.value = "حسابك (${result.staffName} — طلب: $roleLabel) بانتظار موافقة مدير النظام وتحديد طبيعة عملك وصلاحياتك."
                    _loginShakeTick.value++
                }
                is LoginAuthResult.Rejected -> {
                    _loginInfoMessage.value = null
                    _loginError.value = "تم رفض طلب انضمام الحساب (${result.staffName}) من قبل مدير النظام."
                    _loginShakeTick.value++
                }
                is LoginAuthResult.Inactive -> {
                    _loginInfoMessage.value = null
                    _loginError.value = "تم تعطيل هذا الحساب (${result.staffName}). يرجى مراجعة المدير العام."
                    _loginShakeTick.value++
                }
                LoginAuthResult.InvalidCredentials -> {
                    _loginInfoMessage.value = null
                    _loginError.value = "بيانات الدخول غير صحيحة. تأكد من اسم المستخدم وكلمة المرور."
                    _loginShakeTick.value++
                    _wrongPasswordCaptureTrigger.tryEmit(
                        IntruderCaptureTrigger(
                            attemptedIdentifier = cleanId,
                            reason = "كلمة مرور أو اسم مستخدم خاطئ"
                        )
                    )
                }
            }
        }
    }

    fun registerNewAccount(
        fullName: String,
        identifier: String,
        password: String,
        role: String,
        ownerVerifyPin: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val created = repo.registerAccountFromLogin(fullName, role, password, ownerVerifyPin, identifier)
                if (identifier.isNotBlank()) {
                    prefsRepo.bindAccountIdentifier(identifier, created.id)
                    prefsRepo.setRememberMe(true, identifier.trim())
                }
                prefsRepo.bindAccountIdentifier(fullName, created.id)
                _loginError.value = null

                if (created.approvalStatus == ApprovalStatus.APPROVED && created.isActive) {
                    _loginInfoMessage.value = null
                    prefsRepo.setActiveStaffId(created.id)
                    _loginWelcomeMessage.value = "تم إنشاء حسابك بنجاح! أهلاً بك في عالم المامو، ${created.name}"
                    if (backupAndCloudPrefs.value.firebaseCloudEnabled && Firebase.auth.currentUser != null) {
                        runCatching { syncNowInternal() }
                    }
                } else {
                    val notice = "تم إرسال طلب تسجيل (${created.name}) بنجاح — الحساب بانتظار موافقة الأدمن وتحديد طبيعة العمل والصلاحيات."
                    _loginInfoMessage.value = notice
                    _messages.emit(UiMessage.Info(notice))
                }
                onSuccess()
            } catch (e: Exception) {
                _loginInfoMessage.value = null
                _loginError.value = e.localizedMessage ?: "تعذر إنشاء الحساب"
                _loginShakeTick.value++
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر إنشاء الحساب"))
            }
        }
    }

    fun approvePendingStaff(
        staffId: Long,
        assignedRole: String,
        canViewProfits: Boolean,
        canCancelInvoices: Boolean,
        canManageInventory: Boolean,
        canManageExpenses: Boolean,
        canManageSettings: Boolean,
        canEditPrices: Boolean,
        canWithdrawDeposit: Boolean,
        canApproveStocktake: Boolean,
        onDone: () -> Unit = {}
    ) {
        val admin = requireVerifiedOwner("قبول طلبات الموظفين") ?: return
        viewModelScope.launch {
            runAction("تم قبول الموظف وتحديد طبيعة عمله وصلاحياته بنجاح") {
                repo.approvePendingStaff(
                    staffId = staffId,
                    assignedRole = assignedRole,
                    canViewProfits = canViewProfits,
                    canCancelInvoices = canCancelInvoices,
                    canManageInventory = canManageInventory,
                    canManageExpenses = canManageExpenses,
                    canManageSettings = canManageSettings,
                    canEditPrices = canEditPrices,
                    canWithdrawDeposit = canWithdrawDeposit,
                    canApproveStocktake = canApproveStocktake,
                    actingStaff = admin
                )
                onDone()
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun rejectPendingStaff(staffId: Long, reason: String = "", onDone: () -> Unit = {}) {
        val admin = requireVerifiedOwner("رفض طلبات الموظفين") ?: return
        viewModelScope.launch {
            runAction("تم رفض طلب تسجيل المستخدم") {
                repo.rejectPendingStaff(staffId, reason, admin)
                onDone()
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun approveStoreMember(targetUid: String, defaultRole: StoreRole = StoreRole.STAFF) {
        val owner = requireCloudOwnerForFirebase("الموافقة على أعضاء السحابة") ?: return
        val safeRole = if (defaultRole == StoreRole.OWNER) StoreRole.STAFF else defaultRole
        val ownerUid = _verifiedAccess.value.firebaseUid
        viewModelScope.launch {
            _isMembersBusy.value = true
            try {
                syncRepo.updateMemberAccess(
                    targetUid = targetUid,
                    newRole = safeRole,
                    newStatus = MembershipStatus.APPROVED,
                    actingOwnerUid = ownerUid,
                    actingOwnerName = owner.name
                ).getOrThrow()
                _messages.emit(UiMessage.Info("تم اعتماد العضو بدور: ${safeRole.arabicLabel}"))
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر اعتماد العضو"))
            } finally {
                _isMembersBusy.value = false
            }
        }
    }

    fun rejectStoreMember(targetUid: String) {
        val owner = requireCloudOwnerForFirebase("رفض عضويات السحابة") ?: return
        val ownerUid = _verifiedAccess.value.firebaseUid
        viewModelScope.launch {
            _isMembersBusy.value = true
            try {
                syncRepo.updateMemberAccess(
                    targetUid = targetUid,
                    newRole = StoreRole.STAFF,
                    newStatus = MembershipStatus.REJECTED,
                    actingOwnerUid = ownerUid,
                    actingOwnerName = owner.name
                ).getOrThrow()
                _messages.emit(UiMessage.Info("تم رفض طلب الانضمام ومنع الوصول"))
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر رفض الطلب"))
            } finally {
                _isMembersBusy.value = false
            }
        }
    }

    fun suspendStoreMember(targetUid: String) {
        val owner = requireCloudOwnerForFirebase("تعليق عضويات السحابة") ?: return
        val existingRole = _storeMembers.value.firstOrNull { it.uid == targetUid }
            ?.let { StoreRole.fromWire(it.role) } ?: StoreRole.STAFF
        val safeRole = if (existingRole == StoreRole.OWNER) StoreRole.STAFF else existingRole
        val ownerUid = _verifiedAccess.value.firebaseUid
        viewModelScope.launch {
            _isMembersBusy.value = true
            try {
                syncRepo.updateMemberAccess(
                    targetUid = targetUid,
                    newRole = safeRole,
                    newStatus = MembershipStatus.SUSPENDED,
                    actingOwnerUid = ownerUid,
                    actingOwnerName = owner.name
                ).getOrThrow()
                _messages.emit(UiMessage.Info("تم تعليق عضوية المستخدم وإيقاف وصوله للمتجر"))
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر تعليق العضوية"))
            } finally {
                _isMembersBusy.value = false
            }
        }
    }

    fun reactivateStoreMember(targetUid: String, role: StoreRole = StoreRole.STAFF) {
        val owner = requireCloudOwnerForFirebase("إعادة تفعيل عضويات السحابة") ?: return
        val safeRole = if (role == StoreRole.OWNER) StoreRole.STAFF else role
        val ownerUid = _verifiedAccess.value.firebaseUid
        viewModelScope.launch {
            _isMembersBusy.value = true
            try {
                syncRepo.updateMemberAccess(
                    targetUid = targetUid,
                    newRole = safeRole,
                    newStatus = MembershipStatus.APPROVED,
                    actingOwnerUid = ownerUid,
                    actingOwnerName = owner.name
                ).getOrThrow()
                _messages.emit(UiMessage.Info("تمت إعادة تفعيل العضو بدور: ${safeRole.arabicLabel}"))
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر إعادة تفعيل العضوية"))
            } finally {
                _isMembersBusy.value = false
            }
        }
    }

    fun changeStoreMemberRole(targetUid: String, newRole: StoreRole) {
        val owner = requireCloudOwnerForFirebase("تغيير أدوار أعضاء السحابة") ?: return
        if (newRole == StoreRole.OWNER) {
            emitError("يوجد مالك رئيسي واحد فقط للمتجر ولا يمكن ترقية أي مستخدم لدور Owner.")
            return
        }
        val currentStatus = _storeMembers.value.firstOrNull { it.uid == targetUid }
            ?.let { MembershipStatus.fromWire(it.status) } ?: MembershipStatus.APPROVED
        val ownerUid = _verifiedAccess.value.firebaseUid
        viewModelScope.launch {
            _isMembersBusy.value = true
            try {
                syncRepo.updateMemberAccess(
                    targetUid = targetUid,
                    newRole = newRole,
                    newStatus = currentStatus,
                    actingOwnerUid = ownerUid,
                    actingOwnerName = owner.name
                ).getOrThrow()
                _messages.emit(UiMessage.Info("تم تحديث دور العضو إلى: ${newRole.arabicLabel}"))
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر تغيير الدور"))
            } finally {
                _isMembersBusy.value = false
            }
        }
    }

    fun recoverPassword(
        identifier: String,
        newPassword: String,
        ownerVerifyPin: String?,
        googleEmail: String?,
        onSuccess: () -> Unit = {}
    ) {
        val cleanId = identifier.trim()
        val pinAttempt = ownerVerifyPin?.trim().orEmpty()
        if (cleanId.isBlank() || newPassword.length < 4 || pinAttempt.isBlank()) {
            emitError("يرجى إدخال اسم الحساب، كلمة المرور الجديدة (4+ أحرف)، ورمز PIN المالك للموافقة.")
            return
        }
        viewModelScope.launch {
            try {
                val allStaff = uiState.value.staffUsers
                val owner = allStaff.firstOrNull {
                    it.role == StaffRole.OWNER && it.isActive && it.approvalStatus == ApprovalStatus.APPROVED
                } ?: error("لا يوجد حساب مالك مفعّل محلياً.")
                val target = allStaff.firstOrNull {
                    it.name.equals(cleanId, ignoreCase = true) ||
                        it.loginIdentifier.equals(cleanId, ignoreCase = true)
                } ?: error("لم يتم العثور على حساب مطابق لهذا الاسم.")
                repo.resetStaffPasswordByOwnerOffline(
                    targetStaffId = target.id,
                    newPassword = newPassword,
                    ownerPin = pinAttempt,
                    actingStaff = owner
                )
                _loginError.value = null
                _loginInfoMessage.value = "تم تحديث كلمة مرور (${target.name}) محلياً بنجاح. يمكنك تسجيل الدخول الآن."
                _messages.emit(UiMessage.Info("تم تحديث كلمة مرور ${target.name} بنجاح"))
                onSuccess()
            } catch (e: Exception) {
                emitError(e.localizedMessage ?: "تعذر إعادة تعيين كلمة المرور")
            }
        }
    }

    fun resetStaffPasswordByOwner(
        targetStaffId: Long,
        newPassword: String,
        ownerPin: String,
        onSuccess: () -> Unit = {}
    ) {
        val owner = requireVerifiedOwner("إعادة تعيين كلمة مرور موظف") ?: return
        viewModelScope.launch {
            runAction("تمت إعادة تعيين كلمة المرور بنجاح") {
                repo.resetStaffPasswordByOwnerOffline(targetStaffId, newPassword, ownerPin, owner)
                onSuccess()
            }
        }
    }

    fun setBiometricUnlockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setBiometricUnlockEnabled(enabled)
            _messages.emit(
                UiMessage.Info(
                    if (enabled) "تم تفعيل فتح التطبيق ببصمة الجهاز"
                    else "تم إيقاف فتح التطبيق بالبصمة"
                )
            )
        }
    }

    fun unlockWithBiometricSuccess(targetStaffId: Long? = null) {
        viewModelScope.launch {
            val staffList = uiState.value.staffUsers
                .filter { it.isActive && it.approvalStatus == ApprovalStatus.APPROVED }
            val candidateId = targetStaffId ?: lastUnlockedStaffId.value
            val matched = (candidateId?.let { id -> staffList.firstOrNull { it.id == id } })
                ?: staffList.firstOrNull { it.role == StaffRole.OWNER }
                ?: staffList.firstOrNull()
            if (matched == null) {
                _loginError.value = "لا يوجد حساب محلي نشط للفتح بالبصمة."
                return@launch
            }
            _pinError.value = null
            _loginError.value = null
            _loginInfoMessage.value = null
            prefsRepo.setActiveStaffId(matched.id)
            _loginWelcomeMessage.value = "أهلاً بعودتك، ${matched.name}!"
            scheduleInstantDeviceSave("فتح التطبيق ببصمة الجهاز (${matched.name})")
        }
    }

    fun enterGuestMode() {
        _isGuestSession.value = false
        _loginInfoMessage.value = null
        _loginError.value = "وضع الضيف معطل لأسباب أمنية — يرجى تسجيل الدخول بحسابك المحلي أو إنشاء حساب المالك."
        _loginShakeTick.value++
    }

    fun exitGuestMode() {
        _isGuestSession.value = false
        viewModelScope.launch { prefsRepo.setGuestSession(false) }
    }

    fun consumeWelcomeMessage() { _loginWelcomeMessage.value = null }
    fun clearLoginError() {
        _loginError.value = null
        _loginInfoMessage.value = null
    }

    fun lockStaffSession() {
        _isGuestSession.value = false
        viewModelScope.launch {
            _pinError.value = null
            _loginError.value = null
            _loginInfoMessage.value = null
            prefsRepo.setGuestSession(false)
            prefsRepo.setAppLocked(true)
        }
    }

    fun switchAccountSignOut() {
        _isGuestSession.value = false
        viewModelScope.launch {
            _pinError.value = null
            _loginError.value = null
            _loginInfoMessage.value = null
            prefsRepo.setGuestSession(false)
            prefsRepo.setAppLocked(true)
            prefsRepo.setActiveStaffId(null)
        }
    }

    // Inventory & Multi-Unit & Pricing
    fun saveProduct(
        productId: Long?,
        name: String,
        category: String,
        barcode: String,
        costPrice: Double,
        sellingPrice: Double,
        quantity: Double,
        minStockLevel: Double,
        sku: String = "",
        imageUri: String = "",
        baseUnit: String = MeasureUnit.PIECE,
        wholesalePrice: Double = sellingPrice,
        minSellingPrice: Double = costPrice,
        defaultSupplierName: String = ""
    ) {
        val staff = requireWriteAccess() ?: return
        if (!staff.canManageInventory) {
            emitError("ليس لديك صلاحية تعديل المخزون")
            return
        }
        val canEditExisting = staff.role == StaffRole.OWNER ||
            staff.role == StaffRole.ACCOUNTANT ||
            staff.canEditPrices
        if (productId != null && !canEditExisting) {
            emitError("تعديل أسعار أو تفاصيل الأصناف الحالية متاح للمالك أو المحاسب أو من لديه صلاحية تعديل الأسعار فقط")
            return
        }
        viewModelScope.launch {
            runAction("تم حفظ بيانات الصنف") {
                repo.saveProduct(
                    productId, name, category, barcode, costPrice, sellingPrice, quantity, minStockLevel, staff,
                    sku, imageUri, baseUnit, wholesalePrice, minSellingPrice, defaultSupplierName
                )
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun addCustomCategory(categoryName: String) {
        val clean = categoryName.trim()
        if (clean.isEmpty()) {
            emitError("يرجى كتابة اسم التصنيف")
            return
        }
        val staff = requireWriteAccess() ?: return
        if (!staff.canManageInventory && !staff.canManageSettings && staff.role != StaffRole.OWNER) {
            emitError("إضافة التصنيفات متاحة للمدير أو مسؤول المخزون")
            return
        }
        viewModelScope.launch {
            runAction("تمت إضافة التصنيف: $clean") {
                prefsRepo.addCustomCategory(clean)
            }
        }
    }

    fun removeCustomCategory(categoryName: String) {
        val staff = requireAdminOrOwner() ?: return
        if (staff.role != StaffRole.OWNER && !staff.canManageSettings) {
            emitError("حذف التصنيفات الإضافية متاح للمالك فقط")
            return
        }
        viewModelScope.launch {
            runAction("تمت إزالة التصنيف الإضافي: $categoryName") {
                prefsRepo.removeCustomCategory(categoryName)
            }
        }
    }

    fun importSplashWelcomeAudio(context: Context, sourceUri: Uri) {
        val staff = requireAdminOrOwner() ?: return
        if (staff.role != StaffRole.OWNER && !staff.canManageSettings) {
            emitError("تغيير صوت الترحيب متاح للمالك فقط")
            return
        }
        viewModelScope.launch {
            runAction("تم حفظ المقطع الصوتي الترحيبي لشاشة البداية بنجاح") {
                val destPath = withContext(Dispatchers.IO) {
                    val audioDir = java.io.File(context.filesDir, "audio").apply { mkdirs() }
                    val destFile = java.io.File(audioDir, "mamo_splash_welcome_human.audio")
                    context.contentResolver.openInputStream(sourceUri)?.use { input ->
                        destFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    } ?: error("تعذر قراءة الملف الصوتي المختار")
                    destFile.absolutePath
                }
                prefsRepo.setSplashWelcomeAudioUri(destPath)
                prefsRepo.setSplashAudioMuted(false)
            }
        }
    }

    fun clearSplashWelcomeAudio() {
        val staff = requireAdminOrOwner() ?: return
        if (staff.role != StaffRole.OWNER && !staff.canManageSettings) {
            emitError("تعديل صوت الترحيب متاح للمالك فقط")
            return
        }
        viewModelScope.launch {
            runAction("تمت إزالة المقطع الصوتي المخصص وإبقاء موسيقى الترحيب") {
                val existing = splashWelcomeAudioUri.value
                if (!existing.isNullOrBlank()) {
                    withContext(Dispatchers.IO) {
                        runCatching { java.io.File(existing).delete() }
                    }
                }
                prefsRepo.setSplashWelcomeAudioUri(null)
            }
        }
    }

    fun setSplashAudioMuted(muted: Boolean) {
        viewModelScope.launch {
            prefsRepo.setSplashAudioMuted(muted)
        }
    }

    fun saveProductUnit(
        unitId: Long?,
        productId: Long,
        unitName: String,
        conversionToBase: Double,
        sellingPrice: Double,
        wholesalePrice: Double,
        barcode: String
    ) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction("تم حفظ وحدة القياس للصنف") {
                repo.saveProductUnit(unitId, productId, unitName, conversionToBase, sellingPrice, wholesalePrice, barcode, staff)
            }
        }
    }

    fun deleteProductUnit(unitId: Long) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction("تم حذف وحدة القياس") { repo.deleteProductUnit(unitId, staff) }
        }
    }

    fun saveCustomerSpecialPrice(partyId: Long, productId: Long, specialPrice: Double, minQty: Double) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction("تم حفظ السعر الخاص للعميل") {
                repo.saveCustomerSpecialPrice(partyId, productId, specialPrice, minQty, staff)
            }
        }
    }

    suspend fun resolveProductPriceForLine(
        productId: Long,
        unitName: String,
        pricingTier: String,
        partyId: Long?,
        requestedQuantity: Double = 1.0
    ): ResolvedPriceQuote = repo.resolveProductPriceForLine(productId, unitName, pricingTier, partyId, requestedQuantity)

    fun adjustStock(productId: Long, newQuantity: Double, reason: String) {
        val staff = requireWriteAccess() ?: return
        viewModelScope.launch {
            runAction("تم تسجيل الجرد وتعديل الكمية") {
                repo.adjustProductStock(productId, newQuantity, reason, staff)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun writeOffDamagedStock(productId: Long, damagedBaseQty: Double, reason: String) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction("تم شطب البضاعة التالفة وتسجيل القيد المحاسبي") {
                repo.writeOffDamagedStock(productId, damagedBaseQty, reason, staff)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun submitStockCount(productId: Long, countedQty: Double, notes: String) {
        val staff = requireWriteAccess() ?: return
        viewModelScope.launch {
            runAction("تم تسجيل الجرد الفعلي وبانتظار اعتماد المدير") {
                repo.submitStockCount(productId, countedQty, notes, staff)
            }
        }
    }

    fun submitUnitStockCount(
        productId: Long,
        countedUnitQty: Double,
        unitName: String,
        conversionFactor: Double,
        notes: String
    ) {
        val staff = requireWriteAccess() ?: return
        val factor = if (conversionFactor > 0.0) conversionFactor else 1.0
        val baseCounted = AccountingEngine.roundQty(countedUnitQty * factor)
        viewModelScope.launch {
            runAction("تم تسجيل الجرد الفعلي بالوحدة ($unitName) وبانتظار اعتماد المدير") {
                repo.submitStockCount(
                    productId = productId,
                    countedQty = baseCounted,
                    notes = notes,
                    actingStaff = staff,
                    unitName = unitName,
                    conversionFactor = factor,
                    countedUnitQty = countedUnitQty
                )
            }
        }
    }

    fun approveStockCount(stockCountId: Long) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction("تم اعتماد تسوية الجرد وتحديث المخزون") {
                repo.approveStockCount(stockCountId, staff)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    // Parties & Debts
    fun saveParty(
        partyId: Long?,
        partyType: String,
        name: String,
        phone: String,
        address: String = "",
        openingBalance: Double = 0.0,
        notes: String = ""
    ) {
        val staff = requireWriteAccess() ?: return
        viewModelScope.launch {
            runAction("تم حفظ البيانات بنجاح") {
                repo.saveParty(partyId, partyType, name, phone, staff, address, openingBalance, notes)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun writeOffBadDebt(partyId: Long, amount: Double, reason: String) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction("تم شطب الدين المعدوم وترحيل القيد المحاسبي") {
                repo.writeOffBadDebt(partyId, amount, reason, staff)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    // Sales, Purchases & Returns
    fun postSaleInvoice(
        lines: List<InvoiceLineDraft>,
        invoiceDiscount: Double,
        paymentMethod: String,
        paidAmount: Double,
        partyId: Long?,
        customerName: String,
        customerPhone: String,
        notes: String,
        dueDateMs: Long?,
        accountId: Long = 1L,
        saleDateMs: Long = System.currentTimeMillis(),
        onError: (String) -> Unit = {},
        onSuccess: () -> Unit = {}
    ) {
        val staff = requireWriteAccess(onError) ?: return
        if (_isPostingInvoice.value) {
            onError("جاري حفظ الفاتورة الآن — تم منع التكرار")
            return
        }
        val requestId = UUID.randomUUID().toString()
        viewModelScope.launch {
            invoiceSubmitMutex.withLock {
                _isPostingInvoice.value = true
                try {
                    runAction("تم اعتماد فاتورة البيع وتحديث المخزون والصندوق", onError = onError) {
                        repo.postSaleInvoice(
                            lines = lines,
                            invoiceDiscount = invoiceDiscount,
                            paymentMethod = paymentMethod,
                            paidAmountInput = paidAmount,
                            partyId = partyId,
                            customerName = customerName,
                            customerPhone = customerPhone,
                            notes = notes,
                            dueDateMs = dueDateMs,
                            actingStaff = staff,
                            accountId = accountId,
                            saleDateMs = saleDateMs,
                            clientRequestId = requestId
                        )
                        onSuccess()
                        launch { autoSyncIfEnabled() }
                    }
                } finally {
                    _isPostingInvoice.value = false
                }
            }
        }
    }

    fun editSaleInvoice(
        invoiceId: Long,
        lines: List<InvoiceLineDraft>,
        invoiceDiscount: Double,
        paymentMethod: String,
        paidAmount: Double,
        customerName: String,
        customerPhone: String,
        notes: String,
        dueDateMs: Long?,
        saleDateMs: Long = 0L,
        onError: (String) -> Unit = {},
        onSuccess: () -> Unit = {}
    ) {
        val staff = requireAdminOrOwner(onError) ?: return
        if (!staff.canCancelInvoices) {
            val msg = "صلاحية تعديل الفواتير المعتمدة لـ Owner و Admin فقط"
            emitError(msg)
            onError(msg)
            return
        }
        viewModelScope.launch {
            runAction("تم تعديل الفاتورة وتحديث القيود المحاسبية", onError = onError) {
                repo.editSaleInvoice(
                    invoiceId = invoiceId,
                    newLines = lines,
                    newDiscount = invoiceDiscount,
                    newPaymentMethod = paymentMethod,
                    newPaidAmount = paidAmount,
                    newCustomerName = customerName,
                    newCustomerPhone = customerPhone,
                    newNotes = notes,
                    newDueDateMs = dueDateMs,
                    actingStaff = staff,
                    newSaleDateMs = saleDateMs
                )
                onSuccess()
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun cancelInvoice(invoiceId: Long, reason: String) {
        val staff = requireAdminOrOwner() ?: return
        if (!staff.canCancelInvoices) {
            emitError("ليس لديك صلاحية إلغاء الفواتير")
            return
        }
        viewModelScope.launch {
            runAction("تم إلغاء الفاتورة بقيد عكسي وتصحيح المخزون والصندوق") {
                repo.cancelInvoice(invoiceId, reason.ifBlank { "إلغاء فاتورة" }, staff)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun postPurchaseInvoice(
        lines: List<InvoiceLineDraft>,
        invoiceDiscount: Double,
        paymentMethod: String,
        paidAmount: Double,
        partyId: Long?,
        supplierName: String,
        supplierPhone: String,
        notes: String,
        dueDateMs: Long?,
        purchaseDateMs: Long,
        extraCosts: Double = 0.0,
        accountId: Long = 1L,
        sourceOcrHash: String = "",
        onError: (String) -> Unit = {},
        onSuccess: () -> Unit = {}
    ) {
        val staff = requireWriteAccess(onError) ?: return
        if (_isPostingInvoice.value) {
            onError("جاري حفظ فاتورة الشراء الآن — تم منع التكرار")
            return
        }
        val requestId = UUID.randomUUID().toString()
        viewModelScope.launch {
            invoiceSubmitMutex.withLock {
                _isPostingInvoice.value = true
                try {
                    runAction("تم اعتماد فاتورة الشراء وتحديث متوسط التكلفة والمخزون", onError = onError) {
                        repo.postPurchaseInvoice(
                            lines = lines,
                            invoiceDiscount = invoiceDiscount,
                            paymentMethod = paymentMethod,
                            paidAmountInput = paidAmount,
                            partyId = partyId,
                            supplierName = supplierName,
                            supplierPhone = supplierPhone,
                            notes = notes,
                            dueDateMs = dueDateMs,
                            purchaseDateMs = purchaseDateMs,
                            actingStaff = staff,
                            extraCosts = extraCosts,
                            accountId = accountId,
                            sourceOcrHash = sourceOcrHash,
                            clientRequestId = requestId
                        )
                        onSuccess()
                        launch { autoSyncIfEnabled() }
                    }
                } finally {
                    _isPostingInvoice.value = false
                }
            }
        }
    }

    fun postSaleReturn(
        originalInvoiceId: Long,
        productId: Long,
        unitName: String,
        conversionFactor: Double,
        returnedQty: Double,
        refundCashAmount: Double,
        reason: String,
        accountId: Long = 1L
    ) {
        val staff = requireWriteAccess() ?: return
        viewModelScope.launch {
            runAction("تم اعتماد مرتجع المبيعات وتحديث المخزون والصندوق") {
                repo.postSaleReturn(originalInvoiceId, productId, unitName, conversionFactor, returnedQty, refundCashAmount, reason, staff, accountId)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun postPurchaseReturn(
        originalInvoiceId: Long,
        productId: Long,
        unitName: String,
        conversionFactor: Double,
        returnedQty: Double,
        refundCashAmount: Double,
        reason: String,
        accountId: Long = 1L
    ) {
        val staff = requireWriteAccess() ?: return
        viewModelScope.launch {
            runAction("تم اعتماد مرتجع المشتريات وتحديث الذمة والمخزون") {
                repo.postPurchaseReturn(originalInvoiceId, productId, unitName, conversionFactor, returnedQty, refundCashAmount, reason, staff, accountId)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    // Cash Accounts, Expenses, Closings & Periods
    fun recordExpense(
        category: String,
        amount: Double,
        description: String,
        paymentMethod: String,
        expenseDateMs: Long,
        receiptImageUri: String = "",
        accountId: Long = 1L
    ) {
        val staff = requireWriteAccess() ?: return
        viewModelScope.launch {
            runAction("تم تسجيل المصروف بنجاح") {
                repo.recordExpense(category, amount, description, paymentMethod, expenseDateMs, staff, receiptImageUri, accountId)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun recordCashMovement(txType: String, amount: Double, description: String, accountId: Long = 1L) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction("تم ترحيل الحركة المالية للصندوق") {
                repo.recordCashMovement(txType, amount, description, staff, accountId)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun saveCashAccount(name: String, accountType: String) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction("تم إضافة الحساب المالي بنجاح") { repo.saveCashAccount(name, accountType, staff) }
        }
    }

    fun transferBetweenCashAccounts(fromAccountId: Long, toAccountId: Long, amount: Double, notes: String) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction("تم تنفيذ التحويل بين الحسابات") {
                repo.transferBetweenCashAccounts(fromAccountId, toAccountId, amount, notes, staff)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun closeCashboxDay(accountId: Long, actualCountedBalance: Double, notes: String, lockPeriod: Boolean) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction("تم إغلاق الصندوق اليومي وترحيل فروقات التسوية") {
                repo.closeCashboxDay(accountId, actualCountedBalance, notes, lockPeriod, staff)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun createOrCloseAccountingPeriod(name: String, startMs: Long, endMs: Long, closeNow: Boolean) {
        val staff = requireAdminOrOwner() ?: return
        viewModelScope.launch {
            runAction(if (closeNow) "تم إقفال الفترة المحاسبية" else "تم فتح الفترة المحاسبية") {
                repo.createOrCloseAccountingPeriod(name, startMs, endMs, closeNow, staff)
            }
        }
    }

    fun recordDebtPayment(partyId: Long, amount: Double, notes: String, accountId: Long = 1L) {
        val staff = requireWriteAccess() ?: return
        viewModelScope.launch {
            runAction("تم تسجيل الدفعة وتحديث الذمة المالية والصندوق") {
                repo.recordDebtPayment(partyId, amount, notes, staff, accountId)
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun updateStoreSettings(settings: StoreSettingsEntity) {
        val staff = requireVerifiedOwner("تعديل إعدادات المتجر") ?: return
        viewModelScope.launch {
            runAction("تم حفظ إعدادات المتجر") {
                repo.updateStoreSettings(settings, staff)
                if (backupAndCloudPrefs.value.firebaseCloudEnabled && _verifiedAccess.value.isVerifiedOwner) {
                    runCatching { syncRepo.upsertStoreProfile(settings) }
                }
                launch { autoSyncIfEnabled() }
            }
        }
    }

    fun saveStaffUser(
        existingId: Long?,
        name: String,
        role: String,
        pin: String?,
        canViewProfits: Boolean,
        canCancelInvoices: Boolean,
        canManageInventory: Boolean,
        canManageExpenses: Boolean,
        canManageSettings: Boolean,
        isActive: Boolean,
        canEditPrices: Boolean = role == StaffRole.OWNER || role == StaffRole.ACCOUNTANT,
        canWithdrawDeposit: Boolean = role == StaffRole.OWNER || role == StaffRole.ACCOUNTANT,
        canApproveStocktake: Boolean = role == StaffRole.OWNER,
        loginIdentifier: String = ""
    ) {
        val staff = requireVerifiedOwner("إدارة المستخدمين") ?: return
        viewModelScope.launch {
            runAction("تم تحديث بيانات الموظف والصلاحيات") {
                val saved = repo.addOrUpdateStaffUser(
                    existingId, name, role, pin,
                    canViewProfits, canCancelInvoices, canManageInventory,
                    canManageExpenses, canManageSettings, isActive, staff,
                    canEditPrices, canWithdrawDeposit, canApproveStocktake,
                    loginIdentifier = loginIdentifier
                )
                prefsRepo.bindAccountIdentifier(saved.name, saved.id)
                if (saved.loginIdentifier.isNotBlank()) {
                    prefsRepo.bindAccountIdentifier(saved.loginIdentifier, saved.id)
                }
                launch { autoSyncIfEnabled() }
            }
        }
    }

    // Barcode Scanner & Purchase OCR
    fun scanBarcodeFromImageUri(context: Context, uri: Uri, onBarcodeFound: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val (bmp, _) = InvoiceOcrParser.loadBitmapFromUri(context, uri)
                if (bmp == null) {
                    _messages.emit(UiMessage.Error("تعذر قراءة الصورة لقراءة الباركود"))
                    return@launch
                }
                val codes = InvoiceOcrParser.scanBarcodesFromBitmap(bmp)
                if (codes.isEmpty()) {
                    _messages.emit(UiMessage.Error("لم يتم العثور على باركود واضح في الصورة"))
                } else {
                    onBarcodeFound(codes.first())
                }
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر مسح الباركود"))
            }
        }
    }

    fun parsePurchaseOcrUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isOcrParsing.value = true
            try {
                val draft = InvoiceOcrParser.parsePurchaseInvoiceUri(
                    context = context,
                    uri = uri,
                    existingProducts = uiState.value.products,
                    groqService = groqAiService
                )
                _ocrDraft.value = draft
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر تحليل ملف الفاتورة"))
            } finally {
                _isOcrParsing.value = false
            }
        }
    }

    fun clearOcrDraft() {
        _ocrDraft.value = null
    }

    fun exportBarcodeLabelsPdf(context: Context, products: List<ProductEntity>) {
        if (products.isEmpty()) {
            emitError("لا توجد أصناف لطباعة ملصقات الباركود")
            return
        }
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    BarcodeLabelHelper.generateLabelsPdfFile(context, products, uiState.value.settings)
                }
                ExportAndShareHelper.shareFile(context, file, "application/pdf", "مشاركة ملصقات الباركود PDF")
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر إنشاء ملف الباركود"))
            }
        }
    }

    // Cloud Sync & Backups (Optional Firebase + SQLite-First)
    fun syncCloudNow() {
        if (!backupAndCloudPrefs.value.firebaseCloudEnabled) {
            emitError("المزامنة السحابية معطلة حالياً. فعّل Firebase من «إدارة الاتصال السحابي» للمزامنة.")
            return
        }
        val access = _verifiedAccess.value
        if (!access.canAccessStoreData) {
            emitError("يرجى تسجيل الدخول بحساب Google المعتمد للمزامنة السحابية.")
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val res = syncNowInternal()
                _messages.emit(
                    UiMessage.Info(
                        "تمت مزامنة المتجر الموحّد: ${res.syncedInvoices} فواتير، ${res.syncedProducts} أصناف، ${res.syncedLedgerEntries} قيود (${res.batchCommits} دفعات)"
                    )
                )
            } catch (e: Exception) {
                Log.w("MamoSync", "Sync failed: ${e.message}", e)
                prefsRepo.recordCloudSyncResult(false, errorMessage = e.localizedMessage ?: "تعذر المزامنة")
                _messages.emit(UiMessage.Error("تعذر المزامنة الآن (العمل محفوظ محلياً): ${e.localizedMessage}"))
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun runEconomicalDeltaSyncNow() {
        if (!backupAndCloudPrefs.value.firebaseCloudEnabled) {
            emitError("المزامنة السحابية معطلة حالياً. التطبيق يعمل 100% محلياً عبر SQLite.")
            return
        }
        val access = _verifiedAccess.value
        if (!access.canAccessStoreData) {
            emitError("المزامنة متاحة للأعضاء المعتمدين بحساب Google في المتجر فقط.")
            return
        }
        if (!isOnline.value) {
            usageTracker?.recordOfflineQueued(1L)
            emitError("الجهاز غير متصل بالإنترنت — محفوظ محلياً وسيتم التزامن تلقائياً عند العودة.")
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val pulled = syncOpsMutex.withLock {
                    if (access.canWriteOperationalData) {
                        val up = syncRepo.syncAllUnsyncedFromRoom(
                            dao = repo.dao,
                            ultimateDao = repo.uDao,
                            isOwner = access.isVerifiedOwner,
                            isAdminOrOwner = access.isAdminOrOwner
                        ).getOrThrow()
                        _lastSyncSummary.value = up
                    }
                    runIncrementalDeltaPullLocked(forceSettings = false)
                }
                prefsRepo.recordCloudSyncResult(true)
                _messages.emit(
                    UiMessage.Info("اكتملت مزامنة دلتا الاقتصادية (تم تحديث $pulled سجل متغير فقط).")
                )
            } catch (e: Exception) {
                prefsRepo.recordCloudSyncResult(false, errorMessage = e.localizedMessage ?: "تعذر إتمام مزامنة دلتا")
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر إتمام مزامنة دلتا"))
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun resetTodayFirestoreUsage() {
        usageTracker?.resetToday()
        viewModelScope.launch {
            _messages.emit(UiMessage.Info("تم تصفير عداد إحصائيات Firestore لليوم."))
        }
    }

    private suspend fun syncNowInternal(): CloudSyncSummary = syncOpsMutex.withLock {
        if (!backupAndCloudPrefs.value.firebaseCloudEnabled) {
            throw IllegalStateException("المزامنة السحابية Firebase موقوفة حالياً.")
        }
        val access = _verifiedAccess.value
        if (!access.canAccessStoreData) {
            throw IllegalStateException("العضوية السحابية غير معتمدة للمزامنة.")
        }
        if (!isOnline.value) {
            usageTracker?.recordOfflineQueued(1L)
            throw IllegalStateException("أنت الآن في وضع الأوفلاين — تم حفظ جميع العمليات محلياً في الهاتف.")
        }
        val uploadSummary = if (access.canWriteOperationalData) {
            syncRepo.syncAllUnsyncedFromRoom(
                dao = repo.dao,
                ultimateDao = repo.uDao,
                isOwner = access.isVerifiedOwner,
                isAdminOrOwner = access.isAdminOrOwner
            ).getOrThrow()
        } else {
            CloudSyncSummary()
        }
        runIncrementalDeltaPullLocked(forceSettings = false)
        _lastSyncSummary.value = uploadSummary
        prefsRepo.recordCloudSyncResult(true)
        uploadSummary
    }

    private suspend fun autoSyncIfEnabled() {
        if (!backupAndCloudPrefs.value.firebaseCloudEnabled) return
        val access = _verifiedAccess.value
        if (uiState.value.settings.autoBackupEnabled && access.canWriteOperationalData) {
            if (!isOnline.value) {
                usageTracker?.recordOfflineQueued(1L)
                return
            }
            try {
                syncNowInternal()
            } catch (e: Exception) {
                usageTracker?.recordOfflineQueued(1L)
                prefsRepo.recordCloudSyncResult(false, errorMessage = e.localizedMessage ?: e.message)
                Log.w("MamoSync", "Deferred offline sync pending: ${e.message}")
            }
        }
    }

    fun exportJsonToUri(
        context: Context,
        uri: Uri,
        passphrase: String? = null,
        compressGzip: Boolean = false
    ) {
        val staff = uiState.value.activeStaff
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    if (staff != null) {
                        repo.exportBackupBytes(compressGzip, passphrase, staff).first
                    } else {
                        val plain = repo.exportJsonBackup().toByteArray(Charsets.UTF_8)
                        if (compressGzip) AccountingEngine.compressGzip(plain) else plain
                    }
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: error("تعذر فتح ملف التصدير")
                }
                val isEnc = !passphrase.isNullOrBlank() && passphrase.trim().length >= 4
                val infoMsg = when {
                    compressGzip && isEnc -> "تم تصدير النسخة المضغوطة GZIP والمشفرة AES-256 بنجاح"
                    compressGzip -> "تم تصدير النسخة الاحتياطية المضغوطة GZIP بنجاح"
                    isEnc -> "تم تصدير النسخة الاحتياطية المشفرة AES-256 بنجاح"
                    else -> "تم تصدير النسخة الاحتياطية JSON بنجاح"
                }
                _messages.emit(UiMessage.Info(infoMsg))
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "فشل تصدير النسخة الاحتياطية"))
            }
        }
    }

    fun importJsonFromUri(context: Context, uri: Uri, passphrase: String? = null) {
        val staff = requireVerifiedOwner("استعادة النسخة الاحتياطية") ?: return
        viewModelScope.launch {
            try {
                val rawBytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("تعذر قراءة الملف")
                }
                repo.importBackupBytes(rawBytes, passphrase, staff)
                scheduleInstantDeviceSave("استعادة نسخة احتياطية")
                _messages.emit(UiMessage.Info("تمت استعادة النسخة الاحتياطية والتحقق من سلامتها بنجاح"))
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "ملف النسخة الاحتياطية غير صالح"))
            }
        }
    }

    fun refreshDeviceBackupStatus(context: Context) {
        val current = _deviceBackupStatus.value
        val activeStaff = uiState.value.activeStaff
        val email = runCatching { Firebase.auth.currentUser?.email }.getOrNull()
        _deviceBackupStatus.value = DeviceLocalBackupManager.inspectStatus(
            context = context,
            sharedDocumentsSaved = current.sharedDocumentsSaved,
            lastTriggerReason = current.lastTriggerReason,
            staff = activeStaff,
            googleEmail = email
        )
        _accountVaults.value = DeviceLocalBackupManager.listAllAccountVaults(context)
    }

    fun backupNowToDeviceStorage(context: Context) {
        val staff = uiState.value.activeStaff
        val email = runCatching { Firebase.auth.currentUser?.email }.getOrNull()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val status = autoPersistMutex.withLock {
                    DeviceLocalBackupManager.persistInstantDeviceSnapshot(
                        context = context,
                        repo = repo,
                        triggerReason = "حفظ محلي فوري للحساب على الجهاز",
                        staff = staff,
                        googleEmail = email,
                        localOnlyMode = localOnlyStorageMode.value
                    )
                }
                _deviceBackupStatus.value = status
                _accountVaults.value = DeviceLocalBackupManager.listAllAccountVaults(context)
                if (staff != null) {
                    val plain = repo.exportJsonBackup()
                    val checksum = AccountingEngine.sha256Hex(plain)
                    repo.recordAutoBackupResult(
                        fileName = "${status.activeAccountKey}.mamo.gz",
                        isEncrypted = false,
                        checksumSha256 = checksum,
                        recordCount = uiState.value.products.size + uiState.value.invoices.size,
                        status = "SUCCESS",
                        notes = status.locationLabel,
                        createdBy = staff.name
                    )
                }
                val extra = if (status.sharedDocumentsSaved) " ومجلد المستندات" else ""
                _messages.emit(
                    UiMessage.Info("تم حفظ بيانات وفواتير (${status.activeAccountLabel}) في ذاكرة الجهاز${extra} (${status.activeVaultTotalBytes} بايت)")
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر الحفظ الفوري في ذاكرة الجهاز"))
            }
        }
    }

    fun restoreFromDeviceSnapshot(context: Context) {
        val staff = requireVerifiedOwner("استعادة النسخة الاحتياطية") ?: return
        viewModelScope.launch {
            try {
                val email = _verifiedAccess.value.firebaseEmail.ifBlank { null }
                val accountKey = DeviceLocalBackupManager.resolveAccountVaultKey(staff, email)
                val bytes = DeviceLocalBackupManager.readAccountVaultSnapshotBytes(context, accountKey)
                    ?: DeviceLocalBackupManager.readLatestInternalSnapshotBytes(context)
                    ?: throw IllegalStateException("لا توجد نسخة محفوظة في ذاكرة التطبيق حالياً")
                repo.importBackupBytes(bytes, null, staff)
                refreshDeviceBackupStatus(context)
                _messages.emit(UiMessage.Info("تمت استعادة المبيعات والفواتير والبيانات من خزينة الجهاز بنجاح"))
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر استعادة النسخة من ذاكرة الجهاز"))
            }
        }
    }

    fun restoreFromAccountVault(context: Context, accountKey: String) {
        val staff = requireVerifiedOwner("استعادة خزينة الحسابات") ?: return
        viewModelScope.launch {
            try {
                val bytes = DeviceLocalBackupManager.readAccountVaultSnapshotBytes(context, accountKey)
                    ?: throw IllegalStateException("خزينة الحساب ($accountKey) فارغة أو غير موجودة")
                repo.importBackupBytes(bytes, null, staff)
                refreshDeviceBackupStatus(context)
                _messages.emit(UiMessage.Info("تمت استعادة البيانات من خزينة ($accountKey) على الجهاز بنجاح"))
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر استعادة خزينة الحساب"))
            }
        }
    }

    private fun scheduleInstantDeviceSave(reason: String) {
        val activeStaff = uiState.value.activeStaff
        val email = runCatching { Firebase.auth.currentUser?.email }.getOrNull()
        val localOnly = localOnlyStorageMode.value
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repo.checkpointDatabaseWal() }
            val ctx = appContext ?: return@launch
            runCatching {
                autoPersistMutex.withLock {
                    _deviceBackupStatus.value = DeviceLocalBackupManager.persistInstantDeviceSnapshot(
                        context = ctx,
                        repo = repo,
                        triggerReason = reason,
                        staff = activeStaff,
                        googleEmail = email,
                        localOnlyMode = localOnly
                    )
                    _accountVaults.value = DeviceLocalBackupManager.listAllAccountVaults(ctx)
                }
            }
        }
    }

    fun runDailyAutoBackupCheck(context: Context) {
        val settings = uiState.value.settings
        val staff = uiState.value.activeStaff ?: return
        if (!settings.autoBackupEnabled) return
        val intervalMs = settings.autoBackupIntervalHours.coerceAtLeast(1) * 3_600_000L
        val now = System.currentTimeMillis()
        if (now - settings.lastAutoBackupAtMs < intervalMs) {
            refreshDeviceBackupStatus(context)
            return
        }
        val email = runCatching { Firebase.auth.currentUser?.email }.getOrNull()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val status = autoPersistMutex.withLock {
                    DeviceLocalBackupManager.persistInstantDeviceSnapshot(
                        context = context,
                        repo = repo,
                        triggerReason = "نسخ تلقائي يومي في خزينة الجهاز",
                        staff = staff,
                        googleEmail = email,
                        localOnlyMode = localOnlyStorageMode.value
                    )
                }
                _deviceBackupStatus.value = status
                _accountVaults.value = DeviceLocalBackupManager.listAllAccountVaults(context)
                val plain = repo.exportJsonBackup()
                val checksum = AccountingEngine.sha256Hex(plain)
                repo.recordAutoBackupResult(
                    fileName = "${status.activeAccountKey}.mamo.gz",
                    isEncrypted = false,
                    checksumSha256 = checksum,
                    recordCount = uiState.value.products.size + uiState.value.invoices.size,
                    status = "SUCCESS",
                    notes = "نسخة مضغوطة تلقائية محفوظة في ذاكرة الجهاز",
                    createdBy = staff.name
                )
            } catch (e: Exception) {
                repo.recordAutoBackupResult("auto_failed.mamo.gz", false, "", 0, "FAILED", e.localizedMessage.orEmpty(), staff.name)
            }
        }
    }

    // DB Admin & Governance (SQLite-First Local Owner; Cloud Actions Explicitly Check Firebase Enabled)
    private fun requireVerifiedOwner(actionLabel: String = "هذه العملية"): StaffUserEntity? {
        val staff = uiState.value.activeStaff
        if (staff == null || isAppLocked.value) {
            emitError("يرجى تسجيل الدخول بحساب المالك المحلي أولاً.")
            return null
        }
        if (staff.role != StaffRole.OWNER && !staff.canManageSettings) {
            emitError("$actionLabel متاحة لحساب المالك الرئيسي فقط.")
            return null
        }
        return staff
    }

    private fun requireCloudOwnerForFirebase(actionLabel: String): StaffUserEntity? {
        val staff = requireVerifiedOwner(actionLabel) ?: return null
        if (!backupAndCloudPrefs.value.firebaseCloudEnabled) {
            emitError("الرجاء تفعيل الاتصال السحابي Firebase أولاً لتنفيذ: $actionLabel")
            return null
        }
        if (!_verifiedAccess.value.isVerifiedOwner) {
            emitError("تتطلب هذه العملية السحابية تسجيل الدخول بحساب Google للمالك الموثق (OWNER_UID).")
            return null
        }
        return staff
    }

    private fun requireAdminOrOwner(onError: ((String) -> Unit)? = null): StaffUserEntity? {
        val staff = requireWriteAccess(onError) ?: return null
        val isAdmin = staff.role == StaffRole.OWNER ||
            staff.role == StaffRole.ACCOUNTANT ||
            staff.canManageSettings
        if (!isAdmin) {
            val msg = "هذه العملية متاحة للمالك أو المحاسب / المدير فقط."
            emitError(msg)
            onError?.invoke(msg)
            return null
        }
        return staff
    }

    private fun requireWriteAccess(onError: ((String) -> Unit)? = null): StaffUserEntity? {
        val staff = requireActiveStaff(onError) ?: return null
        val isCloudReadOnly = backupAndCloudPrefs.value.firebaseCloudEnabled &&
            _verifiedAccess.value.isSignedIn &&
            !_verifiedAccess.value.canWriteOperationalData
        if (staff.role == StaffRole.AUDITOR || isCloudReadOnly) {
            val msg = "وضع المراقب (عرض فقط) — لا تملك صلاحية التعديل أو الحفظ."
            emitError(msg)
            onError?.invoke(msg)
            return null
        }
        return staff
    }

    private fun requireEmailAdmin(): StaffUserEntity? =
        requireVerifiedOwner("لوحة تحكم قاعدة البيانات")

    // --- SAF .db Backup, Restore, WorkManager Scheduling & SQLite Health ---
    fun onSafFolderPicked(context: Context, treeUri: Uri) {
        viewModelScope.launch {
            _isSafBusy.value = true
            try {
                val res = SqliteSafBackupManager.persistSafTreeUri(context, treeUri, prefsRepo)
                if (res.ok) {
                    val bp = prefsRepo.getBackupAndCloudPrefs()
                    _safBackupsList.value = SqliteSafBackupManager.listSafBackups(context, treeUri.toString())
                    SqliteBackupScheduler.syncSchedule(
                        context = context,
                        enabled = bp.autoBackupEnabled,
                        frequency = bp.autoBackupFrequency,
                        intervalHours = bp.autoBackupIntervalHours
                    )
                    _messages.emit(UiMessage.Info(res.message))
                } else {
                    _messages.emit(UiMessage.Error(res.message))
                }
            } finally {
                _isSafBusy.value = false
            }
        }
    }

    fun testSafFolderPermissions(context: Context) {
        val treeUri = backupAndCloudPrefs.value.safBackupTreeUri
        if (treeUri.isNullOrBlank()) {
            emitError("اختر مجلد النسخ الاحتياطي (SAF) أولاً.")
            return
        }
        viewModelScope.launch {
            _isSafBusy.value = true
            try {
                val res = SqliteSafBackupManager.testSafFolderReadWrite(context, treeUri)
                if (res.ok) {
                    _safBackupsList.value = SqliteSafBackupManager.listSafBackups(context, treeUri)
                    _messages.emit(UiMessage.Info(res.message))
                } else {
                    _messages.emit(UiMessage.Error(res.message))
                }
            } finally {
                _isSafBusy.value = false
            }
        }
    }

    fun refreshSafBackupsList(context: Context) {
        val treeUri = backupAndCloudPrefs.value.safBackupTreeUri ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _safBackupsList.value = SqliteSafBackupManager.listSafBackups(context, treeUri)
        }
    }

    fun createManualSafSqliteBackup(context: Context) {
        val prefs = backupAndCloudPrefs.value
        val staff = uiState.value.activeStaff
        viewModelScope.launch {
            _isSafBusy.value = true
            try {
                val res = SqliteSafBackupManager.createConsistentDbBackupToSaf(
                    context = context,
                    treeUriString = prefs.safBackupTreeUri,
                    retentionCount = prefs.autoBackupRetentionCount,
                    prefsRepo = prefsRepo
                )
                if (res.success) {
                    prefs.safBackupTreeUri?.let { uri ->
                        _safBackupsList.value = SqliteSafBackupManager.listSafBackups(context, uri)
                    }
                    if (staff != null && res.fileName != null) {
                        runCatching {
                            repo.recordAutoBackupResult(
                                fileName = res.fileName,
                                isEncrypted = false,
                                checksumSha256 = "SQLITE_VACUUM_INTO",
                                recordCount = uiState.value.products.size + uiState.value.invoices.size,
                                status = "SUCCESS",
                                notes = "نسخة SQLite كاملة (.db) في مجلد SAF",
                                createdBy = staff.name
                            )
                        }
                    }
                    val pruneInfo = if (res.prunedCount > 0) " • تم حذف ${res.prunedCount} نسخ أقدم" else ""
                    _messages.emit(
                        UiMessage.Info("تم إنشاء نسخة احتياطية كاملة (${res.fileName})$pruneInfo")
                    )
                } else {
                    _messages.emit(UiMessage.Error(res.errorMessage ?: "تعذر إنشاء النسخة الاحتياطية"))
                }
            } finally {
                _isSafBusy.value = false
            }
        }
    }

    fun runExitAutoBackupIfConfigured(context: Context) {
        val prefs = backupAndCloudPrefs.value
        if (!prefs.autoBackupEnabled || prefs.safBackupTreeUri.isNullOrBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val res = SqliteSafBackupManager.createConsistentDbBackupToSaf(
                context = context.applicationContext,
                treeUriString = prefs.safBackupTreeUri,
                retentionCount = prefs.autoBackupRetentionCount,
                prefsRepo = prefsRepo
            )
            if (res.success) {
                prefs.safBackupTreeUri.let { uri ->
                    _safBackupsList.value = SqliteSafBackupManager.listSafBackups(context, uri)
                }
            }
        }
    }

    fun deleteSafBackupFile(context: Context, fileUriString: String) {
        val owner = requireVerifiedOwner("حذف نسخة احتياطية") ?: return
        viewModelScope.launch {
            _isSafBusy.value = true
            try {
                val ok = SqliteSafBackupManager.deleteSafBackup(context, fileUriString)
                backupAndCloudPrefs.value.safBackupTreeUri?.let { tree ->
                    _safBackupsList.value = SqliteSafBackupManager.listSafBackups(context, tree)
                }
                if (ok) {
                    _messages.emit(UiMessage.Info("تم حذف ملف النسخة الاحتياطية بواسطة ${owner.name}"))
                } else {
                    _messages.emit(UiMessage.Error("تعذر حذف ملف النسخة الاحتياطية"))
                }
            } finally {
                _isSafBusy.value = false
            }
        }
    }

    fun updateAutoBackupConfiguration(
        context: Context,
        enabled: Boolean,
        frequency: BackupFrequency,
        intervalHours: Int,
        retentionCount: Int
    ) {
        viewModelScope.launch {
            prefsRepo.updateAutoBackupConfig(enabled, frequency, intervalHours, retentionCount)
            val treeUri = prefsRepo.getBackupAndCloudPrefs().safBackupTreeUri
            SqliteBackupScheduler.syncSchedule(
                context = context,
                enabled = enabled && !treeUri.isNullOrBlank(),
                frequency = frequency,
                intervalHours = intervalHours
            )
            _messages.emit(
                UiMessage.Info(
                    if (enabled) "تم حفظ وتفعيل جدولة النسخ الاحتياطي التلقائي (${frequency.arabicLabel})"
                    else "تم إيقاف النسخ الاحتياطي التلقائي المجدول"
                )
            )
        }
    }

    fun inspectRestoreDatabaseFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isSafBusy.value = true
            try {
                val inspected = SqliteSafBackupManager.inspectBackupUri(context, uri)
                _inspectedRestoreDb.value = inspected
                if (!inspected.isReadyToRestore) {
                    _messages.emit(UiMessage.Error(inspected.errorMessage ?: "الملف غير صالح للاستعادة"))
                }
            } finally {
                _isSafBusy.value = false
            }
        }
    }

    fun clearInspectedRestoreDatabase() {
        _inspectedRestoreDb.value = null
    }

    fun executeSafeDatabaseRestore(context: Context, uri: Uri, onRestored: () -> Unit = {}) {
        requireVerifiedOwner("استعادة قاعدة البيانات") ?: return
        viewModelScope.launch {
            _isSafBusy.value = true
            _isDbBusy.value = true
            try {
                val res = SqliteSafBackupManager.restoreDatabaseFromUri(context, uri) { reopenedDb ->
                    MamoStartupContainer.rebindDatabase(reopenedDb)
                }
                if (res.success) {
                    _sqliteHealthResult.value = SqliteSafBackupManager.runFullHealthCheck(context)
                    _dbStorageInfo.value = repo.measureDatabaseSize(context)
                    _inspectedRestoreDb.value = null
                    val restoredStaff = repo.dao.getAllStaffUsers()
                    val currentId = prefsRepo.activeStaffId.first()
                    val validTarget = restoredStaff.firstOrNull {
                        it.id == currentId && it.isActive && it.approvalStatus == ApprovalStatus.APPROVED
                    } ?: restoredStaff.firstOrNull {
                        it.role == StaffRole.OWNER && it.isActive && it.approvalStatus == ApprovalStatus.APPROVED
                    }
                    if (validTarget != null) {
                        prefsRepo.setActiveStaffId(validTarget.id)
                    }
                    _messages.emit(UiMessage.Info(res.message))
                    onRestored()
                } else {
                    _messages.emit(UiMessage.Error(res.message))
                }
            } finally {
                _isSafBusy.value = false
                _isDbBusy.value = false
            }
        }
    }

    fun runFullSqliteHealthCheck(context: Context) {
        val admin = requireEmailAdmin() ?: return
        viewModelScope.launch {
            _isDbBusy.value = true
            try {
                val health = SqliteSafBackupManager.runFullHealthCheck(context)
                _sqliteHealthResult.value = health
                val report = repo.runDatabaseIntegrityReport(admin)
                _integrityReport.value = report
                _dbStorageInfo.value = repo.measureDatabaseSize(context)
                _messages.emit(
                    UiMessage.Info(
                        if (health.integrityOk && health.foreignKeyViolations == 0)
                            "قاعدة SQLite سليمة 100% (${health.totalRecords} سجل رئيسي • WAL جاهز)"
                        else
                            "تم العثور على ملاحظات في فحص السلامة — راجع التقرير"
                    )
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر فحص قاعدة البيانات"))
            } finally {
                _isDbBusy.value = false
            }
        }
    }

    private sealed interface PendingDriveAction {
        data object UploadBackup : PendingDriveAction
        data object RefreshList : PendingDriveAction
        data class RestoreBackup(
            val entry: GoogleDriveBackupEntry,
            val onReadyForRestore: () -> Unit
        ) : PendingDriveAction
        data class DeleteBackup(val entry: GoogleDriveBackupEntry) : PendingDriveAction
    }

    fun setGoogleDriveBackupEmail(email: String?) {
        val clean = email?.trim().orEmpty()
        viewModelScope.launch {
            prefsRepo.setGoogleDriveBackupEmail(clean.ifBlank { null })
            if (clean.isBlank()) {
                _driveBackupsList.value = emptyList()
                _messages.emit(UiMessage.Info("تم فصل بريد Google للنسخ الاحتياطي"))
            } else {
                _messages.emit(UiMessage.Info("تم ربط بريد النسخ الاحتياطي على Google Drive: $clean"))
            }
        }
    }

    fun clearPendingDriveResolution() {
        _pendingDriveResolution.value = null
    }

    fun uploadBackupToGoogleDrive(context: Context) {
        val linkedEmail = backupAndCloudPrefs.value.googleDriveBackupEmail.orEmpty()
        if (linkedEmail.isBlank()) {
            emitError("اختر أولاً البريد الإلكتروني المرتبط بالنسخ الاحتياطي لـ Google Drive من الإعدادات.")
            return
        }
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                when (val auth = GoogleDriveBackupManager.authorizeDriveAccess(context, linkedEmail)) {
                    is DriveAuthOutcome.Authorized -> {
                        executeDriveActionWithToken(context, auth.accessToken, linkedEmail, PendingDriveAction.UploadBackup)
                    }
                    is DriveAuthOutcome.NeedsResolution -> {
                        pendingDriveAction = PendingDriveAction.UploadBackup
                        _pendingDriveResolution.value = auth.pendingIntent
                    }
                    is DriveAuthOutcome.Error -> {
                        prefsRepo.recordGoogleDriveBackupResult(success = false, errorMessage = auth.message)
                        _messages.emit(UiMessage.Error(auth.message))
                    }
                }
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun refreshGoogleDriveBackupsList(context: Context) {
        val linkedEmail = backupAndCloudPrefs.value.googleDriveBackupEmail.orEmpty()
        if (linkedEmail.isBlank()) {
            emitError("يرجى اختيار بريد Google للنسخ الاحتياطي أولاً.")
            return
        }
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                when (val auth = GoogleDriveBackupManager.authorizeDriveAccess(context, linkedEmail)) {
                    is DriveAuthOutcome.Authorized -> {
                        executeDriveActionWithToken(context, auth.accessToken, linkedEmail, PendingDriveAction.RefreshList)
                    }
                    is DriveAuthOutcome.NeedsResolution -> {
                        pendingDriveAction = PendingDriveAction.RefreshList
                        _pendingDriveResolution.value = auth.pendingIntent
                    }
                    is DriveAuthOutcome.Error -> {
                        _messages.emit(UiMessage.Error(auth.message))
                    }
                }
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun restoreFromGoogleDriveBackup(
        context: Context,
        entry: GoogleDriveBackupEntry,
        onReadyForRestore: () -> Unit
    ) {
        requireVerifiedOwner("استعادة نسخة من Google Drive") ?: return
        val linkedEmail = backupAndCloudPrefs.value.googleDriveBackupEmail.orEmpty()
        if (linkedEmail.isBlank()) {
            emitError("يرجى ربط بريد Google للنسخ الاحتياطي أولاً.")
            return
        }
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                val action = PendingDriveAction.RestoreBackup(entry, onReadyForRestore)
                when (val auth = GoogleDriveBackupManager.authorizeDriveAccess(context, linkedEmail)) {
                    is DriveAuthOutcome.Authorized -> {
                        executeDriveActionWithToken(context, auth.accessToken, linkedEmail, action)
                    }
                    is DriveAuthOutcome.NeedsResolution -> {
                        pendingDriveAction = action
                        _pendingDriveResolution.value = auth.pendingIntent
                    }
                    is DriveAuthOutcome.Error -> {
                        _messages.emit(UiMessage.Error(auth.message))
                    }
                }
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun deleteGoogleDriveBackup(context: Context, entry: GoogleDriveBackupEntry) {
        requireVerifiedOwner("حذف نسخة من Google Drive") ?: return
        val linkedEmail = backupAndCloudPrefs.value.googleDriveBackupEmail.orEmpty()
        if (linkedEmail.isBlank()) {
            emitError("يرجى ربط بريد Google للنسخ الاحتياطي أولاً.")
            return
        }
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                val action = PendingDriveAction.DeleteBackup(entry)
                when (val auth = GoogleDriveBackupManager.authorizeDriveAccess(context, linkedEmail)) {
                    is DriveAuthOutcome.Authorized -> {
                        executeDriveActionWithToken(context, auth.accessToken, linkedEmail, action)
                    }
                    is DriveAuthOutcome.NeedsResolution -> {
                        pendingDriveAction = action
                        _pendingDriveResolution.value = auth.pendingIntent
                    }
                    is DriveAuthOutcome.Error -> {
                        _messages.emit(UiMessage.Error(auth.message))
                    }
                }
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun onDriveConsentResolutionResult(context: Context, accessToken: String?) {
        _pendingDriveResolution.value = null
        val action = pendingDriveAction
        pendingDriveAction = null
        if (accessToken.isNullOrBlank()) {
            emitError("لم يتم منح إذن Google Drive أو تم إلغاء التفويض.")
            return
        }
        val linkedEmail = backupAndCloudPrefs.value.googleDriveBackupEmail.orEmpty()
        if (action == null || linkedEmail.isBlank()) return
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                executeDriveActionWithToken(context, accessToken, linkedEmail, action)
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    private suspend fun executeDriveActionWithToken(
        context: Context,
        accessToken: String,
        linkedEmail: String,
        action: PendingDriveAction
    ) {
        when (action) {
            PendingDriveAction.UploadBackup -> {
                val res = GoogleDriveBackupManager.uploadSqliteBackupToDrive(
                    context = context,
                    accessToken = accessToken,
                    linkedEmail = linkedEmail,
                    prefsRepo = prefsRepo
                )
                if (res.success) {
                    _messages.emit(
                        UiMessage.Info("تم رفع نسخة SQLite إلى Google Drive ($linkedEmail): ${res.fileName}")
                    )
                    GoogleDriveBackupManager.listDriveBackups(accessToken).onSuccess {
                        _driveBackupsList.value = it
                    }
                } else {
                    _messages.emit(UiMessage.Error(res.errorMessage ?: "فشل رفع النسخة إلى Google Drive"))
                }
            }
            PendingDriveAction.RefreshList -> {
                GoogleDriveBackupManager.listDriveBackups(accessToken)
                    .onSuccess { list ->
                        _driveBackupsList.value = list
                        _messages.emit(
                            UiMessage.Info(
                                if (list.isEmpty()) "لا توجد نسخ احتياطية سابقة في مجلد MAMO على Drive ($linkedEmail)"
                                else "تم جلب ${list.size} نسخة احتياطية من Google Drive ($linkedEmail)"
                            )
                        )
                    }
                    .onFailure { err ->
                        _messages.emit(UiMessage.Error(err.localizedMessage ?: "تعذر قراءة قائمة نسخ Google Drive"))
                    }
            }
            is PendingDriveAction.RestoreBackup -> {
                GoogleDriveBackupManager.downloadDriveBackupToCacheUri(
                    context = context,
                    accessToken = accessToken,
                    fileId = action.entry.fileId,
                    fileName = action.entry.name
                ).onSuccess { cacheUri ->
                    val inspected = SqliteSafBackupManager.inspectBackupUri(context, cacheUri)
                    _inspectedRestoreDb.value = inspected
                    if (inspected.isReadyToRestore) {
                        _messages.emit(UiMessage.Info("تم تنزيل وفحص نسخة Drive (${action.entry.name}) — جاهزة للاستعادة"))
                        action.onReadyForRestore()
                    } else {
                        _messages.emit(UiMessage.Error(inspected.errorMessage ?: "النسخة غير صالحة للاستعادة"))
                    }
                }.onFailure { err ->
                    _messages.emit(UiMessage.Error(err.localizedMessage ?: "تعذر تنزيل النسخة من Google Drive"))
                }
            }
            is PendingDriveAction.DeleteBackup -> {
                GoogleDriveBackupManager.deleteDriveBackup(accessToken, action.entry.fileId)
                    .onSuccess {
                        _driveBackupsList.value = _driveBackupsList.value.filterNot { it.fileId == action.entry.fileId }
                        _messages.emit(UiMessage.Info("تم حذف النسخة من Google Drive: ${action.entry.name}"))
                    }
                    .onFailure { err ->
                        _messages.emit(UiMessage.Error(err.localizedMessage ?: "تعذر حذف النسخة من Google Drive"))
                    }
            }
        }
    }

    fun exportConsistentSnapshotToSafFile(context: Context, destUri: Uri) {
        viewModelScope.launch {
            _isSafBusy.value = true
            try {
                SqliteSafBackupManager.exportConsistentSnapshotToUri(context, destUri)
                    .onSuccess { bytes ->
                        val sizeKb = (bytes / 1024.0).toInt()
                        _messages.emit(UiMessage.Info("تم حفظ نسخة SQLite (.db) بنجاح عبر منتقي النظام ($sizeKb KB)"))
                    }
                    .onFailure { err ->
                        _messages.emit(UiMessage.Error(err.localizedMessage ?: "تعذر حفظ ملف النسخة"))
                    }
            } finally {
                _isSafBusy.value = false
            }
        }
    }

    fun deleteLocalStoreDatabases(context: Context, adminPin: String, onSuccess: () -> Unit = {}) {
        val owner = requireVerifiedOwner("حذف قواعد البيانات المحلية") ?: return
        viewModelScope.launch {
            _isDbBusy.value = true
            try {
                repo.deleteLocalStoreDatabases(adminPin, owner, context)
                _integrityReport.value = repo.runDatabaseIntegrityReport(owner)
                _sqliteHealthResult.value = SqliteSafBackupManager.runFullHealthCheck(context)
                _dbStorageInfo.value = repo.measureDatabaseSize(context)
                _deviceBackupStatus.value = DeviceLocalBackupManager.inspectStatus(context)
                _messages.emit(UiMessage.Info("تم حذف قواعد البيانات المحلية في المتجر وإعادة تهيئة القاعدة بنجاح"))
                onSuccess()
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "فشل حذف قواعد البيانات المحلية"))
            } finally {
                _isDbBusy.value = false
            }
        }
    }

    fun runNonDestructiveCloudToSqliteMigration(context: Context) {
        val owner = requireCloudOwnerForFirebase("ترحيل بيانات Firebase إلى SQLite") ?: return
        viewModelScope.launch {
            _isMigratingLegacyData.value = true
            _isDbBusy.value = true
            try {
                val safTree = backupAndCloudPrefs.value.safBackupTreeUri
                if (!safTree.isNullOrBlank()) {
                    SqliteSafBackupManager.createConsistentDbBackupToSaf(
                        context = context,
                        treeUriString = safTree,
                        retentionCount = backupAndCloudPrefs.value.autoBackupRetentionCount,
                        prefsRepo = prefsRepo
                    )
                } else {
                    withContext(Dispatchers.IO) {
                        DeviceLocalBackupManager.persistInstantDeviceSnapshot(
                            context = context.applicationContext,
                            repo = repo,
                            triggerReason = "نسخة إلزامية قبل الترحيل من Firebase إلى SQLite",
                            staff = owner,
                            googleEmail = _verifiedAccess.value.firebaseEmail,
                            localOnlyMode = false
                        )
                    }
                }
                val snap = syncRepo.pullIncrementalDeltaFromCloud(
                    watermarks = UserPreferencesRepository.CloudSyncWatermarks(),
                    forceFetchSettings = true
                ).getOrThrow()
                val rec = withContext(Dispatchers.IO) {
                    sharedReconcileMutex.withLock {
                        repo.reconcileSharedStoreSnapshot(
                            cloudSettings = snap.settings,
                            cloudProducts = snap.products,
                            cloudParties = snap.parties,
                            cloudInvoices = snap.invoices,
                            cloudLedgerEntries = snap.ledgerEntries
                        )
                    }
                }
                prefsRepo.updateCloudSyncWatermarks(snap.updatedWatermarks)
                prefsRepo.setCloudMigrationCompleted(true)
                _sqliteHealthResult.value = SqliteSafBackupManager.runFullHealthCheck(context)
                _dbStorageInfo.value = repo.measureDatabaseSize(context)
                _messages.emit(
                    UiMessage.Info(
                        "تم نسخ ${rec.totalChanges} سجل من Firebase إلى SQLite دون تكرار ودون حذف أي بيانات من السحابة."
                    )
                )
            } catch (e: Exception) {
                prefsRepo.recordCloudSyncResult(false, errorMessage = e.localizedMessage)
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر الترحيل من Firebase إلى SQLite"))
            } finally {
                _isMigratingLegacyData.value = false
                _isDbBusy.value = false
            }
        }
    }

    fun runDatabaseIntegrityCheck() {
        val admin = requireEmailAdmin() ?: return
        viewModelScope.launch {
            _isDbBusy.value = true
            try {
                val report = repo.runDatabaseIntegrityReport(admin)
                _integrityReport.value = report
                _messages.emit(UiMessage.Info("تم إتمام فحص سلامة وتطابق قاعدة البيانات"))
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر فحص قاعدة البيانات"))
            } finally {
                _isDbBusy.value = false
            }
        }
    }

    fun refreshCloudDatabaseSnapshot() {
        requireCloudOwnerForFirebase("جلب نسخة السحابة Firebase") ?: return
        viewModelScope.launch {
            _isDbBusy.value = true
            try {
                val snap = syncRepo.fetchCloudDatabaseSnapshot().getOrThrow()
                _cloudSnapshot.value = snap
                _messages.emit(
                    UiMessage.Info("بيانات متجر المامو الموحّد: ${snap.products.size} أصناف، ${snap.invoices.size} فواتير، ${snap.ledgerEntries.size} قيود")
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error("تعذر جلب بيانات السحابة: ${e.localizedMessage}"))
            } finally {
                _isDbBusy.value = false
            }
        }
    }

    fun forceFullCloudResync() {
        val admin = requireCloudOwnerForFirebase("المزامنة السحابية الشاملة") ?: return
        viewModelScope.launch {
            _isSyncing.value = true
            _isDbBusy.value = true
            try {
                prefsRepo.resetCloudSyncWatermarks()
                repo.markAllRecordsForResync(admin)
                val res = syncNowInternal()
                _messages.emit(
                    UiMessage.Info("تمت المزامنة الشاملة: ${res.syncedProducts} أصناف، ${res.syncedParties} أطراف، ${res.syncedInvoices} فواتير، ${res.syncedLedgerEntries} قيود (${res.batchCommits} دفعات)")
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error("تعذر إتمام المزامنة الشاملة: ${e.localizedMessage}"))
            } finally {
                _isSyncing.value = false
                _isDbBusy.value = false
            }
        }
    }

    fun restoreMissingFromCloud() {
        requireCloudOwnerForFirebase("استيراد السجلات من السحابة Firebase") ?: return
        viewModelScope.launch {
            _isDbBusy.value = true
            try {
                val delta = syncRepo.pullIncrementalDeltaFromCloud(
                    watermarks = UserPreferencesRepository.CloudSyncWatermarks(),
                    forceFetchSettings = true
                ).getOrThrow()
                val rec = withContext(Dispatchers.IO) {
                    sharedReconcileMutex.withLock {
                        repo.reconcileSharedStoreSnapshot(
                            cloudSettings = delta.settings,
                            cloudProducts = delta.products,
                            cloudParties = delta.parties,
                            cloudInvoices = delta.invoices,
                            cloudLedgerEntries = delta.ledgerEntries
                        )
                    }
                }
                prefsRepo.updateCloudSyncWatermarks(delta.updatedWatermarks)
                prefsRepo.recordCloudSyncResult(true)
                _messages.emit(
                    UiMessage.Info(
                        "تمت مزامنة ودمج: ${rec.productsAdded + rec.productsUpdated} أصناف، ${rec.partiesAdded + rec.partiesUpdated} أطراف، ${rec.invoicesAdded + rec.invoicesUpdated} فواتير، ${rec.ledgerEntriesAdded} قيود"
                    )
                )
            } catch (e: Exception) {
                prefsRepo.recordCloudSyncResult(false, errorMessage = e.localizedMessage)
                _messages.emit(UiMessage.Error("تعذر الاستيراد من السحابة: ${e.localizedMessage}"))
            } finally {
                _isDbBusy.value = false
            }
        }
    }

    fun inspectLegacyMigration(legacyUid: String = "") {
        requireCloudOwnerForFirebase("فحص البيانات القديمة للترحيل") ?: return
        val targetUid = legacyUid.trim().ifBlank { _verifiedAccess.value.firebaseUid }
        viewModelScope.launch {
            _isMigratingLegacyData.value = true
            try {
                val preview = syncRepo.inspectLegacyUserCloudData(targetUid).getOrThrow()
                _legacyMigrationPreview.value = preview
                _messages.emit(
                    UiMessage.Info("تم فحص المسار القديم users/$targetUid: ${preview.totalRecords} سجل قابل للنسخ")
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر فحص البيانات السحابية القديمة"))
            } finally {
                _isMigratingLegacyData.value = false
            }
        }
    }

    fun runNonDestructiveLegacyMigration(context: Context, legacyUid: String = "") {
        val owner = requireCloudOwnerForFirebase("ترحيل البيانات السحابية") ?: return
        val access = _verifiedAccess.value
        val targetUid = legacyUid.trim().ifBlank { access.firebaseUid }
        viewModelScope.launch {
            _isMigratingLegacyData.value = true
            try {
                withContext(Dispatchers.IO) {
                    DeviceLocalBackupManager.persistInstantDeviceSnapshot(
                        context = context.applicationContext,
                        repo = repo,
                        triggerReason = "نسخة احتياطية إلزامية قبل الترحيل غير المدمر من users/$targetUid",
                        staff = owner,
                        googleEmail = access.firebaseEmail,
                        localOnlyMode = localOnlyStorageMode.value
                    )
                }
                val result = syncRepo.migrateLegacyUserCloudToMainStore(
                    legacyUid = targetUid,
                    actingOwnerUid = access.firebaseUid,
                    actingOwnerName = owner.name
                ).getOrThrow()
                _legacyMigrationResult.value = result
                val snap = syncRepo.fetchCloudDatabaseSnapshot().getOrNull()
                if (snap != null) {
                    _cloudSnapshot.value = snap
                    repo.reconcileSharedStoreSnapshot(
                        cloudSettings = null,
                        cloudProducts = snap.products,
                        cloudParties = snap.parties,
                        cloudInvoices = snap.invoices,
                        cloudLedgerEntries = snap.ledgerEntries
                    )
                }
                _messages.emit(
                    UiMessage.Info("تم نسخ ${result.totalMigrated} سجل إلى المتجر الموحد مع بقاء البيانات القديمة سليمة دون حذف")
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر تنفيذ الترحيل السحابي"))
            } finally {
                _isMigratingLegacyData.value = false
            }
        }
    }

    fun toggleProductArchived(productId: Long, archived: Boolean) {
        val admin = requireEmailAdmin() ?: return
        viewModelScope.launch {
            runAction(if (archived) "تمت أرشفة الصنف" else "تمت استعادة الصنف") {
                repo.setProductArchived(productId, archived, admin)
                autoSyncIfEnabled()
            }
        }
    }

    fun adminUpdateStaffStatusAndPin(staffId: Long, newPin: String?, isActive: Boolean) {
        val admin = requireEmailAdmin() ?: return
        viewModelScope.launch {
            runAction("تم تحديث حالة وصلاحية الموظف") {
                repo.adminUpdateStaffStatusAndPin(staffId, newPin, isActive, admin)
                autoSyncIfEnabled()
            }
        }
    }

    fun resetTransactionalDatabase(adminPin: String, onSuccess: () -> Unit = {}) {
        val admin = requireEmailAdmin() ?: return
        viewModelScope.launch {
            _isDbBusy.value = true
            try {
                repo.resetTransactionalDatabase(adminPin, admin)
                _integrityReport.value = repo.runDatabaseIntegrityReport(admin)
                _messages.emit(UiMessage.Info("تم تصفير قاعدة البيانات التشغيلية بنجاح"))
                onSuccess()
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "فشل تصفير قاعدة البيانات"))
            } finally {
                _isDbBusy.value = false
            }
        }
    }

    fun refreshDatabaseStorageInfo(context: Context) {
        viewModelScope.launch {
            runCatching { repo.measureDatabaseSize(context) }
                .onSuccess { _dbStorageInfo.value = it }
        }
    }

    fun compactAndPruneDatabase(context: Context, retentionDays: Int = 60) {
        val admin = requireEmailAdmin() ?: return
        viewModelScope.launch {
            _isDbBusy.value = true
            try {
                val report = repo.compactAndPruneDatabase(context, retentionDays, admin)
                _compressionReport.value = report
                _dbStorageInfo.value = repo.measureDatabaseSize(context)
                _messages.emit(
                    UiMessage.Info("تم ضغط القاعدة (VACUUM) وتنظيف ${report.totalPrunedRecords} سجل قديم وتوفير ${report.savedBytes} بايت (${report.savedPercent}%)")
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر ضغط قاعدة البيانات"))
            } finally {
                _isDbBusy.value = false
            }
        }
    }

    fun deleteCloudData(
        adminPin: String,
        collections: Set<CloudCollectionKind>,
        wipeProfile: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val admin = requireCloudOwnerForFirebase("حذف بيانات السحابة Firebase") ?: return
        if (collections.isEmpty() && !wipeProfile) {
            emitError("اختر قسماً واحداً على الأقل للحذف من السحابة")
            return
        }
        viewModelScope.launch {
            _isDbBusy.value = true
            try {
                repo.verifyStaffPin(admin.id, adminPin)
                    ?: throw IllegalArgumentException("رمز المرور PIN للأدمن غير صحيح")
                val result = syncRepo.deleteCloudData(collections, wipeProfile).getOrThrow()
                repo.resetSyncedFlagsForDeletedCloudCollections(
                    collections = collections,
                    wipeProfile = wipeProfile,
                    deletedDocsCount = result.totalDeletedDocs,
                    actingStaff = admin
                )
                prefsRepo.resetCloudSyncWatermarks(
                    resetProducts = CloudCollectionKind.PRODUCTS in collections,
                    resetParties = CloudCollectionKind.PARTIES in collections,
                    resetInvoices = CloudCollectionKind.INVOICES in collections,
                    resetLedger = CloudCollectionKind.LEDGER_ENTRIES in collections,
                    resetSettings = wipeProfile
                )
                _cloudDeleteResult.value = result
                _cloudSnapshot.value = null
                _messages.emit(
                    UiMessage.Info("تم حذف ${result.totalDeletedDocs} سجل من سحابة Firebase بنجاح")
                )
                onSuccess()
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر حذف البيانات من سحابة Firebase"))
            } finally {
                _isDbBusy.value = false
            }
        }
    }

    // Delegated Report & Chart Calculators
    fun buildSalesChartSeries(range: ChartRange): List<ChartPoint> =
        MamoReportCalculators.buildSalesChartSeries(uiState.value, range)

    fun buildPurchasesChartSeries(range: ChartRange): List<ChartPoint> =
        MamoReportCalculators.buildPurchasesChartSeries(uiState.value, range)

    fun buildExpensesVsRevenueSeries(range: ChartRange): List<ChartPoint> =
        MamoReportCalculators.buildExpensesVsRevenueSeries(uiState.value, range)

    fun getTopSellingProducts(limit: Int = 5): List<ProductProfitabilityRow> =
        MamoReportCalculators.getTopSellingProducts(uiState.value, limit)

    fun computeProfitLoss(period: PeriodFilter): ProfitLossSummary =
        MamoReportCalculators.computeProfitLoss(uiState.value, returns.value, period)

    fun computeCapitalSummary(): CapitalSummary =
        MamoReportCalculators.computeCapitalSummary(uiState.value)

    fun computeBalanceSheet(): BalanceSheetSummary =
        MamoReportCalculators.computeBalanceSheet(uiState.value)

    fun computeCashFlow(period: PeriodFilter): CashFlowSummary =
        MamoReportCalculators.computeCashFlow(uiState.value, period)

    fun buildPartyStatement(party: PartyEntity): PartyStatement =
        MamoReportCalculators.buildPartyStatement(uiState.value, party)

    fun exportPdfReport(context: Context, title: String, periodLabel: String, rows: List<Pair<String, String>>) {
        val file = ExportAndShareHelper.generateReportPdfFile(context, title, periodLabel, rows, uiState.value.settings)
        ExportAndShareHelper.shareFile(context, file, "application/pdf", "مشاركة التقرير PDF")
    }

    fun exportCsvReport(context: Context, prefix: String, headers: List<String>, rows: List<List<String>>) {
        val file = ExportAndShareHelper.generateCsvFile(context, prefix, headers, rows)
        ExportAndShareHelper.shareFile(context, file, "text/csv", "تصدير إلى Excel")
    }

    fun archiveMonthNow(yearMonth: String) {
        val staff = requireWriteAccess() ?: return
        viewModelScope.launch {
            runAction("تم حفظ نسخة الأرشيف الشهري ($yearMonth) في قاعدة البيانات المحلية") {
                repo.archiveMonthSnapshot(yearMonth = yearMonth, actingStaffName = staff.name, isAutoArchived = false)
            }
        }
    }

    fun ensureCompletedMonthsAutoArchived() {
        val staffName = uiState.value.activeStaff?.name ?: "أرشفة تلقائية"
        viewModelScope.launch {
            runCatching { repo.ensureCompletedMonthsAutoArchived(staffName) }
                .onSuccess { archived ->
                    if (archived.isNotEmpty()) {
                        _messages.emit(UiMessage.Info("تمت أرشفة ${archived.size} شهر مكتمل تلقائياً في السجل المحلي"))
                    } else {
                        _messages.emit(UiMessage.Info("جميع الأشهر السابقة المكتملة مؤرشفة بالفعل"))
                    }
                }
                .onFailure { err ->
                    _messages.emit(UiMessage.Error(err.localizedMessage ?: "تعذر فحص الأشهر المؤرشفة"))
                }
        }
    }

    fun exportReportXlsx(
        context: Context,
        filePrefix: String,
        periodLabel: String,
        sheets: List<XlsxSheetData>
    ) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val settings = uiState.value.settings
                    MamoXlsxExporter.generateWorkbookForReport(
                        context = context,
                        filePrefix = filePrefix,
                        sheets = sheets,
                        storeName = settings.storeName,
                        managerName = settings.managerName,
                        periodLabel = periodLabel
                    )
                }
            }.onSuccess { file ->
                ExportAndShareHelper.shareFile(context, file, MamoXlsxExporter.MIME_XLSX, "مشاركة ملف Excel (XLSX)")
            }.onFailure { err ->
                _messages.emit(UiMessage.Error(err.localizedMessage ?: "تعذر إنشاء ملف Excel XLSX"))
            }
        }
    }

    fun exportRichReportPdf(
        context: Context,
        title: String,
        periodLabel: String,
        summaryRows: List<Pair<String, String>>,
        tableHeaders: List<String> = emptyList(),
        tableRows: List<List<String>> = emptyList(),
        subtitleNote: String = ""
    ) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    ExportAndShareHelper.generateReportPdfFile(
                        context = context,
                        reportTitle = title,
                        periodLabel = periodLabel,
                        rows = summaryRows,
                        settings = uiState.value.settings,
                        subtitleNote = subtitleNote,
                        tableHeaders = tableHeaders,
                        tableRows = tableRows
                    )
                }
            }.onSuccess { file ->
                ExportAndShareHelper.shareFile(context, file, "application/pdf", "مشاركة التقرير PDF")
            }.onFailure { err ->
                _messages.emit(UiMessage.Error(err.localizedMessage ?: "تعذر إنشاء ملف PDF"))
            }
        }
    }

    fun printRichReportPdf(
        context: Context,
        title: String,
        periodLabel: String,
        summaryRows: List<Pair<String, String>>,
        tableHeaders: List<String> = emptyList(),
        tableRows: List<List<String>> = emptyList(),
        subtitleNote: String = ""
    ) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    ExportAndShareHelper.generateReportPdfFile(
                        context = context,
                        reportTitle = title,
                        periodLabel = periodLabel,
                        rows = summaryRows,
                        settings = uiState.value.settings,
                        subtitleNote = subtitleNote,
                        tableHeaders = tableHeaders,
                        tableRows = tableRows
                    )
                }
            }.onSuccess { file ->
                ExportAndShareHelper.printPdfFile(context, file, "$title - ${uiState.value.settings.storeName}")
            }.onFailure { err ->
                _messages.emit(UiMessage.Error(err.localizedMessage ?: "تعذر إرسال التقرير للطباعة"))
            }
        }
    }

    fun saveOperationsAndDatabasePdfToUri(
        context: Context,
        uri: Uri,
        scope: PdfExportScope = PdfExportScope.FULL_ALL
    ) {
        if (_isPdfExporting.value) return
        val staff = uiState.value.activeStaff
        viewModelScope.launch {
            _isPdfExporting.value = true
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching { repo.checkpointDatabaseWal() }
                    val payload = repo.exportBackupPayload()
                    val generated = DatabaseAndOperationsPdfExporter.generatePdf(
                        context = context,
                        payload = payload,
                        scope = scope,
                        actingStaffName = staff?.name ?: "الإدارة",
                        includeProfitsAndCosts = staff?.canViewProfits ?: false
                    )
                    DatabaseAndOperationsPdfExporter.copyPdfToUri(context, generated.file, uri)
                    if (staff != null) {
                        val plain = repo.exportJsonBackup()
                        val checksum = AccountingEngine.sha256Hex(plain)
                        repo.recordAutoBackupResult(
                            fileName = "${scope.filePrefix}.pdf",
                            isEncrypted = false,
                            checksumSha256 = checksum,
                            recordCount = generated.totalRecords,
                            status = "SUCCESS",
                            notes = "حفظ PDF (${scope.title}) — ${generated.pageCount} صفحة",
                            createdBy = staff.name
                        )
                    }
                    generated
                }
                _messages.emit(
                    UiMessage.Info("تم حفظ ملف PDF بنجاح (${result.pageCount} صفحة • ${result.totalRecords} سجل)")
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر حفظ ملف PDF على الجهاز"))
            } finally {
                _isPdfExporting.value = false
            }
        }
    }

    fun shareOperationsAndDatabasePdf(
        context: Context,
        scope: PdfExportScope = PdfExportScope.FULL_ALL
    ) {
        if (_isPdfExporting.value) return
        val staff = uiState.value.activeStaff
        viewModelScope.launch {
            _isPdfExporting.value = true
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching { repo.checkpointDatabaseWal() }
                    val payload = repo.exportBackupPayload()
                    DatabaseAndOperationsPdfExporter.generatePdf(
                        context = context,
                        payload = payload,
                        scope = scope,
                        actingStaffName = staff?.name ?: "الإدارة",
                        includeProfitsAndCosts = staff?.canViewProfits ?: false
                    )
                }
                ExportAndShareHelper.shareFile(
                    context = context,
                    file = result.file,
                    mimeType = "application/pdf",
                    chooserTitle = "مشاركة / طباعة ${scope.title}"
                )
                _messages.emit(
                    UiMessage.Info("تم تجهيز ملف PDF (${result.pageCount} صفحة • ${result.totalRecords} سجل)")
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر إنشاء ملف PDF"))
            } finally {
                _isPdfExporting.value = false
            }
        }
    }

    fun exportRoomInvoicesPdf(
        context: Context,
        includeSales: Boolean = true,
        includePurchases: Boolean = true,
        printDirectly: Boolean = false
    ) {
        if (_isPdfExporting.value) return
        viewModelScope.launch {
            _isPdfExporting.value = true
            try {
                val res = withContext(Dispatchers.IO) {
                    runCatching { repo.checkpointDatabaseWal() }
                    RoomInvoicePdfExporter.exportRoomRecordsToPdf(
                        context = context,
                        recordDao = repo.recordDao,
                        settings = uiState.value.settings,
                        includeSales = includeSales,
                        includePurchases = includePurchases
                    )
                }
                if (printDirectly) {
                    ExportAndShareHelper.printPdfFile(context, res.file, "طباعة فواتير Room")
                } else {
                    ExportAndShareHelper.shareFile(
                        context = context,
                        file = res.file,
                        mimeType = "application/pdf",
                        chooserTitle = "مشاركة / طباعة فواتير Room (PDFBox)"
                    )
                }
                _messages.emit(
                    UiMessage.Info("تم تصدير فواتير Room عبر PDFBox (${res.pageCount} صفحة • ${res.salesCount} مبيعات • ${res.purchasesCount} مشتريات)")
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر تصدير فواتير Room إلى PDF"))
            } finally {
                _isPdfExporting.value = false
            }
        }
    }

    fun saveRoomInvoicesPdfToUri(
        context: Context,
        uri: Uri,
        includeSales: Boolean = true,
        includePurchases: Boolean = true
    ) {
        if (_isPdfExporting.value) return
        viewModelScope.launch {
            _isPdfExporting.value = true
            try {
                val res = withContext(Dispatchers.IO) {
                    runCatching { repo.checkpointDatabaseWal() }
                    val generated = RoomInvoicePdfExporter.exportRoomRecordsToPdf(
                        context = context,
                        recordDao = repo.recordDao,
                        settings = uiState.value.settings,
                        includeSales = includeSales,
                        includePurchases = includePurchases
                    )
                    RoomInvoicePdfExporter.copyPdfToUri(context, generated.file, uri)
                    generated
                }
                _messages.emit(
                    UiMessage.Info("تم حفظ سجل فواتير Room بصيغة PDF (${res.pageCount} صفحة • ${res.salesCount} مبيعات • ${res.purchasesCount} مشتريات)")
                )
            } catch (e: Exception) {
                _messages.emit(UiMessage.Error(e.localizedMessage ?: "تعذر حفظ ملف PDF من Room"))
            } finally {
                _isPdfExporting.value = false
            }
        }
    }

    // MAMO AI (Groq GPT + Grounded Offline Intelligence + Audit Logs)
    fun setSelectedAiModel(modelId: String) {
        if (GroqAiService.SUPPORTED_MODELS.any { it.id == modelId }) {
            _selectedAiModel.value = modelId
        }
    }

    fun clearAiChat() {
        _aiMessages.value = emptyList()
    }

    fun askGroqAi(question: String) {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank() || _isAiLoading.value) return
        val modelId = _selectedAiModel.value
        val previousHistory = _aiMessages.value
        val staff = uiState.value.activeStaff
        val canViewProfits = staff?.canViewProfits ?: false
        val userMsg = AiChatMessage(isUser = true, content = cleanQuestion, modelId = modelId)
        _aiMessages.value = previousHistory + userMsg
        _isAiLoading.value = true

        viewModelScope.launch {
            val topProducts = getTopSellingProducts(5)
            val systemPrompt = MamoAiTools.buildGroundedSystemPrompt(uiState.value, canViewProfits, topProducts)

            val replyContent: String
            var usedOffline = false
            if (!groqAiService.hasConfiguredKey()) {
                usedOffline = true
                replyContent = MamoAiTools.generateOfflineAnswer(cleanQuestion, uiState.value, canViewProfits, topProducts)
            } else {
                when (val result = groqAiService.sendChatCompletion(modelId, systemPrompt, previousHistory, cleanQuestion)) {
                    is GroqAiResult.Success -> {
                        replyContent = result.reply
                    }
                    is GroqAiResult.Failure -> {
                        usedOffline = true
                        val offline = MamoAiTools.generateOfflineAnswer(cleanQuestion, uiState.value, canViewProfits, topProducts)
                        replyContent = "$offline\n\n(ملاحظة الاتصال السحابي: ${result.errorMessage})"
                    }
                }
            }

            _aiMessages.value = _aiMessages.value + AiChatMessage(
                isUser = false,
                content = replyContent,
                modelId = if (usedOffline) "MAMO-Offline" else modelId,
                isError = false
            )
            runCatching {
                repo.saveAiLog(
                    staffName = staff?.name ?: "زائر",
                    modelId = if (usedOffline) "MAMO-Offline" else modelId,
                    prompt = cleanQuestion,
                    responseSummary = replyContent,
                    wasOfflineFallback = usedOffline
                )
            }
            _isAiLoading.value = false
        }
    }

    // OFFLINE AI VOICE ASSISTANT (100% Local — Zero Cloud AI)
    fun updateVoiceScreenContext(
        section: com.example.ui.screens.ErpSection,
        subTabLabel: String = "",
        searchQuery: String = "",
        activeCategory: String = ""
    ) {
        voiceCoordinator.updateScreenContext(section, subTabLabel, searchQuery, activeCategory)
    }

    fun openVoiceQuickSheet() = voiceCoordinator.openQuickSheet()

    fun closeVoiceQuickSheet() = voiceCoordinator.closeQuickSheet()

    fun openVoiceModelManager() = voiceCoordinator.openModelManager()

    fun closeVoiceModelManager() = voiceCoordinator.closeModelManager()

    fun refreshVoicePermissionsAndModels() = voiceCoordinator.refreshPermissionAndModels()

    fun saveFloatingVoiceMicPosition(xFraction: Float, yFraction: Float) =
        voiceCoordinator.saveFloatingMicPosition(xFraction, yFraction)

    fun startOfflineVoiceListening() {
        voiceCoordinator.startVoiceListening { transcript ->
            submitOfflineVoiceCommand(transcript)
        }
    }

    fun stopOfflineVoiceListeningAndProcess() {
        voiceCoordinator.stopListeningAndProcess { transcript ->
            submitOfflineVoiceCommand(transcript)
        }
    }

    fun cancelOfflineVoiceListening() = voiceCoordinator.cancelListening()

    fun submitOfflineVoiceCommand(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val st = uiState.value
        voiceCoordinator.submitTextOrVoiceCommand(
            rawText = clean,
            state = st,
            staff = st.activeStaff,
            isAppLocked = isAppLocked.value,
            isVerifiedOwner = _verifiedAccess.value.isVerifiedOwner,
            customCategories = customCategories.value
        )
        viewModelScope.launch {
            runCatching {
                repo.saveAiLog(
                    staffName = st.activeStaff?.name ?: "زائر",
                    modelId = voiceState.value.loadedLlmModelId ?: "MAMO-Offline-Voice",
                    prompt = clean,
                    responseSummary = voiceState.value.statusDetailAr,
                    wasOfflineFallback = true
                )
            }
        }
    }

    fun confirmPendingVoiceExecution() {
        val st = uiState.value
        voiceCoordinator.confirmPendingExecution(
            state = st,
            staff = st.activeStaff,
            onPostSale = { lines, paymentMethod, paidAmount, partyId, customerName, notes ->
                postSaleInvoice(
                    lines = lines,
                    invoiceDiscount = 0.0,
                    paymentMethod = paymentMethod,
                    paidAmount = paidAmount,
                    partyId = partyId,
                    customerName = customerName,
                    customerPhone = "",
                    notes = notes,
                    dueDateMs = null
                )
            },
            onPostPurchase = { lines, paymentMethod, paidAmount, partyId, supplierName, notes ->
                postPurchaseInvoice(
                    lines = lines,
                    invoiceDiscount = 0.0,
                    paymentMethod = paymentMethod,
                    paidAmount = paidAmount,
                    partyId = partyId,
                    supplierName = supplierName,
                    supplierPhone = "",
                    notes = notes,
                    dueDateMs = null,
                    purchaseDateMs = System.currentTimeMillis()
                )
            },
            onCompletedNotice = { msg ->
                viewModelScope.launch {
                    scheduleInstantDeviceSave("أمر صوتي: $msg")
                    _messages.emit(UiMessage.Info(msg))
                }
            }
        )
    }

    fun cancelPendingVoiceExecution() = voiceCoordinator.cancelPendingExecution()

    fun retryLastOfflineVoiceCommand() {
        val st = uiState.value
        voiceCoordinator.retryLastCommand(
            state = st,
            staff = st.activeStaff,
            isAppLocked = isAppLocked.value,
            isVerifiedOwner = _verifiedAccess.value.isVerifiedOwner,
            customCategories = customCategories.value
        )
    }

    fun clearOfflineVoiceChat() = voiceCoordinator.clearConversation()

    fun speakVoiceText(text: String) = voiceCoordinator.speakText(text)

    fun stopVoiceSpeech() = voiceCoordinator.stopSpeaking()

    fun downloadOfflineVoiceModel(spec: com.example.voice.OfflineModelSpec) {
        voiceCoordinator.downloadCatalogModel(spec) { notice ->
            viewModelScope.launch { _messages.emit(UiMessage.Info(notice)) }
        }
    }

    fun cancelOfflineModelDownload() = voiceCoordinator.cancelDownload()

    fun importOfflineVoiceModel(
        uri: Uri,
        displayName: String,
        type: com.example.voice.OfflineAiModelType
    ) {
        voiceCoordinator.importLocalModel(uri, displayName, type) { notice ->
            viewModelScope.launch { _messages.emit(UiMessage.Info(notice)) }
        }
    }

    fun deleteOfflineVoiceModel(model: com.example.voice.InstalledOfflineModel) {
        voiceCoordinator.deleteModel(model) { notice ->
            viewModelScope.launch { _messages.emit(UiMessage.Info(notice)) }
        }
    }

    fun selectOfflineVoiceModel(model: com.example.voice.InstalledOfflineModel) =
        voiceCoordinator.setActiveModel(model)

    fun unloadOfflineVoiceModelsFromRam() {
        voiceCoordinator.unloadModelsFromRam { notice ->
            viewModelScope.launch { _messages.emit(UiMessage.Info(notice)) }
        }
    }

    fun updateOfflineVoiceSettings(
        transform: (com.example.voice.VoiceSettingsState) -> com.example.voice.VoiceSettingsState
    ) = voiceCoordinator.updateSettings(transform)

    private fun requireActiveStaff(onError: ((String) -> Unit)? = null): StaffUserEntity? {
        val staff = uiState.value.activeStaff
        if (staff == null || isAppLocked.value) {
            val msg = if (isAppLocked.value) {
                "التطبيق مقفل — يرجى فتح القفل بكلمة المرور أو البصمة."
            } else {
                "يرجى تسجيل الدخول بحسابك المحلي أولاً."
            }
            emitError(msg)
            onError?.invoke(msg)
            return null
        }
        return staff
    }

    private fun emitError(msg: String) {
        viewModelScope.launch { _messages.emit(UiMessage.Error(msg)) }
    }

    private suspend fun runAction(
        successMessage: String,
        onError: ((String) -> Unit)? = null,
        block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit
    ) {
        try {
            kotlinx.coroutines.coroutineScope { block() }
            scheduleInstantDeviceSave(successMessage)
            _messages.emit(UiMessage.Info(successMessage))
        } catch (e: Exception) {
            val errorText = e.localizedMessage ?: "حدث خطأ غير متوقع"
            onError?.invoke(errorText)
            _messages.emit(UiMessage.Error(errorText))
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceCoordinator.shutdown()
    }

    companion object {
        fun provideFactory(context: Context, currentUserId: String): ViewModelProvider.Factory {
            val appCtx = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val deps = MamoStartupContainer.getOrInitBlocking(appCtx)
                    return MamoViewModel(
                        repo = deps.repo,
                        syncRepo = deps.syncRepo,
                        prefsRepo = deps.prefsRepo,
                        currentUserId = currentUserId,
                        appContext = appCtx,
                        firebaseAuth = deps.auth,
                        usageTracker = deps.usageTracker,
                        connectivityMonitor = deps.connectivityMonitor
                    ) as T
                }
            }
        }
    }

    private data class CorePart1(
        val settings: StoreSettingsEntity,
        val staffUsers: List<StaffUserEntity>,
        val activeStaffId: Long?,
        val selectedTheme: Mamo3dThemeStyle,
        val products: List<ProductEntity>
    )

    private data class CorePart2(
        val parties: List<PartyEntity>,
        val invoices: List<InvoiceWithItems>,
        val stockMovements: List<StockMovementEntity>,
        val cashTransactions: List<CashTransactionEntity>,
        val cashboxBalance: Double
    )

    private data class CorePart3(
        val expenses: List<ExpenseEntity>,
        val debtPayments: List<DebtPaymentEntity>,
        val auditLogs: List<AuditLogEntity>,
        val chartRange: ChartRange,
        val isSyncing: Boolean
    )
}

data class MamoAppDependencies(
    val auth: FirebaseAuth,
    val credentialManager: CredentialManager,
    val repo: AccountingRepository,
    val syncRepo: FirestoreSyncRepository,
    val prefsRepo: UserPreferencesRepository,
    val initialDarkTheme: Boolean,
    val initialThemeStyle: Mamo3dThemeStyle = if (initialDarkTheme) Mamo3dThemeStyle.MIDNIGHT_GOLD_3D else Mamo3dThemeStyle.ROYAL_NAVY_LIGHT,
    val usageTracker: FirestoreUsageTracker? = null,
    val connectivityMonitor: NetworkConnectivityMonitor? = null
)

object MamoStartupContainer {
    @Volatile
    private var cached: MamoAppDependencies? = null

    val isReady: Boolean
        get() = cached != null

    fun currentOrNull(): MamoAppDependencies? = cached

    fun rebindDatabase(reopenedDb: MamoDatabase) {
        cached?.repo?.rebindDatabase(reopenedDb)
    }

    suspend fun warmUp(context: Context): MamoAppDependencies {
        cached?.let { return it }
        return withContext(Dispatchers.IO) {
            getOrInitBlocking(context)
        }
    }

    fun getOrInitBlocking(context: Context): MamoAppDependencies {
        cached?.let { return it }
        return synchronized(this) {
            cached?.let { return it }
            val appContext = context.applicationContext
            runCatching { FirebaseApp.initializeApp(appContext) }
            val auth = Firebase.auth
            val db = MamoDatabase.getInstance(appContext)
            runCatching { db.openHelper.writableDatabase }
            val repo = AccountingRepository(db)
            val databaseId = appContext.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(databaseId)
            runCatching {
                val cacheSettings = PersistentCacheSettings.newBuilder()
                    .setSizeBytes(40L * 1024L * 1024L)
                    .build()
                val fsSettings = FirebaseFirestoreSettings.Builder(firestore.firestoreSettings)
                    .setLocalCacheSettings(cacheSettings)
                    .build()
                firestore.firestoreSettings = fsSettings
            }
            val usageTracker = FirestoreUsageTracker(appContext)
            val connectivityMonitor = NetworkConnectivityMonitor(appContext)
            val syncRepo = FirestoreSyncRepository(firestore, auth, usageTracker)
            val prefsRepo = UserPreferencesRepository(appContext)
            val initialTheme = kotlinx.coroutines.runBlocking {
                runCatching { prefsRepo.selectedTheme.first() }.getOrDefault(Mamo3dThemeStyle.ROYAL_NAVY_LIGHT)
            }
            val credentialManager = CredentialManager.create(appContext)
            MamoAppDependencies(
                auth = auth,
                credentialManager = credentialManager,
                repo = repo,
                syncRepo = syncRepo,
                prefsRepo = prefsRepo,
                initialDarkTheme = initialTheme.isDark,
                initialThemeStyle = initialTheme,
                usageTracker = usageTracker,
                connectivityMonitor = connectivityMonitor
            ).also { cached = it }
        }
    }
}
