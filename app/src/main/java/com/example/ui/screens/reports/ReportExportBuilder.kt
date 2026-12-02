package com.example.ui.screens.reports

import com.example.data.local.MonthlyReportArchiveEntity
import com.example.data.repository.ComprehensiveReportsBundle
import com.example.data.repository.ReportModuleType
import com.example.utils.ArabicFormatters
import com.example.utils.XlsxSheetData

data class BuiltReportExportPayload(
    val title: String,
    val filePrefix: String,
    val periodLabel: String,
    val subtitleNote: String,
    val summaryRows: List<Pair<String, String>>,
    val pdfTableHeaders: List<String>,
    val pdfTableRows: List<List<String>>,
    val xlsxSheets: List<XlsxSheetData>
)

object ReportExportBuilder {

    fun buildForModule(
        module: ReportModuleType,
        bundle: ComprehensiveReportsBundle,
        cur: String,
        canViewProfits: Boolean
    ): BuiltReportExportPayload {
        val periodLabel = bundle.periodFilter.label
        val sr = bundle.salesReport
        val pr = bundle.purchasesReport
        val tp = bundle.trueProfitReport
        val er = bundle.expensesDrawingsReport
        val cb = bundle.cashboxStatement
        val inv = bundle.inventoryReport
        val cap = bundle.capitalPosition
        val pd = bundle.periodDashboard

        return when (module) {
            ReportModuleType.PERIOD_DASHBOARD -> {
                val snaps = listOf(pd.todaySnapshot, pd.weekSnapshot, pd.monthSnapshot, pd.yearSnapshot, pd.allTimeSnapshot)
                val summary = listOf(
                    "الفترة النشطة" to pd.activePeriod.label,
                    "صافي المبيعات" to ArabicFormatters.formatMoney(pd.activePeriod.netSales, cur),
                    "صافي المشتريات" to ArabicFormatters.formatMoney(pd.activePeriod.netPurchases, cur),
                    "المصاريف التشغيلية" to ArabicFormatters.formatMoney(pd.activePeriod.operatingExpenses, cur),
                    if (canViewProfits) "صافي الربح التشغيلي" to ArabicFormatters.formatMoney(pd.activePeriod.netOperatingProfit, cur)
                    else "المحصّل النقدي" to ArabicFormatters.formatMoney(pd.activePeriod.cashCollected, cur),
                    "المبيعات الآجلة غير المحصلة" to ArabicFormatters.formatMoney(pd.activePeriod.creditSalesOutstanding, cur)
                )
                val headers = if (canViewProfits) {
                    listOf("الفترة", "صافي المبيعات", "المرتجعات", "المشتريات", "المصاريف", "صافي الربح")
                } else {
                    listOf("الفترة", "صافي المبيعات", "المرتجعات", "المشتريات", "المصاريف", "المحصّل")
                }
                val rows = snaps.map { s ->
                    listOf(
                        s.label,
                        ArabicFormatters.formatNumber(s.netSales),
                        ArabicFormatters.formatNumber(s.salesReturns),
                        ArabicFormatters.formatNumber(s.netPurchases),
                        ArabicFormatters.formatNumber(s.operatingExpenses),
                        ArabicFormatters.formatNumber(if (canViewProfits) s.netOperatingProfit else s.cashCollected)
                    )
                }
                BuiltReportExportPayload(
                    title = module.title,
                    filePrefix = "mamo_period_dashboard",
                    periodLabel = periodLabel,
                    subtitleNote = "مقارنة الأداء اليومي والأسبوعي والشهري والسنوي والشامل",
                    summaryRows = summary,
                    pdfTableHeaders = headers,
                    pdfTableRows = rows,
                    xlsxSheets = listOf(
                        XlsxSheetData(
                            name = "ملخص الفترات",
                            headers = listOf("الفترة", "إجمالي المبيعات", "المرتجعات", "صافي المبيعات", "المشتريات", "المصاريف", if (canViewProfits) "صافي الربح" else "النقد المحصل"),
                            rows = snaps.map { s ->
                                listOf(s.label, s.grossSales, s.salesReturns, s.netSales, s.netPurchases, s.operatingExpenses, if (canViewProfits) s.netOperatingProfit else s.cashCollected)
                            },
                            summaryPairs = summary
                        ),
                        XlsxSheetData(
                            name = "السلاسل الزمنية",
                            headers = listOf("النقطة", "المبيعات", "المشتريات", "المصاريف", if (canViewProfits) "صافي الربح" else "الصافي النقدي"),
                            rows = bundle.offlineAnalytics.timeSeries.map { pt ->
                                listOf(pt.detailLabel, pt.netSales, pt.netPurchases, pt.operatingExpenses, if (canViewProfits) pt.netProfit else (pt.netSales - pt.operatingExpenses))
                            }
                        )
                    )
                )
            }

            ReportModuleType.SALES_REPORT -> {
                val summary = buildList {
                    add("عدد الفواتير" to "${sr.invoiceCount} فاتورة (${sr.returnCount} مرتجع)")
                    add("إجمالي المبيعات قبل الخصم" to ArabicFormatters.formatMoney(sr.grossSalesSubtotal, cur))
                    add("إجمالي الخصومات" to ArabicFormatters.formatMoney(sr.totalDiscounts, cur))
                    add("مرتجعات المبيعات" to ArabicFormatters.formatMoney(sr.returnsTotal, cur))
                    add("صافي المبيعات" to ArabicFormatters.formatMoney(sr.netSalesExTax, cur))
                    add("المقبوض الفوري" to ArabicFormatters.formatMoney(sr.cashReceivedAtSale, cur))
                    add("تحصيل ديون العملاء" to ArabicFormatters.formatMoney(sr.debtCollectedInPeriod, cur))
                    add("الآجل غير المحصل" to ArabicFormatters.formatMoney(sr.creditSalesOutstanding, cur))
                    if (canViewProfits) {
                        add("صافي التكلفة COGS" to ArabicFormatters.formatMoney(sr.netCogs, cur))
                        add("مجمل الربح" to ArabicFormatters.formatMoney(sr.grossProfit, cur))
                    }
                }
                val invRows = sr.invoices.map { wi ->
                    listOf(
                        wi.invoice.invoiceNumber,
                        wi.invoice.partyName,
                        ArabicFormatters.paymentMethodLabel(wi.invoice.paymentMethod),
                        ArabicFormatters.formatNumber(wi.invoice.netTotal),
                        ArabicFormatters.formatNumber(wi.invoice.remainingAmount),
                        ArabicFormatters.formatDate(wi.invoice.invoiceDateMs)
                    )
                }
                BuiltReportExportPayload(
                    title = module.title,
                    filePrefix = "mamo_sales_report",
                    periodLabel = periodLabel,
                    subtitleNote = "لا تُحسب المبيعات الآجلة مقبوضات صندوق حتى تحصيلها",
                    summaryRows = summary,
                    pdfTableHeaders = listOf("الفاتورة", "العميل", "الدفع", "الصافي", "المتبقي", "التاريخ"),
                    pdfTableRows = invRows.take(60),
                    xlsxSheets = listOf(
                        XlsxSheetData(
                            name = "ملخص الفواتير",
                            headers = listOf("رقم الفاتورة", "العميل", "طريقة الدفع", "الإجمالي قبل الخصم", "الخصم", "الضريبة", "الصافي", "المدفوع", "المتبقي", "التاريخ"),
                            rows = sr.invoices.map { wi ->
                                val invE = wi.invoice
                                listOf(
                                    invE.invoiceNumber, invE.partyName, ArabicFormatters.paymentMethodLabel(invE.paymentMethod),
                                    invE.subtotal, invE.discountAmount, invE.taxAmount, invE.netTotal, invE.paidAmount, invE.remainingAmount,
                                    ArabicFormatters.formatDateTime(invE.invoiceDateMs)
                                )
                            },
                            summaryPairs = summary
                        ),
                        XlsxSheetData(
                            name = "تفاصيل الأصناف",
                            headers = if (canViewProfits) listOf("الصنف", "التصنيف", "الكمية الصافية", "صافي المبيعات", "التكلفة", "مجمل الربح", "الهامش %")
                            else listOf("الصنف", "التصنيف", "الكمية الصافية", "صافي المبيعات"),
                            rows = sr.productRows.map { p ->
                                if (canViewProfits) listOf(p.productName, p.category, p.netBaseQty, p.netRevenue, p.netCost, p.grossProfit, p.marginPercent)
                                else listOf(p.productName, p.category, p.netBaseQty, p.netRevenue)
                            }
                        ),
                        XlsxSheetData(
                            name = "مرتجعات المبيعات",
                            headers = listOf("رقم المرتجع", "الفاتورة الأصلية", "الصنف", "الكمية المرتجعة", "الوحدة", "المبلغ", "السبب", "التاريخ"),
                            rows = sr.returns.map { r ->
                                listOf(r.returnNumber, r.originalInvoiceNumber, r.productName, r.returnedQty, r.unitName, r.totalRefundAmount, r.reason, ArabicFormatters.formatDateTime(r.returnDateMs))
                            }
                        )
                    )
                )
            }

            ReportModuleType.PURCHASES_REPORT -> {
                val summary = listOf(
                    "عدد فواتير الشراء" to "${pr.invoiceCount} فاتورة",
                    "القيمة قبل الشحن والخصم" to ArabicFormatters.formatMoney(pr.grossSubtotal, cur),
                    "خصم الموردين" to ArabicFormatters.formatMoney(pr.discountsTotal, cur),
                    "الشحن والمصاريف الإضافية" to ArabicFormatters.formatMoney(pr.extraCostsTotal, cur),
                    "مرتجعات المشتريات" to ArabicFormatters.formatMoney(pr.returnsTotal, cur),
                    "صافي المشتريات" to ArabicFormatters.formatMoney(pr.netPurchases, cur),
                    "المدفوع للموردين" to ArabicFormatters.formatMoney(pr.paidAtPurchase + pr.supplierDebtPaidInPeriod, cur),
                    "المتبقي الآجل" to ArabicFormatters.formatMoney(pr.payableRemaining, cur)
                )
                val invRows = pr.invoices.map { wi ->
                    listOf(
                        wi.invoice.invoiceNumber,
                        wi.invoice.partyName,
                        ArabicFormatters.formatNumber(wi.invoice.extraCosts),
                        ArabicFormatters.formatNumber(wi.invoice.netTotal),
                        ArabicFormatters.formatNumber(wi.invoice.remainingAmount),
                        ArabicFormatters.formatDate(wi.invoice.invoiceDateMs)
                    )
                }
                BuiltReportExportPayload(
                    title = module.title,
                    filePrefix = "mamo_purchases_report",
                    periodLabel = periodLabel,
                    subtitleNote = "المشتريات تُرحّل للمخزون ولا تُحسب مصروفاً تشغيلياً",
                    summaryRows = summary,
                    pdfTableHeaders = listOf("الفاتورة", "المورد", "الشحن", "الصافي", "المتبقي", "التاريخ"),
                    pdfTableRows = invRows.take(60),
                    xlsxSheets = listOf(
                        XlsxSheetData(
                            name = "فواتير المشتريات",
                            headers = listOf("رقم الفاتورة", "المورد", "الدفع", "المجموع", "الخصم", "الشحن", "الصافي", "المدفوع", "المتبقي", "التاريخ"),
                            rows = pr.invoices.map { wi ->
                                val invE = wi.invoice
                                listOf(
                                    invE.invoiceNumber, invE.partyName, ArabicFormatters.paymentMethodLabel(invE.paymentMethod),
                                    invE.subtotal, invE.discountAmount, invE.extraCosts, invE.netTotal, invE.paidAmount, invE.remainingAmount,
                                    ArabicFormatters.formatDateTime(invE.invoiceDateMs)
                                )
                            },
                            summaryPairs = summary
                        ),
                        XlsxSheetData(
                            name = "مرتجعات المشتريات",
                            headers = listOf("رقم المرتجع", "الفاتورة", "الصنف", "الكمية", "الوحدة", "المبلغ", "التاريخ"),
                            rows = pr.returns.map { r ->
                                listOf(r.returnNumber, r.originalInvoiceNumber, r.productName, r.returnedQty, r.unitName, r.totalRefundAmount, ArabicFormatters.formatDateTime(r.returnDateMs))
                            }
                        )
                    )
                )
            }

            ReportModuleType.TRUE_PROFIT_REPORT -> {
                val summary = if (canViewProfits) {
                    listOf(
                        "إجمالي المبيعات قبل المرتجع (بدون ضريبة)" to ArabicFormatters.formatMoney(tp.grossSalesBeforeReturns, cur),
                        "مرتجعات المبيعات" to ArabicFormatters.formatMoney(tp.salesReturns, cur),
                        "صافي المبيعات" to ArabicFormatters.formatMoney(tp.netSales, cur),
                        "صافي تكلفة البضاعة المباعة (Net COGS)" to ArabicFormatters.formatMoney(tp.netCogs, cur),
                        "مجمل الربح" to ArabicFormatters.formatMoney(tp.grossProfit, cur),
                        "المصاريف التشغيلية" to ArabicFormatters.formatMoney(tp.operatingExpenses, cur),
                        "خسائر التالف والديون المعدومة" to ArabicFormatters.formatMoney(tp.damagedStockLoss + tp.badDebtLoss, cur),
                        "صافي الربح التشغيلي" to ArabicFormatters.formatMoney(tp.netOperatingProfit, cur),
                        "السحوبات الشخصية المستبعدة" to ArabicFormatters.formatMoney(tp.personalDrawingsExcludedFromPl, cur),
                        "المشتريات المستبعدة" to ArabicFormatters.formatMoney(tp.purchasesExcludedFromPl, cur)
                    )
                } else listOf("الحالة" to "عرض الأرباح يتطلب صلاحية المدير (canViewProfits)")

                val catRows = if (canViewProfits) tp.categoryProfits.map { c ->
                    listOf(c.category, ArabicFormatters.formatNumber(c.netSales), ArabicFormatters.formatNumber(c.netCogs), ArabicFormatters.formatNumber(c.grossProfit), "${ArabicFormatters.formatNumber(c.marginPercent)}%")
                } else emptyList()

                BuiltReportExportPayload(
                    title = module.title,
                    filePrefix = "mamo_true_profit",
                    periodLabel = periodLabel,
                    subtitleNote = "مجمل الربح = صافي المبيعات - تكلفة البضاعة المباعة | صافي الربح = مجمل الربح - المصاريف التشغيلية",
                    summaryRows = summary,
                    pdfTableHeaders = if (canViewProfits) listOf("التصنيف", "المبيعات", "التكلفة", "الربح", "الهامش") else emptyList(),
                    pdfTableRows = catRows,
                    xlsxSheets = listOf(
                        XlsxSheetData(
                            name = "قائمة الدخل",
                            headers = listOf("البند المحاسبي", "القيمة"),
                            rows = summary.map { listOf(it.first, it.second) }
                        ),
                        XlsxSheetData(
                            name = "ربحية الأصناف",
                            headers = if (canViewProfits) listOf("الصنف", "التصنيف", "المبيعات", "التكلفة", "الربح", "الهامش %") else listOf("مقيد"),
                            rows = if (canViewProfits) tp.productProfits.map { p ->
                                listOf(p.productName, p.category, p.netRevenue, p.netCost, p.grossProfit, p.marginPercent)
                            } else listOf(listOf("صلاحية غير متوفرة"))
                        )
                    )
                )
            }

            ReportModuleType.EXPENSES_DRAWINGS_REPORT -> {
                val summary = listOf(
                    "إجمالي المصاريف التشغيلية" to ArabicFormatters.formatMoney(er.totalOperatingExpenses, cur),
                    "مصاريف مدفوعة نقداً" to ArabicFormatters.formatMoney(er.cashExpenses, cur),
                    "مصاريف مستحقة (غير نقدية)" to ArabicFormatters.formatMoney(er.unpaidExpenses, cur),
                    "سحوبات المدير الشخصية (حقوق ملكية)" to ArabicFormatters.formatMoney(er.totalPersonalDrawings, cur),
                    "المشتريات المستبعدة من المصاريف" to ArabicFormatters.formatMoney(er.totalPurchasesExcluded, cur)
                )
                BuiltReportExportPayload(
                    title = module.title,
                    filePrefix = "mamo_expenses_drawings",
                    periodLabel = periodLabel,
                    subtitleNote = "فصل تام بين المصاريف التشغيلية ومسحوبات المدير الشخصية",
                    summaryRows = summary,
                    pdfTableHeaders = listOf("البند", "النوع", "الدفع", "المبلغ", "التاريخ"),
                    pdfTableRows = er.expenses.take(50).map { e ->
                        listOf(e.category, e.description.ifBlank { "-" }, ArabicFormatters.paymentMethodLabel(e.paymentMethod), ArabicFormatters.formatNumber(e.amount), ArabicFormatters.formatDate(e.expenseDateMs))
                    },
                    xlsxSheets = listOf(
                        XlsxSheetData(
                            name = "المصاريف التشغيلية",
                            headers = listOf("الفئة", "البيان", "طريقة الدفع", "المبلغ", "المسؤول", "التاريخ"),
                            rows = er.expenses.map { e ->
                                listOf(e.category, e.description, ArabicFormatters.paymentMethodLabel(e.paymentMethod), e.amount, e.staffName, ArabicFormatters.formatDateTime(e.expenseDateMs))
                            },
                            summaryPairs = summary
                        ),
                        XlsxSheetData(
                            name = "السحوبات الشخصية",
                            headers = listOf("البيان", "الصندوق", "المبلغ", "المسؤول", "التاريخ"),
                            rows = er.personalDrawings.map { tx ->
                                listOf(tx.description, tx.accountName, -tx.amountSigned, tx.staffName, ArabicFormatters.formatDateTime(tx.occurredAtMs))
                            }
                        )
                    )
                )
            }

            ReportModuleType.CASHBOX_STATEMENT -> {
                val summary = listOf(
                    "الحساب النقدي" to cb.selectedAccountName,
                    "الرصيد الافتتاحي قبل الفترة" to ArabicFormatters.formatMoney(cb.openingBalanceBeforePeriod, cur),
                    "إجمالي المقبوضات" to ArabicFormatters.formatMoney(cb.periodInflows, cur),
                    "إجمالي المدفوعات" to ArabicFormatters.formatMoney(cb.periodOutflows, cur),
                    "صافي التغير" to ArabicFormatters.formatMoney(cb.netPeriodChange, cur),
                    "الرصيد الختامي" to ArabicFormatters.formatMoney(cb.closingBalance, cur),
                    "حالة المطابقة" to if (cb.isReconciled) "متطابق 100%" else "يحتاج مراجعة"
                )
                BuiltReportExportPayload(
                    title = module.title,
                    filePrefix = "mamo_cashbox_statement",
                    periodLabel = periodLabel,
                    subtitleNote = "رصيد الصندوق = الرصيد الافتتاحي + المقبوضات - المدفوعات",
                    summaryRows = summary,
                    pdfTableHeaders = listOf("نوع الحركة", "البيان", "المبلغ", "الرصيد التراكمي", "التاريخ"),
                    pdfTableRows = cb.ledgerRows.take(65).map { row ->
                        listOf(
                            ArabicFormatters.cashTxTypeLabel(row.tx.txType),
                            row.tx.description.take(28),
                            ArabicFormatters.formatNumber(row.tx.amountSigned),
                            ArabicFormatters.formatNumber(row.runningBalance),
                            ArabicFormatters.formatDate(row.tx.occurredAtMs)
                        )
                    },
                    xlsxSheets = listOf(
                        XlsxSheetData(
                            name = "كشف حركة الصندوق",
                            headers = listOf("نوع الحركة", "الحساب", "البيان", "المبلغ (+قبض / -صرف)", "الرصيد التراكمي", "الموظف", "التاريخ"),
                            rows = cb.ledgerRows.map { row ->
                                listOf(
                                    ArabicFormatters.cashTxTypeLabel(row.tx.txType),
                                    row.tx.accountName,
                                    row.tx.description,
                                    row.tx.amountSigned,
                                    row.runningBalance,
                                    row.tx.staffName,
                                    ArabicFormatters.formatDateTime(row.tx.occurredAtMs)
                                )
                            },
                            summaryPairs = summary
                        )
                    )
                )
            }

            ReportModuleType.COMPREHENSIVE_INVENTORY -> {
                val summary = buildList {
                    add("الأصناف النشطة" to "${inv.activeProductCount} صنف")
                    add("إجمالي الوحدات" to ArabicFormatters.formatNumber(inv.totalUnitsInStock))
                    if (canViewProfits) {
                        add("قيمة المخزون الافتتاحي" to ArabicFormatters.formatMoney(inv.openingInventoryCostValue, cur))
                        add("قيمة المخزون بالتكلفة المرجحة" to ArabicFormatters.formatMoney(inv.totalValuationAtCost, cur))
                    }
                    add("قيمة البيع المتوقعة" to ArabicFormatters.formatMoney(inv.totalValuationAtRetail, cur))
                    add("أصناف منخفضة / راكدة" to "${inv.lowStockCount} نقص • ${inv.staleCount} راكد")
                    add("جلسات الجرد المعلقة" to "${inv.pendingStockCountSessions} جلسة")
                }
                BuiltReportExportPayload(
                    title = module.title,
                    filePrefix = "mamo_inventory_stocktake",
                    periodLabel = periodLabel,
                    subtitleNote = "الجرد بالمتوسط المرجح المتحرك + تسويات الجرد الفعلية المعتمدة",
                    summaryRows = summary,
                    pdfTableHeaders = if (canViewProfits) listOf("الصنف", "التصنيف", "الكمية", "المتوسط", "إجمالي التكلفة")
                    else listOf("الصنف", "التصنيف", "الكمية", "الوحدة", "سعر البيع"),
                    pdfTableRows = inv.items.take(65).map { i ->
                        if (canViewProfits) listOf(i.name, i.category, ArabicFormatters.formatNumber(i.currentQuantity), ArabicFormatters.formatNumber(i.weightedAverageCost), ArabicFormatters.formatNumber(i.totalCostValue))
                        else listOf(i.name, i.category, ArabicFormatters.formatNumber(i.currentQuantity), i.baseUnit, ArabicFormatters.formatNumber(i.sellingPrice))
                    },
                    xlsxSheets = listOf(
                        XlsxSheetData(
                            name = "تقييم المخزون",
                            headers = if (canViewProfits) {
                                listOf("الصنف", "التصنيف", "الوحدة", "كمية افتتاحية", "تكلفة افتتاحية", "الكمية الحالية", "المتوسط المرجح", "قيمة التكلفة", "قيمة البيع")
                            } else {
                                listOf("الصنف", "التصنيف", "الوحدة", "الكمية الحالية", "سعر البيع", "قيمة البيع")
                            },
                            rows = inv.items.map { i ->
                                if (canViewProfits) {
                                    listOf(i.name, i.category, i.baseUnit, i.openingQuantity, i.openingUnitCost, i.currentQuantity, i.weightedAverageCost, i.totalCostValue, i.totalRetailValue)
                                } else {
                                    listOf(i.name, i.category, i.baseUnit, i.currentQuantity, i.sellingPrice, i.totalRetailValue)
                                }
                            },
                            summaryPairs = summary
                        ),
                        XlsxSheetData(
                            name = "فروقات وجرد فعلي",
                            headers = listOf("الصنف", "الوحدة المعدودة", "المعدود بالوحدة", "المعادل الأساسي", "الرصيد الدفتري", "الفرق", "قيمة الفرق", "الحالة", "الموظف", "التاريخ"),
                            rows = inv.stockCounts.map { sc ->
                                listOf(sc.productName, sc.unitName, sc.countedUnitQty, sc.countedQty, sc.systemQty, sc.varianceQty, sc.varianceValue, sc.status, sc.countedBy, ArabicFormatters.formatDateTime(sc.countedAtMs))
                            }
                        )
                    )
                )
            }

            ReportModuleType.CAPITAL_FINANCIAL_POSITION -> {
                val summary = if (canViewProfits) {
                    listOf(
                        "النقدية والصناديق" to ArabicFormatters.formatMoney(cap.cashAndBanks, cur),
                        "المخزون بالتكلفة" to ArabicFormatters.formatMoney(cap.inventoryAtCost, cur),
                        "ذمم العملاء" to ArabicFormatters.formatMoney(cap.receivablesFromCustomers, cur),
                        "إجمالي الأصول" to ArabicFormatters.formatMoney(cap.totalAssets, cur),
                        "ديون الموردين" to ArabicFormatters.formatMoney(cap.payablesToSuppliers, cur),
                        "الضرائب والمصاريف المستحقة" to ArabicFormatters.formatMoney(cap.taxPayable + cap.unpaidExpensesPayable, cur),
                        "إجمالي الالتزامات" to ArabicFormatters.formatMoney(cap.totalLiabilities, cur),
                        "صافي الأصول" to ArabicFormatters.formatMoney(cap.netAssets, cur),
                        "رأس المال المدفوع" to ArabicFormatters.formatMoney(cap.paidInCapital, cur),
                        "الأرباح المتراكمة والتسويات" to ArabicFormatters.formatMoney(cap.cumulativeRetainedEarnings, cur),
                        "السحوبات الشخصية (-)" to ArabicFormatters.formatMoney(cap.personalDrawings, cur),
                        "إجمالي حقوق الملكية" to ArabicFormatters.formatMoney(cap.totalOwnerEquity, cur),
                        "حالة التوازن" to if (cap.isBalanced) "متوازنة (فرق ${ArabicFormatters.formatMoney(cap.reconciliationDiff, cur)})" else "غير متوازنة"
                    )
                } else listOf("الحالة" to "عرض المركز المالي يتطلب صلاحية المدير")
                BuiltReportExportPayload(
                    title = module.title,
                    filePrefix = "mamo_capital_position",
                    periodLabel = "حتى تاريخه",
                    subtitleNote = "الأصول − الالتزامات = حقوق الملكية (رأس المال + الأرباح − السحوبات)",
                    summaryRows = summary,
                    pdfTableHeaders = emptyList(),
                    pdfTableRows = emptyList(),
                    xlsxSheets = listOf(
                        XlsxSheetData(
                            name = "المركز المالي",
                            headers = listOf("البند", "القيمة"),
                            rows = summary.map { listOf(it.first, it.second) }
                        )
                    )
                )
            }

            ReportModuleType.LOCAL_FINANCIAL_ANALYTICS -> {
                val an = bundle.offlineAnalytics
                val summary = buildList {
                    add("صافي المبيعات" to ArabicFormatters.formatMoney(an.totalNetSales, cur))
                    add("صافي المشتريات" to ArabicFormatters.formatMoney(an.totalNetPurchases, cur))
                    add("المصاريف التشغيلية" to ArabicFormatters.formatMoney(an.totalExpenses, cur))
                    if (canViewProfits) add("صافي الربح" to ArabicFormatters.formatMoney(an.totalNetProfit, cur))
                }
                BuiltReportExportPayload(
                    title = module.title,
                    filePrefix = "mamo_analytics",
                    periodLabel = periodLabel,
                    subtitleNote = "تحليل مالي محلي 100% من قاعدة SQLite",
                    summaryRows = summary,
                    pdfTableHeaders = listOf("الفترة", "المبيعات", "المشتريات", "المصاريف", if (canViewProfits) "الربح" else "-"),
                    pdfTableRows = an.timeSeries.map { pt ->
                        listOf(pt.detailLabel, ArabicFormatters.formatNumber(pt.netSales), ArabicFormatters.formatNumber(pt.netPurchases), ArabicFormatters.formatNumber(pt.operatingExpenses), if (canViewProfits) ArabicFormatters.formatNumber(pt.netProfit) else "-")
                    },
                    xlsxSheets = listOf(
                        XlsxSheetData(
                            name = "السلاسل الزمنية",
                            headers = listOf("النقطة", "المبيعات", "المشتريات", "المصاريف", if (canViewProfits) "صافي الربح" else "الصافي"),
                            rows = an.timeSeries.map { pt -> listOf(pt.detailLabel, pt.netSales, pt.netPurchases, pt.operatingExpenses, if (canViewProfits) pt.netProfit else (pt.netSales - pt.operatingExpenses)) },
                            summaryPairs = summary
                        ),
                        XlsxSheetData(
                            name = "حصص التصنيفات",
                            headers = listOf("التصنيف", "المبلغ", "النسبة %"),
                            rows = an.salesByCategory.map { listOf(it.label, it.amount, it.sharePercent) }
                        )
                    )
                )
            }

            ReportModuleType.MONTHLY_ARCHIVES -> {
                val summary = listOf(
                    "عدد الأشهر المؤرشفة" to "${bundle.archives.size} شهر",
                    "أحدث شهر مؤرشف" to (bundle.archives.firstOrNull()?.periodLabel ?: "لا يوجد")
                )
                BuiltReportExportPayload(
                    title = module.title,
                    filePrefix = "mamo_monthly_archives",
                    periodLabel = "جميع الأشهر المؤرشفة",
                    subtitleNote = "سجل الأرشيف الشهري المحفوظ محلياً في SQLite",
                    summaryRows = summary,
                    pdfTableHeaders = listOf("الشهر", "المبيعات", "المشتريات", "المصاريف", if (canViewProfits) "الربح" else "الصندوق", "النوع"),
                    pdfTableRows = bundle.archives.map { a ->
                        listOf(
                            a.yearMonth,
                            ArabicFormatters.formatNumber(a.netSales),
                            ArabicFormatters.formatNumber(a.purchasesNet),
                            ArabicFormatters.formatNumber(a.operatingExpenses),
                            ArabicFormatters.formatNumber(if (canViewProfits) a.netOperatingProfit else a.endingCashBalance),
                            if (a.isAutoArchived) "تلقائي" else "يدوي"
                        )
                    },
                    xlsxSheets = listOf(
                        XlsxSheetData(
                            name = "الأرشيف الشهري",
                            headers = listOf("الشهر", "التسمية", "صافي المبيعات", "المرتجعات", "COGS", "مجمل الربح", "المصاريف", "صافي الربح", "المشتريات", "رصيد الصندوق", "المخزون", "SHA-256"),
                            rows = bundle.archives.map { a ->
                                listOf(
                                    a.yearMonth, a.periodLabel, a.netSales, a.salesReturns,
                                    if (canViewProfits) a.cogsNet else 0.0,
                                    if (canViewProfits) a.grossProfit else 0.0,
                                    a.operatingExpenses,
                                    if (canViewProfits) a.netOperatingProfit else 0.0,
                                    a.purchasesNet, a.endingCashBalance,
                                    if (canViewProfits) a.inventoryValuationAtCost else 0.0,
                                    a.snapshotChecksumSha256
                                )
                            }
                        )
                    )
                )
            }
        }
    }

    fun buildSingleArchiveExport(
        arch: MonthlyReportArchiveEntity,
        cur: String,
        canViewProfits: Boolean
    ): BuiltReportExportPayload {
        val summary = buildList {
            add("الشهر" to arch.periodLabel)
            add("صافي المبيعات" to ArabicFormatters.formatMoney(arch.netSales, cur))
            add("مرتجعات المبيعات" to ArabicFormatters.formatMoney(arch.salesReturns, cur))
            if (canViewProfits) {
                add("تكلفة البضاعة المباعة" to ArabicFormatters.formatMoney(arch.cogsNet, cur))
                add("مجمل الربح" to ArabicFormatters.formatMoney(arch.grossProfit, cur))
                add("صافي الربح التشغيلي" to ArabicFormatters.formatMoney(arch.netOperatingProfit, cur))
            }
            add("المصاريف التشغيلية" to ArabicFormatters.formatMoney(arch.operatingExpenses, cur))
            add("صافي المشتريات" to ArabicFormatters.formatMoney(arch.purchasesNet, cur))
            add("السحوبات الشخصية" to ArabicFormatters.formatMoney(arch.personalDrawings, cur))
            add("رصيد الصندوق بنهاية الشهر" to ArabicFormatters.formatMoney(arch.endingCashBalance, cur))
            if (canViewProfits) {
                add("تقييم المخزون" to ArabicFormatters.formatMoney(arch.inventoryValuationAtCost, cur))
            }
            add("ذمم العملاء" to ArabicFormatters.formatMoney(arch.receivablesTotal, cur))
            add("ذمم الموردين" to ArabicFormatters.formatMoney(arch.payablesTotal, cur))
            add("بصمة التوثيق SHA-256" to arch.snapshotChecksumSha256)
        }
        return BuiltReportExportPayload(
            title = "أرشيف شهر ${arch.periodLabel}",
            filePrefix = "mamo_archive_${arch.yearMonth}",
            periodLabel = arch.periodLabel,
            subtitleNote = if (arch.isAutoArchived) "أرشفة تلقائية محلية (SQLite)" else "أرشفة يدوية محلية (${arch.archivedByStaff})",
            summaryRows = summary,
            pdfTableHeaders = emptyList(),
            pdfTableRows = emptyList(),
            xlsxSheets = listOf(
                XlsxSheetData(
                    name = arch.yearMonth,
                    headers = listOf("البند المحاسبي", "القيمة"),
                    rows = summary.map { listOf(it.first, it.second) }
                )
            )
        )
    }
}
