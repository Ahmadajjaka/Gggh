package com.example.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.ComprehensiveReportsBundle
import com.example.data.repository.ReportTone
import com.example.ui.components.GlassCard
import com.example.utils.ArabicFormatters

@Composable
fun TrueProfitDetailedScreen(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    canViewProfits: Boolean,
    onOpenDrillDown: (String) -> Unit
) {
    if (!canViewProfits) {
        ProfitMaskNoticeCard("تقرير الأرباح الحقيقية محمي بصلاحية المدير")
        return
    }
    val tp = bundle.trueProfitReport

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "مجمل الربح",
            value = ArabicFormatters.formatMoney(tp.grossProfit, cur),
            hint = "هامش مجمل: ${ArabicFormatters.formatNumber(tp.grossMarginPercent)}%",
            tone = if (tp.grossProfit >= 0) ReportTone.GOLD else ReportTone.LOSS,
            testTag = "kpi_true_gross_profit",
            onClick = { onOpenDrillDown("COGS_NET") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "صافي الربح التشغيلي",
            value = ArabicFormatters.formatMoney(tp.netOperatingProfit, cur),
            hint = "هامش صافي: ${ArabicFormatters.formatNumber(tp.netMarginPercent)}%",
            tone = if (tp.netOperatingProfit >= 0) ReportTone.PROFIT else ReportTone.LOSS,
            testTag = "kpi_true_net_profit",
            onClick = { onOpenDrillDown("OPERATING_EXPENSES") },
            modifier = Modifier.weight(1f)
        )
    }

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.45f)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "قائمة الدخل والأرباح الحقيقية (معادلات معتمدة)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ReportPalette.GoldBright,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            ClickableFinancialMetricRow(
                label = "إجمالي المبيعات (قبل المرتجعات وبعد الخصومات، بدون الضريبة)",
                value = ArabicFormatters.formatMoney(tp.grossSalesBeforeReturns, cur),
                note = "خصومات: ${ArabicFormatters.formatMoney(tp.totalDiscounts, cur)} • ضريبة مستبعدة: ${ArabicFormatters.formatMoney(tp.taxExcludedFromRevenue, cur)}",
                drillDownKey = "SALES_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "(-) مرتجعات المبيعات",
                value = "- ${ArabicFormatters.formatMoney(tp.salesReturns, cur)}",
                tone = ReportTone.LOSS,
                drillDownKey = "SALES_RETURNS",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "= صافي المبيعات",
                value = ArabicFormatters.formatMoney(tp.netSales, cur),
                tone = ReportTone.GOLD,
                drillDownKey = "SALES_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "(-) صافي تكلفة البضاعة المباعة (COGS بالمتوسط المرجح)",
                value = "- ${ArabicFormatters.formatMoney(tp.netCogs, cur)}",
                note = "تكلفة المبيعات: ${ArabicFormatters.formatMoney(tp.grossCogs, cur)} − عكس تكلفة المرتجع: ${ArabicFormatters.formatMoney(tp.returnedCogs, cur)}",
                tone = ReportTone.WARN,
                drillDownKey = "COGS_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "= مجمل الربح (صافي المبيعات − COGS)",
                value = ArabicFormatters.formatMoney(tp.grossProfit, cur),
                tone = if (tp.grossProfit >= 0) ReportTone.PROFIT else ReportTone.LOSS
            )
            if (tp.otherIncome > 0.0) {
                ClickableFinancialMetricRow(
                    label = "(+) إيرادات تشغيلية أخرى",
                    value = "+ ${ArabicFormatters.formatMoney(tp.otherIncome, cur)}",
                    tone = ReportTone.PROFIT,
                    drillDownKey = "CASHBOX_LEDGER",
                    onOpenDrillDown = onOpenDrillDown
                )
            }
            ClickableFinancialMetricRow(
                label = "(-) المصاريف التشغيلية",
                value = "- ${ArabicFormatters.formatMoney(tp.operatingExpenses, cur)}",
                tone = ReportTone.LOSS,
                drillDownKey = "OPERATING_EXPENSES",
                onOpenDrillDown = onOpenDrillDown
            )
            if (tp.damagedStockLoss > 0.0 || tp.badDebtLoss > 0.0) {
                ClickableFinancialMetricRow(
                    label = "(-) خسائر التالف والديون المعدومة",
                    value = "- ${ArabicFormatters.formatMoney(tp.damagedStockLoss + tp.badDebtLoss, cur)}",
                    note = "تالف: ${ArabicFormatters.formatMoney(tp.damagedStockLoss, cur)} • ديون معدومة: ${ArabicFormatters.formatMoney(tp.badDebtLoss, cur)}",
                    tone = ReportTone.LOSS,
                    drillDownKey = "DAMAGED_AND_BAD_DEBT",
                    onOpenDrillDown = onOpenDrillDown
                )
            }
            ClickableFinancialMetricRow(
                label = "= صافي الربح التشغيلي",
                value = ArabicFormatters.formatMoney(tp.netOperatingProfit, cur),
                tone = if (tp.netOperatingProfit >= 0) ReportTone.PROFIT else ReportTone.LOSS
            )
            if (tp.inventoryAdjustmentsNet != 0.0 || tp.cashVarianceNet != 0.0) {
                ClickableFinancialMetricRow(
                    label = "(+/-) تسويات الجرد وفروقات الصندوق",
                    value = ArabicFormatters.formatMoney(tp.inventoryAdjustmentsNet + tp.cashVarianceNet, cur),
                    note = "تسوية جرد: ${ArabicFormatters.formatMoney(tp.inventoryAdjustmentsNet, cur)} • فرق صندوق: ${ArabicFormatters.formatMoney(tp.cashVarianceNet, cur)}",
                    tone = ReportTone.NEUTRAL
                )
                ClickableFinancialMetricRow(
                    label = "= صافي النتيجة النهائية",
                    value = ArabicFormatters.formatMoney(tp.finalNetResult, cur),
                    tone = if (tp.finalNetResult >= 0) ReportTone.PROFIT else ReportTone.LOSS
                )
            }
        }
    }

    GlassCard(borderColor = ReportPalette.Amber.copy(alpha = 0.45f)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "بنود مستبعدة محاسبياً من الأرباح والخسائر",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ReportPalette.Gold
            )
            ClickableFinancialMetricRow(
                label = "المشتريات (أصل مخزني لا يُحسب مصروفاً)",
                value = ArabicFormatters.formatMoney(tp.purchasesExcludedFromPl, cur),
                tone = ReportTone.NEUTRAL,
                drillDownKey = "PURCHASES_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "سحوبات المدير الشخصية (تُخفض حقوق الملكية فقط)",
                value = ArabicFormatters.formatMoney(tp.personalDrawingsExcludedFromPl, cur),
                tone = ReportTone.WARN,
                drillDownKey = "PERSONAL_DRAWINGS",
                onOpenDrillDown = onOpenDrillDown
            )
        }
    }

    if (tp.categoryProfits.isNotEmpty()) {
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("الربحية حسب التصنيف", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                tp.categoryProfits.forEach { cp ->
                    ClickableFinancialMetricRow(
                        label = cp.category,
                        value = ArabicFormatters.formatMoney(cp.grossProfit, cur),
                        note = "مبيعات: ${ArabicFormatters.formatMoney(cp.netSales, cur)} • تكلفة: ${ArabicFormatters.formatMoney(cp.netCogs, cur)} • هامش ${ArabicFormatters.formatNumber(cp.marginPercent)}%",
                        tone = if (cp.grossProfit >= 0) ReportTone.PROFIT else ReportTone.LOSS
                    )
                }
            }
        }
    }

    if (tp.productProfits.isNotEmpty()) {
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("أعلى الأصناف ربحية", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                tp.productProfits.take(15).forEach { prod ->
                    ClickableFinancialMetricRow(
                        label = "${prod.productName} (${ArabicFormatters.formatNumber(prod.netBaseQty)} ${prod.baseUnit})",
                        value = ArabicFormatters.formatMoney(prod.grossProfit, cur),
                        note = "صافي مبيعات: ${ArabicFormatters.formatMoney(prod.netRevenue, cur)} • تكلفة: ${ArabicFormatters.formatMoney(prod.netCost, cur)} • هامش: ${ArabicFormatters.formatNumber(prod.marginPercent)}%",
                        tone = if (prod.grossProfit >= 0) ReportTone.PROFIT else ReportTone.LOSS,
                        drillDownKey = "COGS_NET",
                        onOpenDrillDown = onOpenDrillDown
                    )
                }
            }
        }
    }
}

@Composable
fun ExpensesAndDrawingsScreen(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    onOpenDrillDown: (String) -> Unit
) {
    val er = bundle.expensesDrawingsReport

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "المصاريف التشغيلية",
            value = ArabicFormatters.formatMoney(er.totalOperatingExpenses, cur),
            hint = "${er.expenseCount} مصروف تشغيلي (تخصم من الربح)",
            tone = ReportTone.LOSS,
            testTag = "kpi_operating_expenses",
            onClick = { onOpenDrillDown("OPERATING_EXPENSES") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "السحوبات الشخصية للمدير",
            value = ArabicFormatters.formatMoney(er.totalPersonalDrawings, cur),
            hint = "${er.drawingsCount} سحبة (تخصم من رأس المال فقط)",
            tone = ReportTone.WARN,
            testTag = "kpi_personal_drawings",
            onClick = { onOpenDrillDown("PERSONAL_DRAWINGS") },
            modifier = Modifier.weight(1f)
        )
    }

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.4f)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "الفصل المحاسبي للمصروفات والسحوبات",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ReportPalette.GoldBright
            )
            ClickableFinancialMetricRow(
                label = "مصاريف تشغيلية مدفوعة نقداً",
                value = ArabicFormatters.formatMoney(er.cashExpenses, cur),
                tone = ReportTone.LOSS,
                drillDownKey = "OPERATING_EXPENSES",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "مصاريف مستحقة (آجلة / غير نقدية)",
                value = ArabicFormatters.formatMoney(er.unpaidExpenses, cur),
                note = "تُسجل كمصروف تشغيلي والتزام مستحق",
                tone = ReportTone.WARN,
                drillDownKey = "OPERATING_EXPENSES",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "سحوبات المدير الشخصية (غير تشغيلية)",
                value = ArabicFormatters.formatMoney(er.totalPersonalDrawings, cur),
                note = "لا تدخل المصاريف التشغيلية إطلاقاً",
                tone = ReportTone.GOLD,
                drillDownKey = "PERSONAL_DRAWINGS",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "المشتريات (مستبعدة من المصاريف)",
                value = ArabicFormatters.formatMoney(er.totalPurchasesExcluded, cur),
                note = "تظهر في حساب المخزون وتقرير المشتريات",
                tone = ReportTone.NEUTRAL,
                drillDownKey = "PURCHASES_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            if (er.totalOtherOutflows > 0.0) {
                ClickableFinancialMetricRow(
                    label = "مدفوعات نقدية أخرى",
                    value = ArabicFormatters.formatMoney(er.totalOtherOutflows, cur),
                    tone = ReportTone.NEUTRAL,
                    drillDownKey = "CASHBOX_LEDGER",
                    onOpenDrillDown = onOpenDrillDown
                )
            }
        }
    }

    if (er.expensesByCategory.isNotEmpty()) {
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("توزيع المصاريف التشغيلية حسب الفئة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                er.expensesByCategory.forEach { cat ->
                    ClickableFinancialMetricRow(
                        label = "${cat.category} (${cat.count})",
                        value = ArabicFormatters.formatMoney(cat.totalAmount, cur),
                        note = "النسبة: ${ArabicFormatters.formatNumber(cat.sharePercent)}%",
                        tone = ReportTone.LOSS,
                        drillDownKey = "OPERATING_EXPENSES",
                        onOpenDrillDown = onOpenDrillDown
                    )
                }
            }
        }
    }
}

@Composable
fun CashboxStatementScreen(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    onSelectCashAccount: (Long?) -> Unit,
    onOpenDrillDown: (String) -> Unit
) {
    val cb = bundle.cashboxStatement

    if (cb.accounts.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = cb.selectedAccountId == null,
                    onClick = { onSelectCashAccount(null) },
                    label = { Text("جميع الحسابات") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            items(cb.accounts, key = { it.id }) { acc ->
                FilterChip(
                    selected = cb.selectedAccountId == acc.id,
                    onClick = { onSelectCashAccount(acc.id) },
                    label = { Text(acc.name) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "الرصيد الافتتاحي قبل الفترة",
            value = ArabicFormatters.formatMoney(cb.openingBalanceBeforePeriod, cur),
            hint = cb.selectedAccountName,
            tone = ReportTone.NEUTRAL,
            testTag = "kpi_cashbox_opening",
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "رصيد الصندوق الختامي",
            value = ArabicFormatters.formatMoney(cb.closingBalance, cur),
            hint = if (cb.isReconciled) "متطابق محاسبياً 100%" else "يحتاج مطابقة",
            tone = if (cb.isReconciled) ReportTone.GOLD else ReportTone.LOSS,
            testTag = "kpi_cashbox_closing",
            onClick = { onOpenDrillDown("CASHBOX_LEDGER") },
            modifier = Modifier.weight(1f)
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "إجمالي المقبوضات",
            value = "+ ${ArabicFormatters.formatMoney(cb.periodInflows, cur)}",
            tone = ReportTone.PROFIT,
            onClick = { onOpenDrillDown("CASHBOX_LEDGER") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "إجمالي المدفوعات",
            value = "- ${ArabicFormatters.formatMoney(cb.periodOutflows, cur)}",
            tone = ReportTone.LOSS,
            onClick = { onOpenDrillDown("CASHBOX_LEDGER") },
            modifier = Modifier.weight(1f)
        )
    }

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.4f)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "ملخص التدفقات داخل الصندوق (${cb.selectedAccountName})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ReportPalette.GoldBright
            )
            ClickableFinancialMetricRow(
                label = "مقبوضات المبيعات الفورية",
                value = "+ ${ArabicFormatters.formatMoney(cb.cashSalesReceipts, cur)}",
                tone = ReportTone.PROFIT,
                drillDownKey = "SALES_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "تحصيل ديون العملاء",
                value = "+ ${ArabicFormatters.formatMoney(cb.debtCollectionsIn, cur)}",
                tone = ReportTone.PROFIT,
                drillDownKey = "DEBT_COLLECTIONS",
                onOpenDrillDown = onOpenDrillDown
            )
            if (cb.capitalInjectedIn > 0.0 || cb.otherIncomeIn > 0.0) {
                ClickableFinancialMetricRow(
                    label = "تمويل رأس مال وإيرادات نقدية أخرى",
                    value = "+ ${ArabicFormatters.formatMoney(cb.capitalInjectedIn + cb.otherIncomeIn, cur)}",
                    tone = ReportTone.GOLD
                )
            }
            ClickableFinancialMetricRow(
                label = "مدفوعات المشتريات وتسديد الموردين",
                value = "- ${ArabicFormatters.formatMoney(cb.purchasePaymentsOut + cb.supplierPaymentsOut, cur)}",
                note = "عند الشراء: ${ArabicFormatters.formatMoney(cb.purchasePaymentsOut, cur)} • تسديد موردين: ${ArabicFormatters.formatMoney(cb.supplierPaymentsOut, cur)}",
                tone = ReportTone.LOSS
            )
            ClickableFinancialMetricRow(
                label = "المصاريف التشغيلية النقدية",
                value = "- ${ArabicFormatters.formatMoney(cb.operatingExpenseCashOut, cur)}",
                tone = ReportTone.LOSS,
                drillDownKey = "OPERATING_EXPENSES",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "السحوبات الشخصية للمدير",
                value = "- ${ArabicFormatters.formatMoney(cb.personalDrawingsOut, cur)}",
                tone = ReportTone.WARN,
                drillDownKey = "PERSONAL_DRAWINGS",
                onOpenDrillDown = onOpenDrillDown
            )
            if (cb.saleRefundsOut > 0.0) {
                ClickableFinancialMetricRow(
                    label = "رد مبالغ مرتجعات البيع",
                    value = "- ${ArabicFormatters.formatMoney(cb.saleRefundsOut, cur)}",
                    tone = ReportTone.LOSS,
                    drillDownKey = "SALES_RETURNS",
                    onOpenDrillDown = onOpenDrillDown
                )
            }
            cb.latestClosing?.let { closing ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Text(
                    "آخر إقفال صندوق: ${ArabicFormatters.formatDateTime(closing.closingDateMs)} • المتوقع ${ArabicFormatters.formatMoney(closing.expectedBalance, cur)} | الفعلي ${ArabicFormatters.formatMoney(closing.actualCountedBalance, cur)} | الفرق ${ArabicFormatters.formatMoney(closing.varianceAmount, cur)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ReportPalette.Gold
                )
            }
        }
    }

    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "كشف الحركة التفصيلي بالرصيد التراكمي (${cb.ledgerRows.size} حركة)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (cb.ledgerRows.isEmpty()) {
                Text(
                    "لا توجد حركات صندوق مسجلة في هذه الفترة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                cb.ledgerRows.take(60).forEach { entry ->
                    val tx = entry.tx
                    val positive = tx.amountSigned >= 0.0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${ArabicFormatters.cashTxTypeLabel(tx.txType)} — ${tx.description}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${tx.accountName} • ${ArabicFormatters.formatDateTime(tx.occurredAtMs)} • ${tx.staffName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                (if (positive) "+ " else "") + ArabicFormatters.formatMoney(tx.amountSigned, cur),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = toneColor(if (positive) ReportTone.PROFIT else ReportTone.LOSS)
                            )
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = ReportPalette.Gold.copy(alpha = 0.14f),
                                border = BorderStroke(0.5.dp, ReportPalette.Gold.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    "الرصيد: ${ArabicFormatters.formatMoney(entry.runningBalance, cur)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ReportPalette.GoldBright,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                }
            }
        }
    }
}
