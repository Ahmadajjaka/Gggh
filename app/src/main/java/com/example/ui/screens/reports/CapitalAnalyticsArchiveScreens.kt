package com.example.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.MonthlyReportArchiveEntity
import com.example.data.repository.CategoryShareSlice
import com.example.data.repository.ComprehensiveReportsBundle
import com.example.data.repository.FinancialReportEngine
import com.example.data.repository.ReportTone
import com.example.ui.components.GlassCard
import com.example.utils.ArabicFormatters
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun CapitalFinancialPositionScreen(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    canViewProfits: Boolean,
    onOpenDrillDown: (String) -> Unit
) {
    if (!canViewProfits) {
        ProfitMaskNoticeCard("تقرير رأس المال والمركز المالي محمي بصلاحية المدير")
        return
    }
    val cp = bundle.capitalPosition

    GlassCard(
        borderColor = if (cp.isBalanced) ReportPalette.Emerald.copy(alpha = 0.6f) else ReportPalette.Crimson.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (cp.isBalanced) Icons.Default.Balance else Icons.Default.Warning,
                contentDescription = null,
                tint = if (cp.isBalanced) ReportPalette.Emerald else ReportPalette.Crimson,
                modifier = Modifier.size(30.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (cp.isBalanced) "الميزانية العمومية متطابقة 100%" else "يوجد فرق تسوية في الميزانية",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (cp.isBalanced) ReportPalette.Emerald else ReportPalette.Crimson
                )
                Text(
                    "صافي الأصول (${ArabicFormatters.formatMoney(cp.netAssets, cur)}) = حقوق الملكية (${ArabicFormatters.formatMoney(cp.totalOwnerEquity, cur)}) • الفرق: ${ArabicFormatters.formatMoney(cp.reconciliationDiff, cur)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "إجمالي الأصول",
            value = ArabicFormatters.formatMoney(cp.totalAssets, cur),
            hint = "نقدية + مخزون + ذمم عملاء",
            tone = ReportTone.PROFIT,
            testTag = "kpi_total_assets",
            onClick = { onOpenDrillDown("INVENTORY_VALUATION") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "إجمالي الالتزامات",
            value = ArabicFormatters.formatMoney(cp.totalLiabilities, cur),
            hint = "موردون + ضرائب + مصاريف مستحقة",
            tone = ReportTone.LOSS,
            testTag = "kpi_total_liabilities",
            onClick = { onOpenDrillDown("SUPPLIER_PAYABLES") },
            modifier = Modifier.weight(1f)
        )
    }

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.45f)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "أولاً: الأصول والموجودات",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ReportPalette.GoldBright
            )
            ClickableFinancialMetricRow(
                label = "رصيد النقدية والصناديق",
                value = ArabicFormatters.formatMoney(cp.cashAndBanks, cur),
                tone = ReportTone.GOLD,
                drillDownKey = "CASHBOX_LEDGER",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "قيمة المخزون بالتكلفة المرجحة",
                value = ArabicFormatters.formatMoney(cp.inventoryAtCost, cur),
                tone = ReportTone.GOLD,
                drillDownKey = "INVENTORY_VALUATION",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "ذمم العملاء المدينة (مبالغ لنا عند ${cp.customersWithDebtCount} زبون)",
                value = ArabicFormatters.formatMoney(cp.receivablesFromCustomers, cur),
                tone = ReportTone.PROFIT,
                drillDownKey = "CUSTOMER_RECEIVABLES",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "= إجمالي الأصول",
                value = ArabicFormatters.formatMoney(cp.totalAssets, cur),
                tone = ReportTone.PROFIT
            )
        }
    }

    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "ثانياً: الالتزامات والمطلوبات",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ReportPalette.Crimson
            )
            ClickableFinancialMetricRow(
                label = "ديون الموردين (${cp.suppliersWithDebtCount} مورد)",
                value = ArabicFormatters.formatMoney(cp.payablesToSuppliers, cur),
                tone = ReportTone.LOSS,
                drillDownKey = "SUPPLIER_PAYABLES",
                onOpenDrillDown = onOpenDrillDown
            )
            if (cp.taxPayable > 0.0) {
                ClickableFinancialMetricRow(
                    label = "ضرائب مبيعات مستحقة",
                    value = ArabicFormatters.formatMoney(cp.taxPayable, cur),
                    tone = ReportTone.WARN
                )
            }
            if (cp.unpaidExpensesPayable > 0.0) {
                ClickableFinancialMetricRow(
                    label = "مصروفات تشغيلية غير نقدية مستحقة",
                    value = ArabicFormatters.formatMoney(cp.unpaidExpensesPayable, cur),
                    tone = ReportTone.WARN,
                    drillDownKey = "OPERATING_EXPENSES",
                    onOpenDrillDown = onOpenDrillDown
                )
            }
            ClickableFinancialMetricRow(
                label = "= إجمالي الالتزامات",
                value = ArabicFormatters.formatMoney(cp.totalLiabilities, cur),
                tone = ReportTone.LOSS
            )
            ClickableFinancialMetricRow(
                label = "= صافي المركز المالي (الأصول − الالتزامات)",
                value = ArabicFormatters.formatMoney(cp.netAssets, cur),
                tone = ReportTone.GOLD
            )
        }
    }

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.45f)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "ثالثاً: رأس المال وحقوق الملكية",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ReportPalette.GoldBright
            )
            ClickableFinancialMetricRow(
                label = "رأس المال المدفوع (المُودع)",
                value = ArabicFormatters.formatMoney(cp.paidInCapital, cur),
                tone = ReportTone.GOLD,
                drillDownKey = "CASHBOX_LEDGER",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "الأرباح التشغيلية المتراكمة",
                value = ArabicFormatters.formatMoney(cp.cumulativeOperatingProfit, cur),
                tone = if (cp.cumulativeOperatingProfit >= 0) ReportTone.PROFIT else ReportTone.LOSS,
                drillDownKey = "COGS_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            if (cp.cumulativeInventoryAdjustments != 0.0 || cp.cumulativeCashVariances != 0.0) {
                ClickableFinancialMetricRow(
                    label = "تسويات الجرد وفروقات الصندوق التراكمية",
                    value = ArabicFormatters.formatMoney(cp.cumulativeInventoryAdjustments + cp.cumulativeCashVariances, cur),
                    note = "جرد: ${ArabicFormatters.formatMoney(cp.cumulativeInventoryAdjustments, cur)} • صندوق: ${ArabicFormatters.formatMoney(cp.cumulativeCashVariances, cur)}"
                )
            }
            ClickableFinancialMetricRow(
                label = "(-) مسحوبات المدير الشخصية",
                value = "- ${ArabicFormatters.formatMoney(cp.personalDrawings, cur)}",
                tone = ReportTone.WARN,
                drillDownKey = "PERSONAL_DRAWINGS",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "= إجمالي حقوق الملكية",
                value = ArabicFormatters.formatMoney(cp.totalOwnerEquity, cur),
                tone = ReportTone.PROFIT
            )
        }
    }
}

@Composable
fun LocalFinancialAnalyticsScreen(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    canViewProfits: Boolean,
    onOpenDrillDown: (String) -> Unit
) {
    val analytics = bundle.offlineAnalytics
    val points = analytics.timeSeries
    var selectedIdx by remember(points.size) { mutableIntStateOf((points.lastIndex).coerceAtLeast(0)) }
    var chartMode by remember { mutableStateOf("SALES_PURCHASES") } // vs "EXPENSES_PROFIT"

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.5f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.CloudOff, contentDescription = null, tint = ReportPalette.GoldBright)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "محرك الرسوم البيانية والتحليل المحلي (SQLite Offline 100%)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ReportPalette.GoldBright
                )
                Text(
                    "جميع المنحنيات والنسب محسوبة محلياً من قاعدة البيانات دون أي اتصال أو خدمة سحابية.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = chartMode == "SALES_PURCHASES",
                onClick = { chartMode = "SALES_PURCHASES" },
                label = { Text("المبيعات مقابل المشتريات") },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
        item {
            FilterChip(
                selected = chartMode == "EXPENSES_PROFIT",
                onClick = { chartMode = "EXPENSES_PROFIT" },
                label = { Text(if (canViewProfits) "المصاريف مقابل صافي الربح" else "المصاريف التشغيلية") },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.45f)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (chartMode == "SALES_PURCHASES") "مقارنة المبيعات والمشتريات (${analytics.periodLabel})"
                    else "المصاريف التشغيلية والربح (${analytics.periodLabel})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "المس الرسم للمؤشر",
                    style = MaterialTheme.typography.labelSmall,
                    color = ReportPalette.Gold
                )
            }

            if (points.isEmpty()) {
                Text(
                    "لا توجد بيانات كافية لرسم المخطط خلال هذه الفترة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val safeSelected = selectedIdx.coerceIn(0, points.lastIndex)
                val activePoint = points[safeSelected]

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .testTag("offline_analytics_canvas")
                        .pointerInput(points.size) {
                            detectTapGestures { offset ->
                                val slotW = size.width.toFloat() / max(1, points.size)
                                val idx = (offset.x / slotW).toInt().coerceIn(0, points.lastIndex)
                                selectedIdx = idx
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val padTop = 16f
                    val padBottom = 20f
                    val chartH = (h - padTop - padBottom).coerceAtLeast(40f)

                    val maxVal = points.maxOf { pt ->
                        when (chartMode) {
                            "SALES_PURCHASES" -> maxOf(pt.netSales, pt.netPurchases, 1.0)
                            else -> maxOf(pt.operatingExpenses, if (canViewProfits) kotlin.math.abs(pt.netProfit) else 0.0, 1.0)
                        }
                    }

                    // Horizontal subtle grid lines
                    val gridColor = Color(0xFF94A3B8).copy(alpha = 0.22f)
                    for (g in 0..4) {
                        val gy = padTop + chartH * (g / 4f)
                        drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                    }

                    val slotW = w / points.size.coerceAtLeast(1)
                    val barW = (slotW * 0.28f).coerceIn(8f, 26f)
                    val profitPath = Path()

                    points.forEachIndexed { idx, pt ->
                        val cx = idx * slotW + slotW / 2f
                        if (idx == safeSelected) {
                            drawLine(
                                color = ReportPalette.Gold.copy(alpha = 0.65f),
                                start = Offset(cx, padTop),
                                end = Offset(cx, h - padBottom),
                                strokeWidth = 2.5f
                            )
                        }

                        val primaryVal = if (chartMode == "SALES_PURCHASES") pt.netSales else pt.operatingExpenses
                        val secondaryVal = if (chartMode == "SALES_PURCHASES") pt.netPurchases
                        else if (canViewProfits) pt.netProfit.coerceAtLeast(0.0) else 0.0

                        val primaryH = ((primaryVal / maxVal) * chartH).toFloat().coerceAtLeast(2f)
                        val secondaryH = ((secondaryVal / maxVal) * chartH).toFloat().coerceAtLeast(2f)

                        val primaryColor = if (chartMode == "SALES_PURCHASES") ReportPalette.GoldBright else ReportPalette.Crimson
                        val secondaryColor = if (chartMode == "SALES_PURCHASES") Color(0xFF38BDF8) else ReportPalette.Emerald

                        drawRoundRect(
                            color = primaryColor,
                            topLeft = Offset(cx - barW - 2f, padTop + chartH - primaryH),
                            size = Size(barW, primaryH),
                            cornerRadius = CornerRadius(5f, 5f)
                        )
                        if (chartMode == "SALES_PURCHASES" || canViewProfits) {
                            drawRoundRect(
                                color = secondaryColor,
                                topLeft = Offset(cx + 2f, padTop + chartH - secondaryH),
                                size = Size(barW, secondaryH),
                                cornerRadius = CornerRadius(5f, 5f)
                            )
                        }

                        if (canViewProfits) {
                            val normProfit = ((pt.netProfit.coerceAtLeast(0.0)) / maxVal).toFloat()
                            val py = padTop + chartH - normProfit * chartH
                            if (idx == 0) profitPath.moveTo(cx, py) else profitPath.lineTo(cx, py)
                        }
                    }

                    if (canViewProfits && points.size > 1) {
                        drawPath(
                            path = profitPath,
                            color = ReportPalette.Emerald,
                            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                        )
                    }
                }

                // Selected point readout card
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ReportPalette.CharcoalElevated,
                    border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "تفاصيل النقطة: ${activePoint.detailLabel}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ReportPalette.GoldBright
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("المبيعات: ${ArabicFormatters.formatMoney(activePoint.netSales, cur)}", color = ReportPalette.GoldBright, style = MaterialTheme.typography.bodySmall)
                            Text("المشتريات: ${ArabicFormatters.formatMoney(activePoint.netPurchases, cur)}", color = Color(0xFF7DD3FC), style = MaterialTheme.typography.bodySmall)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("المصاريف: ${ArabicFormatters.formatMoney(activePoint.operatingExpenses, cur)}", color = Color(0xFFFCA5A5), style = MaterialTheme.typography.bodySmall)
                            if (canViewProfits) {
                                Text("الربح: ${ArabicFormatters.formatMoney(activePoint.netProfit, cur)}", color = Color(0xFF6EE7B7), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    SliceBreakdownCard(
        title = "حصص المبيعات حسب التصنيف",
        slices = analytics.salesByCategory,
        cur = cur,
        barColor = ReportPalette.GoldBright,
        onClick = { onOpenDrillDown("SALES_NET") }
    )

    SliceBreakdownCard(
        title = "توزيع المصاريف حسب البند",
        slices = analytics.expensesByCategory,
        cur = cur,
        barColor = ReportPalette.Crimson,
        onClick = { onOpenDrillDown("OPERATING_EXPENSES") }
    )

    SliceBreakdownCard(
        title = "نسبة الدفع النقدي مقابل الآجل والجزئي",
        slices = analytics.paymentMix,
        cur = cur,
        barColor = ReportPalette.Emerald,
        onClick = { onOpenDrillDown("SALES_CREDIT") }
    )
}

@Composable
private fun SliceBreakdownCard(
    title: String,
    slices: List<CategoryShareSlice>,
    cur: String,
    barColor: Color,
    onClick: () -> Unit
) {
    GlassCard(modifier = Modifier.clickable(onClick = onClick)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (slices.isEmpty()) {
                Text(
                    "لا توجد بيانات مسجلة ضمن هذا التصنيف.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                slices.forEach { s ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(s.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${ArabicFormatters.formatMoney(s.amount, cur)} (${s.sharePercent.roundToInt()}%)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = barColor
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (s.sharePercent.toFloat() / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MonthlyArchivesScreen(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    canViewProfits: Boolean,
    canWrite: Boolean,
    onArchiveCurrentMonth: (String) -> Unit,
    onAutoArchiveCompleted: () -> Unit,
    onExportArchivePdf: (MonthlyReportArchiveEntity) -> Unit,
    onExportArchiveXlsx: (MonthlyReportArchiveEntity) -> Unit
) {
    val archives = bundle.archives
    val currentYm = remember { FinancialReportEngine.formatYearMonth(System.currentTimeMillis()) }
    var compareNewerId by remember(archives) { mutableStateOf(archives.firstOrNull()?.yearMonth) }
    var compareOlderId by remember(archives) { mutableStateOf(archives.getOrNull(1)?.yearMonth) }

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.55f)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "نظام أرشفة التقارير الشهرية في SQLite",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = ReportPalette.GoldBright
                    )
                    Text(
                        "يؤرشف الأشهر المكتملة تلقائياً عند بداية كل شهر، مع إمكانية الحفظ اليدوي في أي وقت.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(Icons.Default.Archive, contentDescription = null, tint = ReportPalette.GoldBright)
            }
            if (canWrite) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onArchiveCurrentMonth(currentYm) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_archive_month_now"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ReportPalette.Gold,
                            contentColor = ReportPalette.CharcoalDeep
                        )
                    ) {
                        Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("أرشفة $currentYm الآن", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onAutoArchiveCompleted,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_auto_archive_check"),
                        border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Default.AutoMode, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("فحص الأشهر السابقة", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (archives.size >= 2) {
        val newer = archives.firstOrNull { it.yearMonth == compareNewerId } ?: archives[0]
        val older = archives.firstOrNull { it.yearMonth == compareOlderId && it.yearMonth != newer.yearMonth } ?: archives[1]
        val diff = remember(newer, older) { FinancialReportEngine.compareArchives(newer, older) }

        GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.45f)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "مقارنة الأداء بين شهرين مؤرشفين",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ReportPalette.GoldBright
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(archives, key = { "n_${it.yearMonth}" }) { item ->
                        FilterChip(
                            selected = item.yearMonth == newer.yearMonth,
                            onClick = { compareNewerId = item.yearMonth },
                            label = { Text("الأحدث: ${item.yearMonth}") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(archives, key = { "o_${it.yearMonth}" }) { item ->
                        FilterChip(
                            selected = item.yearMonth == older.yearMonth,
                            onClick = { compareOlderId = item.yearMonth },
                            label = { Text("السابق: ${item.yearMonth}") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                ClickableFinancialMetricRow(
                    label = "فرق صافي المبيعات (${newer.yearMonth} vs ${older.yearMonth})",
                    value = ArabicFormatters.formatMoney(diff.netSalesDelta, cur),
                    note = "التغير: ${ArabicFormatters.formatNumber(diff.netSalesDeltaPct)}%",
                    tone = if (diff.netSalesDelta >= 0) ReportTone.PROFIT else ReportTone.LOSS
                )
                if (canViewProfits) {
                    ClickableFinancialMetricRow(
                        label = "فرق صافي الربح التشغيلي",
                        value = ArabicFormatters.formatMoney(diff.netProfitDelta, cur),
                        note = "التغير: ${ArabicFormatters.formatNumber(diff.netProfitDeltaPct)}%",
                        tone = if (diff.netProfitDelta >= 0) ReportTone.PROFIT else ReportTone.LOSS
                    )
                }
                ClickableFinancialMetricRow(
                    label = "فرق المصاريف التشغيلية",
                    value = ArabicFormatters.formatMoney(diff.expensesDelta, cur),
                    tone = if (diff.expensesDelta <= 0) ReportTone.PROFIT else ReportTone.WARN
                )
                ClickableFinancialMetricRow(
                    label = "فرق الرصيد النقدي نهاية الشهر",
                    value = ArabicFormatters.formatMoney(diff.cashDelta, cur),
                    tone = if (diff.cashDelta >= 0) ReportTone.GOLD else ReportTone.LOSS
                )
            }
        }
    }

    if (archives.isEmpty()) {
        GlassCard {
            Text(
                "لا توجد تقارير شهرية مؤرشفة بعد. اضغط \"أرشفة الشهر الآن\" لحفظ نسخة معتمدة في قاعدة SQLite.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        archives.forEach { arch ->
            GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.35f)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(arch.periodLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(
                                "${if (arch.isAutoArchived) "أرشفة تلقائية" else "أرشفة يدوية"} • ${arch.archivedByStaff} • ${ArabicFormatters.formatDateTime(arch.archivedAtMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (arch.isClosed) ReportPalette.Emerald.copy(alpha = 0.16f) else ReportPalette.Gold.copy(alpha = 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(13.dp), tint = if (arch.isClosed) ReportPalette.Emerald else ReportPalette.GoldBright)
                                Text(
                                    if (arch.isClosed) "شهر مقفل" else "نسخة محفوظة",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (arch.isClosed) ReportPalette.Emerald else ReportPalette.GoldBright
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("صافي المبيعات", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(ArabicFormatters.formatMoney(arch.netSales, cur), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text("المصاريف", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(ArabicFormatters.formatMoney(arch.operatingExpenses, cur), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(if (canViewProfits) "صافي الربح" else "رصيد الصندوق", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val v = if (canViewProfits) arch.netOperatingProfit else arch.endingCashBalance
                            Text(
                                ArabicFormatters.formatMoney(v, cur),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = toneColor(if (!canViewProfits || v >= 0) ReportTone.PROFIT else ReportTone.LOSS)
                            )
                        }
                    }
                    Text(
                        "بصمة التوثيق SHA-256: ${arch.snapshotChecksumSha256.take(16)}...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onExportArchivePdf(arch) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.55f))
                        ) {
                            Text("تصدير PDF")
                        }
                        OutlinedButton(
                            onClick = { onExportArchiveXlsx(arch) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.55f))
                        ) {
                            Text("تصدير Excel")
                        }
                    }
                }
            }
        }
    }
}
