package com.example.ui.screens.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.ComprehensiveReportsBundle
import com.example.data.repository.PeriodSnapshotRow
import com.example.data.repository.ReportTone
import com.example.ui.components.GlassCard
import com.example.utils.ArabicFormatters

@Composable
fun PeriodDashboardScreen(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    canViewProfits: Boolean,
    onOpenDrillDown: (String) -> Unit
) {
    val dash = bundle.periodDashboard
    val active = dash.activePeriod

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "صافي المبيعات (${active.label})",
            value = ArabicFormatters.formatMoney(active.netSales, cur),
            hint = "مقارنة بالسابق: ${ArabicFormatters.formatNumber(dash.salesGrowthVsPreviousPct)}%",
            tone = ReportTone.PROFIT,
            testTag = "kpi_period_net_sales",
            onClick = { onOpenDrillDown("SALES_NET") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = if (canViewProfits) "صافي الربح التشغيلي" else "التحصيل النقدي",
            value = if (canViewProfits) {
                ArabicFormatters.formatMoney(active.netOperatingProfit, cur)
            } else {
                ArabicFormatters.formatMoney(active.cashCollected, cur)
            },
            hint = if (canViewProfits) {
                "النمو: ${ArabicFormatters.formatNumber(dash.profitGrowthVsPreviousPct)}%"
            } else {
                "نسبة التحصيل الفوري: ${ArabicFormatters.formatNumber(dash.collectionRatioPct)}%"
            },
            tone = if (!canViewProfits || active.netOperatingProfit >= 0.0) ReportTone.GOLD else ReportTone.LOSS,
            testTag = "kpi_period_profit",
            onClick = { onOpenDrillDown(if (canViewProfits) "COGS_NET" else "CASHBOX_LEDGER") },
            modifier = Modifier.weight(1f)
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "صافي المشتريات",
            value = ArabicFormatters.formatMoney(active.netPurchases, cur),
            hint = "${active.purchaseInvoiceCount} فاتورة شراء",
            tone = ReportTone.NEUTRAL,
            onClick = { onOpenDrillDown("PURCHASES_NET") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "المبيعات الآجلة غير المحصلة",
            value = ArabicFormatters.formatMoney(active.creditSalesOutstanding, cur),
            hint = "تُستبعد من الصندوق حتى القبض",
            tone = ReportTone.WARN,
            onClick = { onOpenDrillDown("SALES_CREDIT") },
            modifier = Modifier.weight(1f)
        )
    }

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.4f)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "مقارنة الأداء عبر الفترات الزمنية",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ReportPalette.GoldBright
            )
            val rows = listOf(
                dash.todaySnapshot,
                dash.weekSnapshot,
                dash.monthSnapshot,
                dash.yearSnapshot,
                dash.allTimeSnapshot
            )
            rows.forEach { snap ->
                PeriodSnapshotSummaryRow(
                    snap = snap,
                    cur = cur,
                    canViewProfits = canViewProfits,
                    onClick = { onOpenDrillDown("SALES_NET") }
                )
            }
        }
    }
}

@Composable
private fun PeriodSnapshotSummaryRow(
    snap: PeriodSnapshotRow,
    cur: String,
    canViewProfits: Boolean,
    onClick: () -> Unit
) {
    GlassCard(borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    snap.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ReportPalette.Gold
                )
                Text(
                    "${snap.salesInvoiceCount} بيع • ${snap.purchaseInvoiceCount} شراء",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("صافي المبيعات", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(ArabicFormatters.formatMoney(snap.netSales, cur), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text("المشتريات", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(ArabicFormatters.formatMoney(snap.netPurchases, cur), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        if (canViewProfits) "صافي الربح" else "المصاريف",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val v = if (canViewProfits) snap.netOperatingProfit else snap.operatingExpenses
                    val tone = when {
                        !canViewProfits -> ReportTone.LOSS
                        snap.netOperatingProfit >= 0 -> ReportTone.PROFIT
                        else -> ReportTone.LOSS
                    }
                    Text(
                        ArabicFormatters.formatMoney(v, cur),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = toneColor(tone)
                    )
                }
            }
            if (snap.salesReturns > 0.0 || snap.cashCollected > 0.0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "مرتجعات البيع: ${ArabicFormatters.formatMoney(snap.salesReturns, cur)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = toneColor(ReportTone.LOSS)
                    )
                    Text(
                        "نقد محصل: ${ArabicFormatters.formatMoney(snap.cashCollected, cur)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = toneColor(ReportTone.PROFIT)
                    )
                }
            }
        }
    }
}

@Composable
fun SalesDetailedReportScreen(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    canViewProfits: Boolean,
    onOpenDrillDown: (String) -> Unit
) {
    val sr = bundle.salesReport

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "صافي المبيعات",
            value = ArabicFormatters.formatMoney(sr.netSalesExTax, cur),
            hint = "${sr.invoiceCount} فاتورة معتمدة",
            tone = ReportTone.PROFIT,
            testTag = "kpi_sales_net",
            onClick = { onOpenDrillDown("SALES_NET") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "مرتجعات المبيعات",
            value = ArabicFormatters.formatMoney(sr.returnsTotal, cur),
            hint = "${sr.returnCount} عملية إرجاع",
            tone = ReportTone.LOSS,
            testTag = "kpi_sales_returns",
            onClick = { onOpenDrillDown("SALES_RETURNS") },
            modifier = Modifier.weight(1f)
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "المقبوض الفوري بالصندوق",
            value = ArabicFormatters.formatMoney(sr.cashReceivedAtSale, cur),
            hint = "نقدي (${sr.cashInvoiceCount}) • جزئي (${sr.partialInvoiceCount})",
            tone = ReportTone.GOLD,
            onClick = { onOpenDrillDown("CASHBOX_LEDGER") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "البيع الآجل غير المحصل",
            value = ArabicFormatters.formatMoney(sr.creditSalesOutstanding, cur),
            hint = "لا يُحسب مقبوضاً نقدياً حتى سداده",
            tone = ReportTone.WARN,
            onClick = { onOpenDrillDown("SALES_CREDIT") },
            modifier = Modifier.weight(1f)
        )
    }

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.4f)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "التحليل التفصيلي لحركة المبيعات",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ReportPalette.GoldBright,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            ClickableFinancialMetricRow(
                label = "إجمالي المبيعات قبل الخصم والضريبة",
                value = ArabicFormatters.formatMoney(sr.grossSalesSubtotal, cur),
                drillDownKey = "SALES_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "إجمالي الخصومات الممنوحة",
                value = "- ${ArabicFormatters.formatMoney(sr.totalDiscounts, cur)}",
                note = "خصم أسطر: ${ArabicFormatters.formatMoney(sr.lineDiscountsTotal, cur)} • خصم فواتير: ${ArabicFormatters.formatMoney(sr.invoiceDiscountsTotal, cur)}",
                tone = ReportTone.WARN
            )
            if (sr.taxCollected > 0.0) {
                ClickableFinancialMetricRow(
                    label = "ضريبة المبيعات المحصلة (التزام مستبعد من الإيراد)",
                    value = ArabicFormatters.formatMoney(sr.taxCollected, cur),
                    tone = ReportTone.NEUTRAL
                )
            }
            ClickableFinancialMetricRow(
                label = "مرتجعات المبيعات المخصومة",
                value = "- ${ArabicFormatters.formatMoney(sr.returnsTotal, cur)}",
                tone = ReportTone.LOSS,
                drillDownKey = "SALES_RETURNS",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "صافي المبيعات المحاسبي",
                value = ArabicFormatters.formatMoney(sr.netSalesExTax, cur),
                tone = ReportTone.PROFIT,
                drillDownKey = "SALES_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "تحصيلات ديون الزبائن خلال الفترة",
                value = ArabicFormatters.formatMoney(sr.debtCollectedInPeriod, cur),
                note = "تدخل الصندوق عند استلام الدفعة",
                tone = ReportTone.PROFIT,
                drillDownKey = "DEBT_COLLECTIONS",
                onOpenDrillDown = onOpenDrillDown
            )
            if (canViewProfits) {
                ClickableFinancialMetricRow(
                    label = "صافي تكلفة البضاعة المباعة (Net COGS)",
                    value = ArabicFormatters.formatMoney(sr.netCogs, cur),
                    note = "الإجمالي: ${ArabicFormatters.formatMoney(sr.grossCogs, cur)} − عكس مرتجعات: ${ArabicFormatters.formatMoney(sr.returnedCogs, cur)}",
                    tone = ReportTone.WARN,
                    drillDownKey = "COGS_NET",
                    onOpenDrillDown = onOpenDrillDown
                )
                ClickableFinancialMetricRow(
                    label = "مجمل ربح المبيعات",
                    value = ArabicFormatters.formatMoney(sr.grossProfit, cur),
                    tone = if (sr.grossProfit >= 0) ReportTone.PROFIT else ReportTone.LOSS,
                    drillDownKey = "COGS_NET",
                    onOpenDrillDown = onOpenDrillDown
                )
            }
        }
    }

    if (sr.categoryBreakdown.isNotEmpty()) {
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("المبيعات حسب التصنيف", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                sr.categoryBreakdown.forEach { cat ->
                    ClickableFinancialMetricRow(
                        label = "${cat.category} (${ArabicFormatters.formatNumber(cat.quantitySold)} وحدة)",
                        value = ArabicFormatters.formatMoney(cat.netSales, cur),
                        note = if (canViewProfits) {
                            "ربح: ${ArabicFormatters.formatMoney(cat.grossProfit, cur)} • مرتجع: ${ArabicFormatters.formatMoney(cat.returnedSales, cur)}"
                        } else {
                            "مرتجع: ${ArabicFormatters.formatMoney(cat.returnedSales, cur)}"
                        },
                        tone = ReportTone.GOLD,
                        drillDownKey = "SALES_NET",
                        onOpenDrillDown = onOpenDrillDown
                    )
                }
            }
        }
    }

    if (sr.productRows.isNotEmpty()) {
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("أداء الأصناف المباعة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                sr.productRows.take(25).forEach { prod ->
                    ClickableFinancialMetricRow(
                        label = "${prod.productName} (${ArabicFormatters.formatNumber(prod.netBaseQty)} ${prod.baseUnit})",
                        value = ArabicFormatters.formatMoney(prod.netRevenue, cur),
                        note = if (canViewProfits) {
                            "ربح: ${ArabicFormatters.formatMoney(prod.grossProfit, cur)} (${ArabicFormatters.formatNumber(prod.marginPercent)}%)"
                        } else prod.category,
                        tone = if (!canViewProfits || prod.grossProfit >= 0) ReportTone.PROFIT else ReportTone.LOSS
                    )
                }
            }
        }
    }
}

@Composable
fun PurchasesDetailedReportScreen(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    onOpenDrillDown: (String) -> Unit
) {
    val pr = bundle.purchasesReport

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "صافي المشتريات (للمخزون)",
            value = ArabicFormatters.formatMoney(pr.netPurchases, cur),
            hint = "${pr.invoiceCount} فاتورة شراء",
            tone = ReportTone.GOLD,
            testTag = "kpi_purchases_net",
            onClick = { onOpenDrillDown("PURCHASES_NET") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "مرتجعات المشتريات",
            value = ArabicFormatters.formatMoney(pr.returnsTotal, cur),
            hint = "${pr.returnCount} عملية إرجاع لمورد",
            tone = ReportTone.WARN,
            onClick = { onOpenDrillDown("PURCHASE_RETURNS") },
            modifier = Modifier.weight(1f)
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "المدفوع عند الشراء + تسديد الموردين",
            value = ArabicFormatters.formatMoney(pr.paidAtPurchase + pr.supplierDebtPaidInPeriod, cur),
            hint = "عند الشراء: ${ArabicFormatters.formatMoney(pr.paidAtPurchase, cur)}",
            tone = ReportTone.NEUTRAL,
            onClick = { onOpenDrillDown("CASHBOX_LEDGER") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "الآجل للموردين من فواتير الفترة",
            value = ArabicFormatters.formatMoney(pr.payableRemaining, cur),
            hint = "التزام دائن في المركز المالي",
            tone = ReportTone.LOSS,
            onClick = { onOpenDrillDown("SUPPLIER_PAYABLES") },
            modifier = Modifier.weight(1f)
        )
    }

    GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.45f)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "تفاصيل المشتريات والتكاليف الإضافية",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ReportPalette.GoldBright
            )
            Text(
                "تنويه محاسبي: فواتير المشتريات وتكاليف الشحن تزيد تكلفة المخزون بالمتوسط المرجح ولا تُحسب مصروفاً تشغيلياً.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            ClickableFinancialMetricRow(
                label = "قيمة البضاعة قبل الخصم والشحن",
                value = ArabicFormatters.formatMoney(pr.grossSubtotal, cur),
                drillDownKey = "PURCHASES_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "الخصومات المكتسبة من الموردين",
                value = "- ${ArabicFormatters.formatMoney(pr.discountsTotal, cur)}",
                tone = ReportTone.PROFIT
            )
            ClickableFinancialMetricRow(
                label = "تكاليف الشحن والمصاريف المرسملة على الشراء",
                value = "+ ${ArabicFormatters.formatMoney(pr.extraCostsTotal, cur)}",
                note = "تُدمج في تكلفة الوحدة عند حساب المتوسط المرجح",
                tone = ReportTone.GOLD
            )
            ClickableFinancialMetricRow(
                label = "إجمالي المشتريات بعد الشحن والخصم",
                value = ArabicFormatters.formatMoney(pr.grossPurchasesWithExtras, cur),
                drillDownKey = "PURCHASES_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "مرتجعات المشتريات للموردين",
                value = "- ${ArabicFormatters.formatMoney(pr.returnsTotal, cur)}",
                tone = ReportTone.WARN,
                drillDownKey = "PURCHASE_RETURNS",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "صافي المشتريات المضافة للمخزون",
                value = ArabicFormatters.formatMoney(pr.netPurchases, cur),
                tone = ReportTone.GOLD,
                drillDownKey = "PURCHASES_NET",
                onOpenDrillDown = onOpenDrillDown
            )
            ClickableFinancialMetricRow(
                label = "تسديدات ديون الموردين خلال الفترة",
                value = ArabicFormatters.formatMoney(pr.supplierDebtPaidInPeriod, cur),
                tone = ReportTone.NEUTRAL,
                drillDownKey = "SUPPLIER_PAYABLES",
                onOpenDrillDown = onOpenDrillDown
            )
        }
    }
}
