package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ApprovalStatus
import com.example.data.local.StaffRole
import com.example.security.MembershipStatus
import com.example.security.VerifiedStoreAccess
import com.example.ui.MamoMainUiState
import com.example.ui.MamoViewModel
import com.example.ui.UiMessage
import com.example.ui.components.DraggableFloatingVoiceMic
import com.example.ui.components.Mamo3dBackground
import com.example.ui.components.OfflineModelManagerDialog
import com.example.ui.components.VoiceQuickOverlaySheet
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.LocalMamoIcons
import com.example.ui.theme.MamoThemeIcons
import com.example.utils.ArabicFormatters
import com.example.utils.IntruderCaptureManager

private val PosHeaderDark = Color(0xFF1C262B)
private val PosLimeGreen = Color(0xFF9CE02A)
private val PosNavInactive = Color(0xFFB0BEC5)
private val PosAlertDot = Color(0xFFF59E2D)

enum class ErpSection(
    val title: String,
    val icon: ImageVector
) {
    DASHBOARD("الرئيسية", Icons.Default.Dashboard),
    SALES("المبيعات", Icons.Default.PointOfSale),
    INVOICES_HUB("الفواتير", Icons.AutoMirrored.Filled.ReceiptLong),
    PURCHASES("المشتريات", Icons.Default.AddShoppingCart),
    INVENTORY("المخزون", Icons.Default.Inventory2),
    PARTIES("الأطراف والديون", Icons.Default.People),
    CASH_EXPENSES("الصندوق والمصاريف", Icons.Default.AccountBalance),
    REPORTS("التقارير", Icons.Default.Assessment),
    AI_ASSISTANT("المساعد الذكي", Icons.Default.AutoAwesome),
    CLOUD_QUOTA_STATS("إحصائيات السحابة", Icons.Default.QueryStats),
    SETTINGS("الإعدادات", Icons.Default.Settings),
    USER_MANAGEMENT("إدارة المستخدمين", Icons.Default.ManageAccounts),
    SHA_FINGERPRINTS("بصمات SHA", Icons.Default.Fingerprint),
    DATABASE_ADMIN("قاعدة البيانات", Icons.Default.Storage),
    RESTORE_DATABASE("استعادة القاعدة", Icons.Default.Restore);

    fun themedIcon(icons: MamoThemeIcons): ImageVector = when (this) {
        DASHBOARD -> icons.dashboard
        SALES -> Icons.Default.PointOfSale
        INVOICES_HUB -> icons.sales
        PURCHASES -> icons.purchases
        INVENTORY -> icons.inventory
        PARTIES -> icons.parties
        CASH_EXPENSES -> icons.cash
        REPORTS -> icons.reports
        AI_ASSISTANT -> icons.aiAssistant
        CLOUD_QUOTA_STATS -> Icons.Default.QueryStats
        SETTINGS -> icons.settings
        USER_MANAGEMENT -> Icons.Default.ManageAccounts
        SHA_FINGERPRINTS -> icons.security
        DATABASE_ADMIN -> Icons.Default.Storage
        RESTORE_DATABASE -> Icons.Default.Restore
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainErpShell(
    state: MamoMainUiState,
    viewModel: MamoViewModel,
    verifiedAccess: VerifiedStoreAccess,
    googleEmail: String?,
    onLockStaff: () -> Unit,
    onSignOutGoogle: () -> Unit
) {
    var currentSection by remember { mutableStateOf(ErpSection.DASHBOARD) }
    var openSaleCreator by remember { mutableStateOf(false) }
    var openPurchaseCreator by remember { mutableStateOf(false) }
    var openExpenseDialog by remember { mutableStateOf(false) }
    var openInventoryNewItem by remember { mutableStateOf(false) }
    var openInventoryStocktake by remember { mutableStateOf(false) }
    var partiesInitialTab by remember { mutableIntStateOf(0) }
    var cashInitialTab by remember { mutableIntStateOf(0) }
    var invoicesHubInitialTab by remember { mutableIntStateOf(0) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var focusSecurityCameraNonce by remember { mutableIntStateOf(0) }

    val context = LocalContext.current
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val intruderCameraEnabled by viewModel.intruderCameraEnabled.collectAsStateWithLifecycle()
    val intruderCaptures by viewModel.intruderCaptures.collectAsStateWithLifecycle()
    val isSecurityCameraActive = intruderCameraEnabled && IntruderCaptureManager.hasCameraPermission(context)

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(currentSection) {
        viewModel.updateVoiceScreenContext(section = currentSection)
    }

    LaunchedEffect(Unit) {
        viewModel.voiceNavigationRequests.collect { req ->
            currentSection = req.targetSection
            when (req.targetSection) {
                ErpSection.SALES -> if (req.openCreator) openSaleCreator = true
                ErpSection.PURCHASES -> if (req.openCreator) openPurchaseCreator = true
                ErpSection.INVENTORY -> if (req.openCreator) openInventoryNewItem = true
                ErpSection.PARTIES -> req.subTabIndex?.let { partiesInitialTab = it.coerceIn(0, 2) }
                ErpSection.CASH_EXPENSES -> {
                    req.subTabIndex?.let { cashInitialTab = it.coerceIn(0, 3) }
                    if (req.openCreator) openExpenseDialog = true
                }
                ErpSection.INVOICES_HUB -> req.subTabIndex?.let { invoicesHubInitialTab = it.coerceIn(0, 2) }
                else -> Unit
            }
        }
    }

    BackHandler(enabled = currentSection != ErpSection.DASHBOARD) {
        currentSection = ErpSection.DASHBOARD
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            when (msg) {
                is UiMessage.Info -> snackbarHostState.showSnackbar(msg.text)
                is UiMessage.Error -> snackbarHostState.showSnackbar("تنبيه: ${msg.text}")
            }
        }
    }

    val storeMembers by viewModel.storeMembers.collectAsStateWithLifecycle()
    val backupPrefs by viewModel.backupAndCloudPrefs.collectAsStateWithLifecycle()
    val isLocalOwner = state.activeStaff?.role == StaffRole.OWNER ||
        state.activeStaff?.canManageSettings == true ||
        verifiedAccess.isVerifiedOwner
    val isVerifiedOwner = isLocalOwner
    val pendingLocalCount = state.staffUsers.count { it.approvalStatus == ApprovalStatus.PENDING }
    val pendingCloudCount = if (backupPrefs.firebaseCloudEnabled && verifiedAccess.isVerifiedOwner) {
        storeMembers.count { it.status == MembershipStatus.PENDING.wireValue }
    } else 0
    val pendingApprovalsCount = if (!isLocalOwner) 0 else pendingLocalCount + pendingCloudCount

    LaunchedEffect(currentSection, isLocalOwner, verifiedAccess.canViewShaDiagnostics) {
        val ownerOnlySection = currentSection == ErpSection.USER_MANAGEMENT ||
            currentSection == ErpSection.DATABASE_ADMIN ||
            currentSection == ErpSection.RESTORE_DATABASE
        val shaRestricted = currentSection == ErpSection.SHA_FINGERPRINTS &&
            !verifiedAccess.canViewShaDiagnostics && !isLocalOwner
        if ((ownerOnlySection && !isLocalOwner) || shaRestricted) {
            currentSection = ErpSection.DASHBOARD
        }
    }
    val totalAlertsCount = state.dashboardMetrics.lowStockCount +
        state.dashboardMetrics.overdueDebtsCount +
        pendingApprovalsCount

    val overflowTabs = buildList {
        add(ErpSection.INVOICES_HUB)
        add(ErpSection.PURCHASES)
        add(ErpSection.REPORTS)
        add(ErpSection.PARTIES)
        add(ErpSection.CASH_EXPENSES)
        add(ErpSection.AI_ASSISTANT)
        if (backupPrefs.firebaseCloudEnabled) {
            add(ErpSection.CLOUD_QUOTA_STATS)
        }
        add(ErpSection.SETTINGS)
        if (isLocalOwner) {
            add(ErpSection.USER_MANAGEMENT)
            add(ErpSection.DATABASE_ADMIN)
            add(ErpSection.RESTORE_DATABASE)
        }
        if (verifiedAccess.canViewShaDiagnostics) {
            add(ErpSection.SHA_FINGERPRINTS)
        }
    }

    val density = LocalDensity.current
    var isWide by remember { mutableStateOf(false) }

    val storeTitle = state.settings.storeName.trim().ifBlank { "خردوات المامو" }
    val mamoIcons = LocalMamoIcons.current
    val mamoColors = LocalMamoColors.current
    val topBarColor = if (mamoColors.isDark) mamoColors.backdropTop else PosHeaderDark
    val topAccent = if (mamoColors.isDark) mamoColors.gold else PosLimeGreen

    Mamo3dBackground(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                val wide = with(density) { size.width.toDp() >= 840.dp }
                if (wide != isWide) isWide = wide
            }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = mamoIcons.store,
                                contentDescription = storeTitle,
                                tint = topAccent,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = storeTitle,
                                color = topAccent,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (currentSection != ErpSection.DASHBOARD) {
                                Text(
                                    text = "• ${currentSection.title}",
                                    color = Color(0xFFD5E0E6),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = topBarColor,
                        titleContentColor = Color.White,
                        actionIconContentColor = Color.White
                    ),
                    actions = {
                        // Offline Voice Assistant quick header trigger
                        IconButton(
                            onClick = { viewModel.openVoiceQuickSheet() },
                            modifier = Modifier.testTag("topbar_voice_mic_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "المساعد الصوتي المحلي",
                                tint = topAccent,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Notification bell with alert indicator
                        IconButton(
                            onClick = {
                                currentSection = when {
                                    state.dashboardMetrics.lowStockCount > 0 -> ErpSection.INVENTORY
                                    state.dashboardMetrics.overdueDebtsCount > 0 -> {
                                        partiesInitialTab = 2
                                        ErpSection.PARTIES
                                    }
                                    pendingApprovalsCount > 0 && isVerifiedOwner -> ErpSection.USER_MANAGEMENT
                                    else -> ErpSection.INVENTORY
                                }
                            },
                            modifier = Modifier.testTag("topbar_notifications_btn")
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "التنبيهات",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                                if (totalAlertsCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .offset(x = 1.dp, y = (-1).dp)
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(PosAlertDot)
                                    )
                                }
                            }
                        }

                        // Security Camera icon inside the app (opens Security Camera card in Settings)
                        IconButton(
                            onClick = {
                                currentSection = ErpSection.SETTINGS
                                focusSecurityCameraNonce++
                            },
                            modifier = Modifier.testTag("topbar_security_camera_btn")
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = Icons.Default.CameraFront,
                                    contentDescription = "كاميرا الحماية الأمنية",
                                    tint = if (isSecurityCameraActive) PosLimeGreen else Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                                if (intruderCaptures.isNotEmpty() || isSecurityCameraActive) {
                                    Box(
                                        modifier = Modifier
                                            .offset(x = 1.dp, y = (-1).dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (intruderCaptures.isNotEmpty()) PosAlertDot else PosLimeGreen
                                            )
                                    )
                                }
                            }
                        }

                        // Visible Lock App quick pill (available to Owner and every Employee)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = topAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, topAccent.copy(alpha = 0.72f)),
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onLockStaff)
                                .minimumInteractiveComponentSize()
                                .testTag("topbar_lock_app_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "قفل التطبيق",
                                    tint = topAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "قفل",
                                    color = topAccent,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        // Settings gear icon
                        IconButton(
                            onClick = { currentSection = ErpSection.SETTINGS },
                            modifier = Modifier.testTag("topbar_settings_btn")
                        ) {
                            Icon(
                                imageVector = mamoIcons.settings,
                                contentDescription = "الإعدادات",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        if (!isWide) {
                            Box {
                                IconButton(
                                    onClick = { moreMenuExpanded = true },
                                    modifier = Modifier.testTag("more_sections_menu")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Menu,
                                        contentDescription = "القائمة",
                                        tint = Color.White
                                    )
                                }
                                DropdownMenu(
                                    expanded = moreMenuExpanded,
                                    onDismissRequest = { moreMenuExpanded = false }
                                ) {
                                    overflowTabs.forEach { sec ->
                                        val label = if (sec == ErpSection.USER_MANAGEMENT && pendingApprovalsCount > 0) {
                                            "${sec.title} ($pendingApprovalsCount)"
                                        } else sec.title
                                        DropdownMenuItem(
                                            text = { Text(label, style = MaterialTheme.typography.titleSmall) },
                                            leadingIcon = { Icon(sec.themedIcon(mamoIcons), contentDescription = null) },
                                            onClick = {
                                                currentSection = sec
                                                moreMenuExpanded = false
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "قفل التطبيق",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Lock, contentDescription = null)
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onLockStaff()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (state.isDarkTheme) "الوضع النهاري" else "الوضع الليلي",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (state.isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            viewModel.toggleDarkTheme()
                                            moreMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!isWide) {
                    PosHardwareBottomBar(
                        currentSection = currentSection,
                        onSelectSection = { currentSection = it }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWide) {
                    NavigationRail(
                        containerColor = topBarColor,
                        contentColor = Color.White
                    ) {
                        ErpSection.entries
                            .filter { sec ->
                                when (sec) {
                                    ErpSection.USER_MANAGEMENT -> isLocalOwner
                                    ErpSection.SHA_FINGERPRINTS -> verifiedAccess.canViewShaDiagnostics
                                    ErpSection.DATABASE_ADMIN -> isLocalOwner
                                    ErpSection.RESTORE_DATABASE -> isLocalOwner
                                    ErpSection.CLOUD_QUOTA_STATS -> backupPrefs.firebaseCloudEnabled
                                    else -> true
                                }
                            }
                            .forEach { sec ->
                                val selected = currentSection == sec
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentSection = sec },
                                    icon = {
                                        Icon(
                                            imageVector = sec.themedIcon(mamoIcons),
                                            contentDescription = sec.title,
                                            tint = if (selected) topAccent else PosNavInactive
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = sec.title,
                                            color = if (selected) topAccent else PosNavInactive,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    state.activeStaff?.let { active ->
                        val assignedTasks = remember(active) {
                            if (active.role == StaffRole.OWNER) {
                                "صلاحيات الإدارة الكاملة"
                            } else {
                                buildList {
                                    add("المبيعات")
                                    if (active.canManageInventory) add("المخزون")
                                    if (active.canViewProfits) add("الأرباح")
                                    if (active.canManageExpenses) add("المصاريف")
                                    if (active.canCancelInvoices) add("إلغاء الفواتير")
                                    if (active.canEditPrices) add("الأسعار")
                                    if (active.canWithdrawDeposit) add("الصندوق")
                                    if (active.canApproveStocktake) add("اعتماد الجرد")
                                }.joinToString(" • ")
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, mamoColors.gold.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("active_staff_session_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${active.name} • ${ArabicFormatters.staffRoleLabel(active.role)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (active.role == StaffRole.AUDITOR) {
                                            "وضع المراقب (عرض فقط — التعديل والإضافة معطلان)"
                                        } else {
                                            "المهام: $assignedTasks"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = mamoColors.gold.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, mamoColors.gold.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(onClick = onLockStaff)
                                        .minimumInteractiveComponentSize()
                                        .testTag("staff_workspace_lock_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "قفل والعودة لتسجيل الدخول",
                                            tint = mamoColors.gold,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "قفل وخروج",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (currentSection) {
                            ErpSection.DASHBOARD -> DashboardScreen(
                                state = state,
                                viewModel = viewModel,
                                onQuickNewSale = {
                                    openSaleCreator = true
                                    currentSection = ErpSection.SALES
                                },
                                onQuickNewPurchase = {
                                    openPurchaseCreator = true
                                    currentSection = ErpSection.PURCHASES
                                },
                                onQuickAddItem = {
                                    openInventoryNewItem = true
                                    currentSection = ErpSection.INVENTORY
                                },
                                onQuickStocktake = {
                                    openInventoryStocktake = true
                                    currentSection = ErpSection.INVENTORY
                                },
                                onQuickNewExpense = {
                                    cashInitialTab = 1
                                    openExpenseDialog = true
                                    currentSection = ErpSection.CASH_EXPENSES
                                },
                                onQuickDebtPayment = {
                                    partiesInitialTab = 2
                                    currentSection = ErpSection.PARTIES
                                },
                                onNavigateInventoryAlerts = {
                                    currentSection = ErpSection.INVENTORY
                                },
                                onNavigateDebts = {
                                    partiesInitialTab = 2
                                    currentSection = ErpSection.PARTIES
                                },
                                onOpenSales = {
                                    currentSection = ErpSection.SALES
                                },
                                onOpenInvoicesHub = {
                                    currentSection = ErpSection.INVOICES_HUB
                                },
                                onOpenPurchases = {
                                    currentSection = ErpSection.PURCHASES
                                },
                                onOpenReports = {
                                    currentSection = ErpSection.REPORTS
                                }
                            )
                            ErpSection.SALES -> SalesScreen(
                                state = state,
                                viewModel = viewModel,
                                openCreatorInitially = openSaleCreator,
                                onCreatorHandled = { openSaleCreator = false }
                            )
                            ErpSection.INVOICES_HUB -> InvoicesHubScreen(
                                state = state,
                                viewModel = viewModel,
                                initialTab = invoicesHubInitialTab,
                                openSaleCreatorInitially = openSaleCreator,
                                onSaleCreatorHandled = { openSaleCreator = false },
                                openPurchaseCreatorInitially = openPurchaseCreator,
                                onPurchaseCreatorHandled = { openPurchaseCreator = false }
                            )
                            ErpSection.PURCHASES -> PurchasesScreen(
                                state = state,
                                viewModel = viewModel,
                                openCreatorInitially = openPurchaseCreator,
                                onCreatorHandled = { openPurchaseCreator = false }
                            )
                            ErpSection.INVENTORY -> InventoryScreen(
                                state = state,
                                viewModel = viewModel,
                                openNewProductInitially = openInventoryNewItem,
                                onNewProductHandled = { openInventoryNewItem = false },
                                openStocktakeInitially = openInventoryStocktake,
                                onStocktakeHandled = { openInventoryStocktake = false }
                            )
                            ErpSection.PARTIES -> PartiesAndDebtsScreen(
                                state = state,
                                viewModel = viewModel,
                                initialTab = partiesInitialTab
                            )
                            ErpSection.CASH_EXPENSES -> CashAndExpensesScreen(
                                state = state,
                                viewModel = viewModel,
                                initialTab = cashInitialTab,
                                openExpenseDialogInitially = openExpenseDialog,
                                onExpenseDialogHandled = { openExpenseDialog = false }
                            )
                            ErpSection.REPORTS -> ReportsScreen(
                                state = state,
                                viewModel = viewModel,
                                onNavigateToSection = { sectionName, tabIdx ->
                                    when (sectionName) {
                                        "SALES" -> currentSection = ErpSection.SALES
                                        "PURCHASES" -> currentSection = ErpSection.PURCHASES
                                        "INVENTORY" -> currentSection = ErpSection.INVENTORY
                                        "PARTIES" -> {
                                            partiesInitialTab = tabIdx.coerceIn(0, 2)
                                            currentSection = ErpSection.PARTIES
                                        }
                                        "CASH_EXPENSES" -> {
                                            cashInitialTab = tabIdx.coerceIn(0, 3)
                                            currentSection = ErpSection.CASH_EXPENSES
                                        }
                                        "INVOICES_HUB" -> {
                                            invoicesHubInitialTab = tabIdx.coerceIn(0, 2)
                                            currentSection = ErpSection.INVOICES_HUB
                                        }
                                    }
                                }
                            )
                            ErpSection.AI_ASSISTANT -> AiAssistantScreen(state = state, viewModel = viewModel)
                            ErpSection.CLOUD_QUOTA_STATS -> FirestoreUsageStatsScreen(state = state, viewModel = viewModel)
                            ErpSection.SETTINGS -> SettingsAndSecurityScreen(
                                state = state,
                                viewModel = viewModel,
                                verifiedAccess = verifiedAccess,
                                googleEmail = googleEmail,
                                focusSecurityCameraNonce = focusSecurityCameraNonce,
                                onOpenUserManagement = if (isLocalOwner) {
                                    { currentSection = ErpSection.USER_MANAGEMENT }
                                } else null,
                                onOpenDatabaseAdmin = if (isLocalOwner) {
                                    { currentSection = ErpSection.DATABASE_ADMIN }
                                } else null,
                                onOpenRestoreDatabase = if (isLocalOwner) {
                                    { currentSection = ErpSection.RESTORE_DATABASE }
                                } else null,
                                onOpenShaFingerprints = if (verifiedAccess.canViewShaDiagnostics) {
                                    { currentSection = ErpSection.SHA_FINGERPRINTS }
                                } else null,
                                onOpenCloudQuotaStats = { currentSection = ErpSection.CLOUD_QUOTA_STATS },
                                onLockStaff = onLockStaff,
                                onSignOutGoogle = onSignOutGoogle
                            )
                            ErpSection.USER_MANAGEMENT -> UserManagementScreen(
                                state = state,
                                viewModel = viewModel,
                                verifiedAccess = verifiedAccess
                            )
                            ErpSection.SHA_FINGERPRINTS -> ShaFingerprintsDisplayScreen(
                                isVerifiedOwner = verifiedAccess.canViewShaDiagnostics || isLocalOwner,
                                googleEmail = googleEmail,
                                authStatusMessage = null,
                                isAuthError = false,
                                isSetupStep = false,
                                onContinue = { currentSection = ErpSection.DASHBOARD }
                            )
                            ErpSection.DATABASE_ADMIN -> DatabaseAdminScreen(
                                state = state,
                                viewModel = viewModel,
                                verifiedAccess = verifiedAccess,
                                googleEmail = googleEmail,
                                onOpenCloudQuotaStats = { currentSection = ErpSection.CLOUD_QUOTA_STATS },
                                onOpenRestoreDatabase = { currentSection = ErpSection.RESTORE_DATABASE }
                            )
                            ErpSection.RESTORE_DATABASE -> RestoreDatabaseScreen(
                                state = state,
                                viewModel = viewModel,
                                verifiedAccess = verifiedAccess,
                                onBackToSettings = { currentSection = ErpSection.SETTINGS }
                            )
                        }
                    }
                }
            }
        }

            // Shared Draggable Floating 3D Microphone across all ERP screens (except full-screen Assistant)
            if (currentSection != ErpSection.AI_ASSISTANT) {
                DraggableFloatingVoiceMic(
                    voiceState = voiceState,
                    onOpenQuickAssistant = { viewModel.openVoiceQuickSheet() },
                    onPersistPosition = { xFrac, yFrac ->
                        viewModel.saveFloatingVoiceMicPosition(xFrac, yFrac)
                    }
                )
            }

            // Contextual Quick Voice Overlay Bottom Sheet
            if (voiceState.isQuickSheetOpen) {
                VoiceQuickOverlaySheet(
                    voiceState = voiceState,
                    onDismiss = { viewModel.closeVoiceQuickSheet() },
                    onStartListening = { viewModel.startOfflineVoiceListening() },
                    onStopListening = { viewModel.stopOfflineVoiceListeningAndProcess() },
                    onCancelListening = { viewModel.cancelOfflineVoiceListening() },
                    onSubmitText = { text -> viewModel.submitOfflineVoiceCommand(text) },
                    onConfirmAction = { viewModel.confirmPendingVoiceExecution() },
                    onCancelAction = { viewModel.cancelPendingVoiceExecution() },
                    onRetryLast = { viewModel.retryLastOfflineVoiceCommand() },
                    onClearChat = { viewModel.clearOfflineVoiceChat() },
                    onSpeakText = { text -> viewModel.speakVoiceText(text) },
                    onStopSpeaking = { viewModel.stopVoiceSpeech() },
                    onOpenModelManager = { viewModel.openVoiceModelManager() },
                    onOpenFullAssistantScreen = {
                        viewModel.closeVoiceQuickSheet()
                        currentSection = ErpSection.AI_ASSISTANT
                    },
                    onPermissionGranted = { viewModel.refreshVoicePermissionsAndModels() }
                )
            }

            // Offline Whisper / GGUF Model Manager & Voice Preferences Dialog
            if (voiceState.isModelManagerOpen) {
                OfflineModelManagerDialog(
                    voiceState = voiceState,
                    onDismiss = { viewModel.closeVoiceModelManager() },
                    onDownloadModel = { spec -> viewModel.downloadOfflineVoiceModel(spec) },
                    onCancelDownload = { viewModel.cancelOfflineModelDownload() },
                    onImportLocalModel = { uri, name, type ->
                        viewModel.importOfflineVoiceModel(uri, name, type)
                    },
                    onDeleteModel = { model -> viewModel.deleteOfflineVoiceModel(model) },
                    onSelectModel = { model -> viewModel.selectOfflineVoiceModel(model) },
                    onUnloadFromRam = { viewModel.unloadOfflineVoiceModelsFromRam() },
                    onUpdateSettings = { transform -> viewModel.updateOfflineVoiceSettings(transform) }
                )
            }
        }
    }
}

private data class PosNavTabSpec(
    val label: String,
    val icon: ImageVector,
    val targetSection: ErpSection,
    val matchesSections: Set<ErpSection>,
    val tag: String
)

@Composable
private fun PosHardwareBottomBar(
    currentSection: ErpSection,
    onSelectSection: (ErpSection) -> Unit
) {
    val mamoIcons = LocalMamoIcons.current
    val mamoColors = LocalMamoColors.current
    val barColor = if (mamoColors.isDark) mamoColors.backdropTop else PosHeaderDark
    val activeAccent = if (mamoColors.isDark) mamoColors.gold else PosLimeGreen

    val tabs = listOf(
        PosNavTabSpec(
            label = "الرئيسية",
            icon = mamoIcons.dashboard,
            targetSection = ErpSection.DASHBOARD,
            matchesSections = setOf(ErpSection.DASHBOARD),
            tag = "bottom_nav_dashboard"
        ),
        PosNavTabSpec(
            label = "المبيعات",
            icon = Icons.Default.PointOfSale,
            targetSection = ErpSection.SALES,
            matchesSections = setOf(ErpSection.SALES),
            tag = "bottom_nav_sales"
        ),
        PosNavTabSpec(
            label = "الفواتير",
            icon = mamoIcons.sales,
            targetSection = ErpSection.INVOICES_HUB,
            matchesSections = setOf(ErpSection.INVOICES_HUB, ErpSection.PURCHASES),
            tag = "bottom_nav_invoices"
        ),
        PosNavTabSpec(
            label = "المخزون",
            icon = mamoIcons.inventory,
            targetSection = ErpSection.INVENTORY,
            matchesSections = setOf(ErpSection.INVENTORY),
            tag = "bottom_nav_inventory"
        ),
        PosNavTabSpec(
            label = "الحسابات",
            icon = mamoIcons.cash,
            targetSection = ErpSection.CASH_EXPENSES,
            matchesSections = setOf(ErpSection.CASH_EXPENSES, ErpSection.PARTIES, ErpSection.REPORTS),
            tag = "bottom_nav_accounts"
        )
    )

    Surface(
        color = barColor,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = currentSection in tab.matchesSections
                val tint = if (isSelected) activeAccent else PosNavInactive
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelectSection(tab.targetSection) }
                        .minimumInteractiveComponentSize()
                        .testTag(tab.tag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = tab.label,
                        color = tint,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(3.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(if (isSelected) activeAccent else Color.Transparent)
                    )
                }
            }
        }
    }
}
