package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.StaffRole
import com.example.data.repository.ComprehensiveReportsBundle
import com.example.data.repository.FinancialReportEngine
import com.example.data.repository.ReportModuleType
import com.example.data.repository.ReportPeriodPreset
import com.example.data.repository.ReportTone
import com.example.ui.MamoMainUiState
import com.example.ui.MamoViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.PdfExportCenterDialog
import com.example.ui.screens.reports.CapitalFinancialPositionScreen
import com.example.ui.screens.reports.CashboxStatementScreen
import com.example.ui.screens.reports.DrillDownModalSheet
import com.example.ui.screens.reports.ExpensesAndDrawingsScreen
import com.example.ui.screens.reports.InventoryStocktakeReportScreen
import com.example.ui.screens.reports.LocalFinancialAnalyticsScreen
import com.example.ui.screens.reports.MonthlyArchivesScreen
import com.example.ui.screens.reports.PeriodDashboardScreen
import com.example.ui.screens.reports.PurchasesDetailedReportScreen
import com.example.ui.screens.reports.ReportExportBar
import com.example.ui.screens.reports.ReportExportBuilder
import com.example.ui.screens.reports.ReportHeaderBanner
import com.example.ui.screens.reports.ReportKpiTile
import com.example.ui.screens.reports.ReportPalette
import com.example.ui.screens.reports.SalesDetailedReportScreen
import com.example.ui.screens.reports.TrueProfitDetailedScreen
import com.example.ui.screens.reports.toneColor
import com.example.utils.ArabicFormatters
import com.example.utils.PdfExportScope
import java.util.Calendar

@Composable
fun ReportsScreen(
    state: MamoMainUiState,
    viewModel: MamoViewModel,
    onNavigateToSection: (sectionName: String, tabIndex: Int) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val cur = state.settings.currencySymbol
    val staff = state.activeStaff
    val canSeeProfits = staff?.canViewProfits == true || staff?.role == StaffRole.OWNER
    val canApproveStocktake = staff?.role == StaffRole.OWNER ||
        staff?.canApproveStocktake == true ||
        staff?.canManageSettings == true
    val canWrite = staff != null && staff.role != StaffRole.AUDITOR

    val bundle by viewModel.comprehensiveReportsBundle.collectAsStateWithLifecycle()
    val periodPreset by viewModel.reportPeriodPreset.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedReportMonth.collectAsStateWithLifecycle()
    val customRange by viewModel.customReportRange.collectAsStateWithLifecycle()

    var selectedModule by remember { mutableStateOf<ReportModuleType?>(null) }
    var activeDrillDownKey by remember { mutableStateOf<String?>(null) }
    var showFullPdfDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedModule != null) {
        selectedModule = null
    }

    LaunchedEffect(Unit) {
        viewModel.voiceScreenCommandEvents.collect { evt ->
            if (evt.targetSection == ErpSection.REPORTS) {
                val q = evt.description.orEmpty() + " " + evt.searchQuery.orEmpty()
                when {
                    q.contains("دورية") || q.contains("يومي") || q.contains("شهري") -> selectedModule = ReportModuleType.PERIOD_DASHBOARD
                    q.contains("مبيعات") -> selectedModule = ReportModuleType.SALES_REPORT
                    q.contains("مشتريات") -> selectedModule = ReportModuleType.PURCHASES_REPORT
                    q.contains("أرباح") || q.contains("ارباح") -> selectedModule = ReportModuleType.TRUE_PROFIT_REPORT
                    q.contains("مصاريف") || q.contains("مصروف") || q.contains("سحب") -> selectedModule = ReportModuleType.EXPENSES_DRAWINGS_REPORT
                    q.contains("صندوق") -> selectedModule = ReportModuleType.CASHBOX_STATEMENT
                    q.contains("جرد") || q.contains("مخزون") -> selectedModule = ReportModuleType.COMPREHENSIVE_INVENTORY
                    q.contains("رأس المال") || q.contains("راس المال") || q.contains("مركز") || q.contains("ميزانية") ->
                        selectedModule = ReportModuleType.CAPITAL_FINANCIAL_POSITION
                    q.contains("رسم") || q.contains("رسوم") || q.contains("تحليل") -> selectedModule = ReportModuleType.LOCAL_FINANCIAL_ANALYTICS
                    q.contains("أرشيف") || q.contains("ارشيف") -> selectedModule = ReportModuleType.MONTHLY_ARCHIVES
                }
            }
        }
    }

    val recentMonthOptions = remember(bundle.archives) {
        val list = linkedSetOf<String>()
        val cal = Calendar.getInstance()
        repeat(12) {
            list.add(FinancialReportEngine.formatYearMonth(cal.timeInMillis))
            cal.add(Calendar.MONTH, -1)
        }
        bundle.archives.forEach { list.add(it.yearMonth) }
        list.toList().sortedDescending()
    }

    val openCustomDateRangePicker = {
        val nowCal = Calendar.getInstance()
        val startCal = Calendar.getInstance().apply {
            timeInMillis = customRange?.first ?: (nowCal.timeInMillis - 7L * 86_400_000L)
        }
        DatePickerDialog(
            context,
            { _, sy, sm, sd ->
                val pickedStart = Calendar.getInstance().apply {
                    set(sy, sm, sd, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val endCal = Calendar.getInstance().apply {
                    timeInMillis = maxOf(pickedStart, customRange?.second ?: nowCal.timeInMillis)
                }
                DatePickerDialog(
                    context,
                    { _, ey, em, ed ->
                        val pickedEnd = Calendar.getInstance().apply {
                            set(ey, em, ed, 23, 59, 59)
                            set(Calendar.MILLISECOND, 999)
                        }.timeInMillis
                        viewModel.selectReportPeriodPreset(
                            preset = ReportPeriodPreset.CUSTOM,
                            customStartMs = pickedStart,
                            customEndMs = pickedEnd
                        )
                    },
                    endCal.get(Calendar.YEAR),
                    endCal.get(Calendar.MONTH),
                    endCal.get(Calendar.DAY_OF_MONTH)
                ).apply { setTitle("اختر تاريخ النهاية") }.show()
            },
            startCal.get(Calendar.YEAR),
            startCal.get(Calendar.MONTH),
            startCal.get(Calendar.DAY_OF_MONTH)
        ).apply { setTitle("اختر تاريخ البداية") }.show()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reports_screen_root"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val currentModule = selectedModule
        if (currentModule == null) {
            item {
                ReportsHubBanner(
                    periodLabel = bundle.periodFilter.label,
                    onOpenPdfPackage = { showFullPdfDialog = true }
                )
            }

            item {
                PeriodFilterRow(
                    selectedPreset = periodPreset,
                    selectedMonth = selectedMonth,
                    monthOptions = recentMonthOptions,
                    onSelectPreset = { preset ->
                        if (preset == ReportPeriodPreset.CUSTOM) {
                            openCustomDateRangePicker()
                        } else {
                            viewModel.selectReportPeriodPreset(preset)
                        }
                    },
                    onSelectMonth = { ym ->
                        viewModel.selectReportPeriodPreset(ReportPeriodPreset.SPECIFIC_MONTH, yearMonth = ym)
                    }
                )
            }

            item {
                HubExecutiveKpiStrip(
                    bundle = bundle,
                    cur = cur,
                    canSeeProfits = canSeeProfits,
                    onOpenDrillDown = { key -> activeDrillDownKey = key }
                )
            }

            item {
                Text(
                    "مركز التقارير المالية والمحاسبية الشامل (10 وحدات متكاملة)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ReportPalette.GoldBright
                )
            }

            item {
                ReportsModuleGrid(
                    bundle = bundle,
                    cur = cur,
                    canSeeProfits = canSeeProfits,
                    onSelectModule = { module -> selectedModule = module }
                )
            }
        } else {
            item {
                ReportHeaderBanner(
                    numberBadge = currentModule.numberBadge,
                    title = currentModule.title,
                    subtitle = currentModule.subtitle,
                    periodLabel = bundle.periodFilter.label,
                    onBack = { selectedModule = null }
                )
            }

            item {
                PeriodFilterRow(
                    selectedPreset = periodPreset,
                    selectedMonth = selectedMonth,
                    monthOptions = recentMonthOptions,
                    onSelectPreset = { preset ->
                        if (preset == ReportPeriodPreset.CUSTOM) {
                            openCustomDateRangePicker()
                        } else {
                            viewModel.selectReportPeriodPreset(preset)
                        }
                    },
                    onSelectMonth = { ym ->
                        viewModel.selectReportPeriodPreset(ReportPeriodPreset.SPECIFIC_MONTH, yearMonth = ym)
                    }
                )
            }

            item {
                val payload = remember(currentModule, bundle, cur, canSeeProfits) {
                    ReportExportBuilder.buildForModule(
                        module = currentModule,
                        bundle = bundle,
                        cur = cur,
                        canViewProfits = canSeeProfits
                    )
                }
                ReportExportBar(
                    onExportPdf = {
                        viewModel.exportRichReportPdf(
                            context = context,
                            title = payload.title,
                            periodLabel = payload.periodLabel,
                            summaryRows = payload.summaryRows,
                            tableHeaders = payload.pdfTableHeaders,
                            tableRows = payload.pdfTableRows,
                            subtitleNote = payload.subtitleNote
                        )
                    },
                    onExportXlsx = {
                        viewModel.exportReportXlsx(
                            context = context,
                            filePrefix = payload.filePrefix,
                            periodLabel = payload.periodLabel,
                            sheets = payload.xlsxSheets
                        )
                    },
                    onPrint = {
                        viewModel.printRichReportPdf(
                            context = context,
                            title = payload.title,
                            periodLabel = payload.periodLabel,
                            summaryRows = payload.summaryRows,
                            tableHeaders = payload.pdfTableHeaders,
                            tableRows = payload.pdfTableRows,
                            subtitleNote = payload.subtitleNote
                        )
                    }
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (currentModule) {
                        ReportModuleType.PERIOD_DASHBOARD -> PeriodDashboardScreen(
                            bundle = bundle,
                            cur = cur,
                            canViewProfits = canSeeProfits,
                            onOpenDrillDown = { activeDrillDownKey = it }
                        )
                        ReportModuleType.SALES_REPORT -> SalesDetailedReportScreen(
                            bundle = bundle,
                            cur = cur,
                            canViewProfits = canSeeProfits,
                            onOpenDrillDown = { activeDrillDownKey = it }
                        )
                        ReportModuleType.PURCHASES_REPORT -> PurchasesDetailedReportScreen(
                            bundle = bundle,
                            cur = cur,
                            onOpenDrillDown = { activeDrillDownKey = it }
                        )
                        ReportModuleType.TRUE_PROFIT_REPORT -> TrueProfitDetailedScreen(
                            bundle = bundle,
                            cur = cur,
                            canViewProfits = canSeeProfits,
                            onOpenDrillDown = { activeDrillDownKey = it }
                        )
                        ReportModuleType.EXPENSES_DRAWINGS_REPORT -> ExpensesAndDrawingsScreen(
                            bundle = bundle,
                            cur = cur,
                            onOpenDrillDown = { activeDrillDownKey = it }
                        )
                        ReportModuleType.CASHBOX_STATEMENT -> CashboxStatementScreen(
                            bundle = bundle,
                            cur = cur,
                            onSelectCashAccount = { viewModel.selectReportCashAccount(it) },
                            onOpenDrillDown = { activeDrillDownKey = it }
                        )
                        ReportModuleType.COMPREHENSIVE_INVENTORY -> InventoryStocktakeReportScreen(
                            bundle = bundle,
                            cur = cur,
                            canViewProfits = canSeeProfits,
                            canApproveStocktake = canApproveStocktake,
                            canWrite = canWrite,
                            onSubmitUnitStockCount = { prodId, unitQty, unitName, factor, notes ->
                                viewModel.submitUnitStockCount(prodId, unitQty, unitName, factor, notes)
                            },
                            onApproveStockCount = { viewModel.approveStockCount(it) },
                            onOpenDrillDown = { activeDrillDownKey = it }
                        )
                        ReportModuleType.CAPITAL_FINANCIAL_POSITION -> CapitalFinancialPositionScreen(
                            bundle = bundle,
                            cur = cur,
                            canViewProfits = canSeeProfits,
                            onOpenDrillDown = { activeDrillDownKey = it }
                        )
                        ReportModuleType.LOCAL_FINANCIAL_ANALYTICS -> LocalFinancialAnalyticsScreen(
                            bundle = bundle,
                            cur = cur,
                            canViewProfits = canSeeProfits,
                            onOpenDrillDown = { activeDrillDownKey = it }
                        )
                        ReportModuleType.MONTHLY_ARCHIVES -> MonthlyArchivesScreen(
                            bundle = bundle,
                            cur = cur,
                            canViewProfits = canSeeProfits,
                            canWrite = canWrite,
                            onArchiveCurrentMonth = { ym -> viewModel.archiveMonthNow(ym) },
                            onAutoArchiveCompleted = { viewModel.ensureCompletedMonthsAutoArchived() },
                            onExportArchivePdf = { arch ->
                                val exp = ReportExportBuilder.buildSingleArchiveExport(arch, cur, canSeeProfits)
                                viewModel.exportRichReportPdf(
                                    context = context,
                                    title = exp.title,
                                    periodLabel = exp.periodLabel,
                                    summaryRows = exp.summaryRows,
                                    subtitleNote = exp.subtitleNote
                                )
                            },
                            onExportArchiveXlsx = { arch ->
                                val exp = ReportExportBuilder.buildSingleArchiveExport(arch, cur, canSeeProfits)
                                viewModel.exportReportXlsx(
                                    context = context,
                                    filePrefix = exp.filePrefix,
                                    periodLabel = exp.periodLabel,
                                    sheets = exp.xlsxSheets
                                )
                            }
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }

    val activePayload = activeDrillDownKey?.let { bundle.drillDowns[it] }
    if (activePayload != null) {
        DrillDownModalSheet(
            payload = activePayload,
            onDismiss = { activeDrillDownKey = null },
            onNavigateToSource = { sectionName, tabIdx ->
                activeDrillDownKey = null
                onNavigateToSection(sectionName, tabIdx)
            }
        )
    }

    if (showFullPdfDialog) {
        PdfExportCenterDialog(
            viewModel = viewModel,
            initialScope = PdfExportScope.FULL_ALL,
            onDismiss = { showFullPdfDialog = false }
        )
    }
}

@Composable
private fun ReportsHubBanner(
    periodLabel: String,
    onOpenPdfPackage: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ReportPalette.Gold.copy(alpha = 0.5f), RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        listOf(ReportPalette.CharcoalDeep, ReportPalette.CharcoalElevated, ReportPalette.CharcoalSurface)
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "نظام المامو المالي والمحاسبي",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = ReportPalette.GoldBright
                    )
                    Text(
                        "MAMO Financial & Inventory Reports • متجر خردوات المامو",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ReportPalette.Emerald.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, ReportPalette.Emerald.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(14.dp), tint = ReportPalette.Emerald)
                        Text("SQLite محلي", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ReportPalette.Emerald)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "الفترة النشطة: $periodLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = ReportPalette.Gold
                )
                OutlinedButton(
                    onClick = onOpenPdfPackage,
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.65f))
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp), tint = ReportPalette.GoldBright)
                    Spacer(Modifier.width(5.dp))
                    Text("الملف الشامل PDF", color = ReportPalette.GoldBright, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PeriodFilterRow(
    selectedPreset: ReportPeriodPreset,
    selectedMonth: String,
    monthOptions: List<String>,
    onSelectPreset: (ReportPeriodPreset) -> Unit,
    onSelectMonth: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ReportPeriodPreset.entries, key = { it.name }) { preset ->
                FilterChip(
                    selected = selectedPreset == preset,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.arabicLabel) },
                    leadingIcon = if (preset == ReportPeriodPreset.CUSTOM) {
                        { Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("period_chip_${preset.name}")
                )
            }
        }
        if (selectedPreset == ReportPeriodPreset.SPECIFIC_MONTH) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(monthOptions, key = { it }) { ym ->
                    FilterChip(
                        selected = ym == selectedMonth,
                        onClick = { onSelectMonth(ym) },
                        label = { Text(ym) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HubExecutiveKpiStrip(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    canSeeProfits: Boolean,
    onOpenDrillDown: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportKpiTile(
                label = "صافي المبيعات",
                value = ArabicFormatters.formatMoney(bundle.salesReport.netSalesExTax, cur),
                hint = "${bundle.salesReport.invoiceCount} فاتورة • اضغط للتفاصيل",
                tone = ReportTone.PROFIT,
                icon = Icons.Default.PointOfSale,
                testTag = "hub_kpi_sales",
                onClick = { onOpenDrillDown("SALES_NET") },
                modifier = Modifier.weight(1f)
            )
            ReportKpiTile(
                label = if (canSeeProfits) "صافي الربح التشغيلي" else "رصيد الصندوق",
                value = if (canSeeProfits) {
                    ArabicFormatters.formatMoney(bundle.trueProfitReport.netOperatingProfit, cur)
                } else {
                    ArabicFormatters.formatMoney(bundle.cashboxStatement.closingBalance, cur)
                },
                hint = if (canSeeProfits) {
                    "مجمل: ${ArabicFormatters.formatMoney(bundle.trueProfitReport.grossProfit, cur)}"
                } else {
                    bundle.cashboxStatement.selectedAccountName
                },
                tone = if (!canSeeProfits || bundle.trueProfitReport.netOperatingProfit >= 0) ReportTone.GOLD else ReportTone.LOSS,
                icon = Icons.AutoMirrored.Filled.TrendingUp,
                testTag = "hub_kpi_profit",
                onClick = { onOpenDrillDown(if (canSeeProfits) "COGS_NET" else "CASHBOX_LEDGER") },
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportKpiTile(
                label = if (canSeeProfits) "قيمة المخزون بالتكلفة" else "أصناف المخزون",
                value = if (canSeeProfits) {
                    ArabicFormatters.formatMoney(bundle.inventoryReport.totalValuationAtCost, cur)
                } else {
                    "${bundle.inventoryReport.activeProductCount} صنف"
                },
                hint = "نواقص: ${bundle.inventoryReport.lowStockCount} • جرد معلق: ${bundle.inventoryReport.pendingStockCountSessions}",
                tone = ReportTone.GOLD,
                icon = Icons.Default.Inventory2,
                testTag = "hub_kpi_inventory",
                onClick = { onOpenDrillDown("INVENTORY_VALUATION") },
                modifier = Modifier.weight(1f)
            )
            ReportKpiTile(
                label = "السيولة النقدية الحالية",
                value = ArabicFormatters.formatMoney(bundle.cashboxStatement.globalSystemCashBalance, cur),
                hint = "ذمم عملاء: ${ArabicFormatters.formatMoney(bundle.capitalPosition.receivablesFromCustomers, cur)}",
                tone = ReportTone.PROFIT,
                icon = Icons.Default.AccountBalanceWallet,
                testTag = "hub_kpi_cashbox",
                onClick = { onOpenDrillDown("CASHBOX_LEDGER") },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ReportsModuleGrid(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    canSeeProfits: Boolean,
    onSelectModule: (ReportModuleType) -> Unit
) {
    val modules = ReportModuleType.entries
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cols = when {
            maxWidth >= 900.dp -> 3
            maxWidth >= 500.dp -> 2
            else -> 1
        }
        val chunked = modules.chunked(cols)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            chunked.forEach { rowModules ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowModules.forEach { mod ->
                        ReportModuleCard(
                            module = mod,
                            bundle = bundle,
                            cur = cur,
                            canSeeProfits = canSeeProfits,
                            onClick = { onSelectModule(mod) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(cols - rowModules.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportModuleCard(
    module: ReportModuleType,
    bundle: ComprehensiveReportsBundle,
    cur: String,
    canSeeProfits: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lockedByRbac = module.requiresProfitPermission && !canSeeProfits
    val icon: ImageVector = when (module) {
        ReportModuleType.PERIOD_DASHBOARD -> Icons.Default.Assessment
        ReportModuleType.SALES_REPORT -> Icons.Default.PointOfSale
        ReportModuleType.PURCHASES_REPORT -> Icons.Default.ShoppingBag
        ReportModuleType.TRUE_PROFIT_REPORT -> Icons.AutoMirrored.Filled.TrendingUp
        ReportModuleType.EXPENSES_DRAWINGS_REPORT -> Icons.Default.Payments
        ReportModuleType.CASHBOX_STATEMENT -> Icons.Default.AccountBalanceWallet
        ReportModuleType.COMPREHENSIVE_INVENTORY -> Icons.Default.Inventory2
        ReportModuleType.CAPITAL_FINANCIAL_POSITION -> Icons.Default.AccountBalance
        ReportModuleType.LOCAL_FINANCIAL_ANALYTICS -> Icons.Default.BarChart
        ReportModuleType.MONTHLY_ARCHIVES -> Icons.Default.Archive
    }
    val metricPair: Pair<String, ReportTone> = when (module) {
        ReportModuleType.PERIOD_DASHBOARD ->
            ArabicFormatters.formatMoney(bundle.periodDashboard.activePeriod.netSales, cur) to ReportTone.GOLD
        ReportModuleType.SALES_REPORT ->
            ArabicFormatters.formatMoney(bundle.salesReport.netSalesExTax, cur) to ReportTone.PROFIT
        ReportModuleType.PURCHASES_REPORT ->
            ArabicFormatters.formatMoney(bundle.purchasesReport.netPurchases, cur) to ReportTone.NEUTRAL
        ReportModuleType.TRUE_PROFIT_REPORT ->
            if (canSeeProfits) {
                ArabicFormatters.formatMoney(bundle.trueProfitReport.netOperatingProfit, cur) to
                    if (bundle.trueProfitReport.netOperatingProfit >= 0) ReportTone.PROFIT else ReportTone.LOSS
            } else "مقيد للمدير" to ReportTone.WARN
        ReportModuleType.EXPENSES_DRAWINGS_REPORT ->
            ArabicFormatters.formatMoney(bundle.expensesDrawingsReport.totalOperatingExpenses, cur) to ReportTone.LOSS
        ReportModuleType.CASHBOX_STATEMENT ->
            ArabicFormatters.formatMoney(bundle.cashboxStatement.closingBalance, cur) to ReportTone.GOLD
        ReportModuleType.COMPREHENSIVE_INVENTORY ->
            if (canSeeProfits) {
                ArabicFormatters.formatMoney(bundle.inventoryReport.totalValuationAtCost, cur) to ReportTone.GOLD
            } else {
                "${bundle.inventoryReport.activeProductCount} صنف" to ReportTone.GOLD
            }
        ReportModuleType.CAPITAL_FINANCIAL_POSITION ->
            if (canSeeProfits) {
                ArabicFormatters.formatMoney(bundle.capitalPosition.totalOwnerEquity, cur) to
                    if (bundle.capitalPosition.isBalanced) ReportTone.PROFIT else ReportTone.WARN
            } else "مقيد للمدير" to ReportTone.WARN
        ReportModuleType.LOCAL_FINANCIAL_ANALYTICS ->
            "${bundle.offlineAnalytics.timeSeries.size} فترة تحليلية" to ReportTone.GOLD
        ReportModuleType.MONTHLY_ARCHIVES ->
            "${bundle.archives.size} شهر مؤرشف" to ReportTone.GOLD
    }

    GlassCard(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("report_card_${module.name}")
            .clickable(onClick = onClick),
        borderColor = ReportPalette.Gold.copy(alpha = 0.42f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ReportPalette.CharcoalElevated)
                            .border(1.dp, ReportPalette.Gold.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            module.numberBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            color = ReportPalette.GoldBright
                        )
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = ReportPalette.GoldBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (lockedByRbac) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "يتطلب صلاحية الأرباح",
                        tint = ReportPalette.Amber,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = module.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = module.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metricPair.first,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = toneColor(metricPair.second),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
