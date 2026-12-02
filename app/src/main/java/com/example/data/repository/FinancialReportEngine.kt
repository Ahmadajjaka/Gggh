package com.example.data.repository

import com.example.data.local.AuditLogEntity
import com.example.data.local.CashAccountEntity
import com.example.data.local.CashTransactionEntity
import com.example.data.local.CashTxType
import com.example.data.local.CashboxClosingEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceStatus
import com.example.data.local.InvoiceType
import com.example.data.local.InvoiceWithItems
import com.example.data.local.MonthlyReportArchiveEntity
import com.example.data.local.MovementType
import com.example.data.local.PartyEntity
import com.example.data.local.PartyType
import com.example.data.local.ProductEntity
import com.example.data.local.ProductUnitEntity
import com.example.data.local.ReturnEntity
import com.example.data.local.ReturnType
import com.example.data.local.StockCountEntity
import com.example.data.local.StockMovementEntity
import com.example.data.remote.MamoAiTools
import com.example.utils.ArabicFormatters
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object FinancialReportEngine {

    private fun bd(v: Double): BigDecimal =
        if (v.isFinite()) BigDecimal.valueOf(v) else BigDecimal.ZERO

    private fun sumMoney(values: Iterable<Double>): Double {
        var acc = BigDecimal.ZERO
        for (v in values) {
            if (v.isFinite()) acc = acc.add(BigDecimal.valueOf(v))
        }
        return AccountingEngine.roundMoney(acc.toDouble())
    }

    private fun sumQty(values: Iterable<Double>): Double {
        var acc = BigDecimal.ZERO
        for (v in values) {
            if (v.isFinite()) acc = acc.add(BigDecimal.valueOf(v))
        }
        return AccountingEngine.roundQty(acc.toDouble())
    }

    fun formatYearMonth(timeMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
        return fmt.format(Date(timeMs))
    }

    fun monthBounds(yearMonth: String): Pair<Long, Long> {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val month1Based = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12)
        val startCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = (startCal.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
            add(Calendar.MILLISECOND, -1)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    fun arabicMonthLabel(yearMonth: String): String {
        val (startMs, _) = monthBounds(yearMonth)
        val fmt = SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("ar"))
        return "${fmt.format(Date(startMs))} ($yearMonth)"
    }

    fun resolvePeriodFilter(
        preset: ReportPeriodPreset,
        selectedYearMonth: String? = null,
        customStartMs: Long? = null,
        customEndMs: Long? = null,
        nowMs: Long = System.currentTimeMillis()
    ): PeriodFilter {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val endOfToday = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        return when (preset) {
            ReportPeriodPreset.TODAY -> {
                val start = (cal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                PeriodFilter("اليوم", start, endOfToday)
            }
            ReportPeriodPreset.SEVEN_DAYS -> {
                val start = (cal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, -6)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                PeriodFilter("الأسبوع (آخر 7 أيام)", start, endOfToday)
            }
            ReportPeriodPreset.THIS_MONTH -> {
                val start = (cal.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                PeriodFilter("هذا الشهر", start, endOfToday)
            }
            ReportPeriodPreset.THIS_YEAR -> {
                val start = (cal.clone() as Calendar).apply {
                    set(Calendar.MONTH, Calendar.JANUARY)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                PeriodFilter("السنة الحالية", start, endOfToday)
            }
            ReportPeriodPreset.SPECIFIC_MONTH -> {
                val ym = selectedYearMonth?.takeIf { it.matches(Regex("\\d{4}-\\d{2}")) } ?: formatYearMonth(nowMs)
                val (s, e) = monthBounds(ym)
                PeriodFilter(arabicMonthLabel(ym), s, e)
            }
            ReportPeriodPreset.ALL -> {
                PeriodFilter("كامل السجل", 0L, maxOf(endOfToday, nowMs + 86_400_000L))
            }
            ReportPeriodPreset.CUSTOM -> {
                val sRaw = customStartMs ?: (endOfToday - 7L * 86_400_000L)
                val eRaw = customEndMs ?: endOfToday
                val sCal = Calendar.getInstance().apply {
                    timeInMillis = minOf(sRaw, eRaw)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val eCal = Calendar.getInstance().apply {
                    timeInMillis = maxOf(sRaw, eRaw)
                    set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
                }
                val fmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
                PeriodFilter("${fmt.format(Date(sCal.timeInMillis))} - ${fmt.format(Date(eCal.timeInMillis))}", sCal.timeInMillis, eCal.timeInMillis)
            }
        }
    }

    fun computeReturnedCogsInRange(
        returns: List<ReturnEntity>,
        stockMovements: List<StockMovementEntity>,
        productsById: Map<Long, ProductEntity>,
        startMs: Long,
        endMs: Long
    ): Double {
        val saleReturns = returns.filter {
            it.returnType == ReturnType.SALE_RETURN && it.returnDateMs in startMs..endMs
        }
        val returnMovements = stockMovements.filter {
            it.movementType == MovementType.SALE_RETURN && it.occurredAtMs in startMs..endMs
        }
        if (saleReturns.isEmpty()) {
            return sumMoney(returnMovements.map { abs(it.quantityDelta * it.unitCost) })
        }
        val mvByReturnSyncId = returnMovements.groupBy { it.referenceId }
        val accountedSyncIds = mutableSetOf<String>()
        var total = BigDecimal.ZERO
        for (ret in saleReturns) {
            val matchingMvs = mvByReturnSyncId[ret.syncId]
            if (!matchingMvs.isNullOrEmpty()) {
                accountedSyncIds.add(ret.syncId)
                for (mv in matchingMvs) {
                    total = total.add(bd(abs(mv.quantityDelta)).multiply(bd(mv.unitCost)))
                }
            } else {
                val unitCost = productsById[ret.productId]?.averageCost ?: 0.0
                total = total.add(bd(ret.baseQty).multiply(bd(unitCost)))
            }
        }
        // Include any orphan SALE_RETURN stock movements not tied to a loaded ReturnEntity
        for (mv in returnMovements) {
            if (mv.referenceId !in accountedSyncIds) {
                total = total.add(bd(abs(mv.quantityDelta)).multiply(bd(mv.unitCost)))
            }
        }
        return AccountingEngine.roundMoney(total.toDouble())
    }

    fun parseBadDebtLoss(auditLogs: List<AuditLogEntity>, startMs: Long, endMs: Long): Double {
        return sumMoney(
            auditLogs
                .filter { it.action == "شطب دين معدوم" && it.occurredAtMs in startMs..endMs }
                .map { log ->
                    Regex("""المبلغ:\s*([0-9.]+)""").find(log.details)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                }
        )
    }

    fun buildSalesDetailedReport(
        products: List<ProductEntity>,
        invoices: List<InvoiceWithItems>,
        returns: List<ReturnEntity>,
        stockMovements: List<StockMovementEntity>,
        debtPayments: List<DebtPaymentEntity>,
        period: PeriodFilter
    ): SalesDetailedReport {
        val productsById = products.associateBy { it.id }
        val postedSales = invoices.filter {
            it.invoice.status == InvoiceStatus.POSTED &&
                it.invoice.invoiceType == InvoiceType.SALE &&
                it.invoice.invoiceDateMs in period.startMs..period.endMs
        }
        val periodReturns = returns.filter {
            it.returnType == ReturnType.SALE_RETURN &&
                it.returnDateMs in period.startMs..period.endMs
        }

        val grossSubtotal = sumMoney(postedSales.map { it.invoice.subtotal })
        val lineDiscounts = sumMoney(postedSales.flatMap { wi -> wi.items.map { it.discountAmount } })
        val invoiceDiscounts = sumMoney(postedSales.map { it.invoice.discountAmount })
        val totalDiscounts = AccountingEngine.roundMoney(lineDiscounts + invoiceDiscounts)
        val taxCollected = sumMoney(postedSales.map { it.invoice.taxAmount })
        val grossWithTax = sumMoney(postedSales.map { it.invoice.netTotal })
        val grossExTax = AccountingEngine.roundMoney((grossWithTax - taxCollected).coerceAtLeast(0.0))
        val returnsTotal = sumMoney(periodReturns.map { it.totalRefundAmount })
        val netSalesExTax = AccountingEngine.roundMoney((grossExTax - returnsTotal).coerceAtLeast(0.0))

        val grossCogs = sumMoney(postedSales.map { it.invoice.totalCost })
        val returnedCogs = computeReturnedCogsInRange(returns, stockMovements, productsById, period.startMs, period.endMs)
        val netCogs = AccountingEngine.roundMoney((grossCogs - returnedCogs).coerceAtLeast(0.0))
        val grossProfit = AccountingEngine.calculateGrossProfit(netSalesExTax, netCogs)

        val cashAtSale = sumMoney(postedSales.map { it.invoice.paidAmount })
        val creditOutstanding = sumMoney(postedSales.map { it.invoice.remainingAmount })
        val debtCollected = sumMoney(
            debtPayments.filter {
                it.partyType == PartyType.CUSTOMER && it.paymentDateMs in period.startMs..period.endMs
            }.map { it.amount }
        )

        // Product & category aggregation with return deductions
        data class MutableProdAgg(
            val productId: Long,
            val name: String,
            val category: String,
            val baseUnit: String,
            var soldQty: Double = 0.0,
            var returnedQty: Double = 0.0,
            var grossRev: Double = 0.0,
            var returnedRev: Double = 0.0,
            var grossCost: Double = 0.0,
            var returnedCost: Double = 0.0
        )

        val prodMap = mutableMapOf<Long, MutableProdAgg>()
        for (wi in postedSales) {
            val inv = wi.invoice
            val invNetExTax = (inv.netTotal - inv.taxAmount).coerceAtLeast(0.0)
            val ratio = if (inv.subtotal > 0.0001) invNetExTax / inv.subtotal else 1.0
            for (item in wi.items) {
                val p = productsById[item.productId]
                val agg = prodMap.getOrPut(item.productId) {
                    MutableProdAgg(
                        productId = item.productId,
                        name = p?.name ?: item.productName,
                        category = p?.category?.ifBlank { "خردوات عامة" } ?: "خردوات عامة",
                        baseUnit = p?.baseUnit ?: item.unitName
                    )
                }
                val baseQty = if (item.baseQuantity > 0.0) item.baseQuantity else item.quantity * item.conversionFactor
                agg.soldQty += baseQty
                agg.grossRev += item.lineTotal * ratio
                agg.grossCost += item.unitCostAtPosting * baseQty
            }
        }

        val returnMvs = stockMovements.filter {
            it.movementType == MovementType.SALE_RETURN && it.occurredAtMs in period.startMs..period.endMs
        }.groupBy { it.referenceId }

        for (ret in periodReturns) {
            val p = productsById[ret.productId]
            val agg = prodMap.getOrPut(ret.productId) {
                MutableProdAgg(
                    productId = ret.productId,
                    name = p?.name ?: ret.productName,
                    category = p?.category?.ifBlank { "خردوات عامة" } ?: "خردوات عامة",
                    baseUnit = p?.baseUnit ?: ret.unitName
                )
            }
            agg.returnedQty += ret.baseQty
            agg.returnedRev += ret.totalRefundAmount
            val matchedMvs = returnMvs[ret.syncId]
            val costBack = if (!matchedMvs.isNullOrEmpty()) {
                matchedMvs.sumOf { abs(it.quantityDelta * it.unitCost) }
            } else {
                ret.baseQty * (p?.averageCost ?: 0.0)
            }
            agg.returnedCost += costBack
        }

        val productRows = prodMap.values.map { agg ->
            val netQty = AccountingEngine.roundQty((agg.soldQty - agg.returnedQty).coerceAtLeast(0.0))
            val netRev = AccountingEngine.roundMoney((agg.grossRev - agg.returnedRev).coerceAtLeast(0.0))
            val netCost = AccountingEngine.roundMoney((agg.grossCost - agg.returnedCost).coerceAtLeast(0.0))
            val gp = AccountingEngine.calculateGrossProfit(netRev, netCost)
            SalesProductRow(
                productId = agg.productId,
                productName = agg.name,
                category = agg.category,
                baseUnit = agg.baseUnit,
                soldBaseQty = AccountingEngine.roundQty(agg.soldQty),
                returnedBaseQty = AccountingEngine.roundQty(agg.returnedQty),
                netBaseQty = netQty,
                grossRevenue = AccountingEngine.roundMoney(agg.grossRev),
                netRevenue = netRev,
                netCost = netCost,
                grossProfit = gp,
                marginPercent = AccountingEngine.calculateProfitMarginPercent(netRev, netCost)
            )
        }.sortedByDescending { it.netRevenue }

        val categoryBreakdown = productRows
            .groupBy { it.category }
            .map { (cat, rows) ->
                val gross = sumMoney(rows.map { it.grossRevenue })
                val net = sumMoney(rows.map { it.netRevenue })
                val ret = AccountingEngine.roundMoney((gross - net).coerceAtLeast(0.0))
                val cost = sumMoney(rows.map { it.netCost })
                val gp = AccountingEngine.calculateGrossProfit(net, cost)
                SalesCategoryBreakdown(
                    category = cat,
                    quantitySold = sumQty(rows.map { it.netBaseQty }),
                    grossSales = gross,
                    returnedSales = ret,
                    netSales = net,
                    netCost = cost,
                    grossProfit = gp
                )
            }
            .sortedByDescending { it.netSales }

        return SalesDetailedReport(
            invoiceCount = postedSales.size,
            returnCount = periodReturns.size,
            grossSalesSubtotal = grossSubtotal,
            lineDiscountsTotal = lineDiscounts,
            invoiceDiscountsTotal = invoiceDiscounts,
            totalDiscounts = totalDiscounts,
            taxCollected = taxCollected,
            grossSalesExTaxAfterDiscounts = grossExTax,
            grossSalesWithTax = grossWithTax,
            returnsTotal = returnsTotal,
            netSalesExTax = netSalesExTax,
            grossCogs = grossCogs,
            returnedCogs = returnedCogs,
            netCogs = netCogs,
            grossProfit = grossProfit,
            cashReceivedAtSale = cashAtSale,
            creditSalesOutstanding = creditOutstanding,
            debtCollectedInPeriod = debtCollected,
            cashInvoiceCount = postedSales.count { it.invoice.paymentMethod == com.example.data.local.PaymentMethod.CASH },
            creditInvoiceCount = postedSales.count { it.invoice.paymentMethod == com.example.data.local.PaymentMethod.CREDIT },
            partialInvoiceCount = postedSales.count { it.invoice.paymentMethod == com.example.data.local.PaymentMethod.PARTIAL },
            categoryBreakdown = categoryBreakdown,
            productRows = productRows,
            invoices = postedSales,
            returns = periodReturns
        )
    }

    fun buildPurchasesDetailedReport(
        invoices: List<InvoiceWithItems>,
        returns: List<ReturnEntity>,
        debtPayments: List<DebtPaymentEntity>,
        period: PeriodFilter
    ): PurchasesDetailedReport {
        val postedPurchases = invoices.filter {
            it.invoice.status == InvoiceStatus.POSTED &&
                it.invoice.invoiceType == InvoiceType.PURCHASE &&
                it.invoice.invoiceDateMs in period.startMs..period.endMs
        }
        val periodReturns = returns.filter {
            it.returnType == ReturnType.PURCHASE_RETURN &&
                it.returnDateMs in period.startMs..period.endMs
        }
        val grossSub = sumMoney(postedPurchases.map { it.invoice.subtotal })
        val discounts = sumMoney(postedPurchases.map { it.invoice.discountAmount })
        val extras = sumMoney(postedPurchases.map { it.invoice.extraCosts })
        val grossTotal = sumMoney(postedPurchases.map { it.invoice.netTotal })
        val returnsTotal = sumMoney(periodReturns.map { it.totalRefundAmount })
        val netPurchases = AccountingEngine.roundMoney((grossTotal - returnsTotal).coerceAtLeast(0.0))
        val paid = sumMoney(postedPurchases.map { it.invoice.paidAmount })
        val remaining = sumMoney(postedPurchases.map { it.invoice.remainingAmount })
        val supplierDebtPaid = sumMoney(
            debtPayments.filter {
                it.partyType == PartyType.SUPPLIER && it.paymentDateMs in period.startMs..period.endMs
            }.map { it.amount }
        )

        return PurchasesDetailedReport(
            invoiceCount = postedPurchases.size,
            returnCount = periodReturns.size,
            grossSubtotal = grossSub,
            discountsTotal = discounts,
            extraCostsTotal = extras,
            grossPurchasesWithExtras = grossTotal,
            returnsTotal = returnsTotal,
            netPurchases = netPurchases,
            paidAtPurchase = paid,
            payableRemaining = remaining,
            supplierDebtPaidInPeriod = supplierDebtPaid,
            invoices = postedPurchases,
            returns = periodReturns
        )
    }

    fun buildTrueProfitDetailedReport(
        salesReport: SalesDetailedReport,
        purchasesReport: PurchasesDetailedReport,
        expenses: List<ExpenseEntity>,
        cashTransactions: List<CashTransactionEntity>,
        stockMovements: List<StockMovementEntity>,
        auditLogs: List<AuditLogEntity>,
        period: PeriodFilter
    ): TrueProfitDetailedReport {
        val operatingExpenses = sumMoney(
            expenses.filter { it.expenseDateMs in period.startMs..period.endMs }.map { it.amount }
        )
        val otherIncome = sumMoney(
            cashTransactions.filter {
                it.txType == CashTxType.OTHER_INCOME && it.occurredAtMs in period.startMs..period.endMs
            }.map { it.amountSigned }
        )
        val otherOutflows = sumMoney(
            cashTransactions.filter {
                it.txType == CashTxType.OTHER_OUTFLOW && it.occurredAtMs in period.startMs..period.endMs
            }.map { -it.amountSigned }
        )
        val damagedLoss = sumMoney(
            stockMovements.filter {
                it.movementType == MovementType.DAMAGED && it.occurredAtMs in period.startMs..period.endMs
            }.map { abs(it.quantityDelta * it.unitCost) }
        )
        val badDebtLoss = parseBadDebtLoss(auditLogs, period.startMs, period.endMs)
        val personalDrawings = sumMoney(
            cashTransactions.filter {
                it.txType == CashTxType.PERSONAL_DRAWING && it.occurredAtMs in period.startMs..period.endMs
            }.map { -it.amountSigned }
        )
        val cashVarianceNet = sumMoney(
            cashTransactions.filter {
                it.txType == CashTxType.CLOSING_VARIANCE && it.occurredAtMs in period.startMs..period.endMs
            }.map { it.amountSigned }
        )
        val inventoryAdjustmentsNet = sumMoney(
            stockMovements.filter {
                it.movementType == MovementType.ADJUSTMENT &&
                    it.occurredAtMs in period.startMs..period.endMs &&
                    it.reason != "رصيد افتتاحي عند إضافة الصنف"
            }.map { it.quantityDelta * it.unitCost }
        )

        val totalDeductions = AccountingEngine.roundMoney(operatingExpenses + otherOutflows + damagedLoss + badDebtLoss)
        val netOperatingProfit = AccountingEngine.roundMoney(
            salesReport.grossProfit + otherIncome - totalDeductions
        )
        val finalNetResult = AccountingEngine.roundMoney(
            netOperatingProfit + cashVarianceNet + inventoryAdjustmentsNet
        )

        val categoryProfits = salesReport.categoryBreakdown.map { c ->
            CategoryTrueProfitRow(
                category = c.category,
                netSales = c.netSales,
                netCogs = c.netCost,
                grossProfit = c.grossProfit,
                marginPercent = AccountingEngine.calculateProfitMarginPercent(c.netSales, c.netCost)
            )
        }

        return TrueProfitDetailedReport(
            grossSalesBeforeReturns = salesReport.grossSalesExTaxAfterDiscounts,
            totalDiscounts = salesReport.totalDiscounts,
            taxExcludedFromRevenue = salesReport.taxCollected,
            salesReturns = salesReport.returnsTotal,
            netSales = salesReport.netSalesExTax,
            grossCogs = salesReport.grossCogs,
            returnedCogs = salesReport.returnedCogs,
            netCogs = salesReport.netCogs,
            grossProfit = salesReport.grossProfit,
            otherIncome = otherIncome,
            operatingExpenses = operatingExpenses,
            damagedStockLoss = damagedLoss,
            badDebtLoss = badDebtLoss,
            totalOperatingDeductions = totalDeductions,
            netOperatingProfit = netOperatingProfit,
            cashVarianceNet = cashVarianceNet,
            inventoryAdjustmentsNet = inventoryAdjustmentsNet,
            finalNetResult = finalNetResult,
            grossMarginPercent = if (salesReport.netSalesExTax > 0.0) {
                AccountingEngine.roundMoney((salesReport.grossProfit / salesReport.netSalesExTax) * 100.0)
            } else 0.0,
            netMarginPercent = if (salesReport.netSalesExTax > 0.0) {
                AccountingEngine.roundMoney((netOperatingProfit / salesReport.netSalesExTax) * 100.0)
            } else 0.0,
            personalDrawingsExcludedFromPl = personalDrawings,
            purchasesExcludedFromPl = purchasesReport.netPurchases,
            productProfits = salesReport.productRows,
            categoryProfits = categoryProfits
        )
    }

    fun buildExpensesAndDrawingsReport(
        expenses: List<ExpenseEntity>,
        cashTransactions: List<CashTransactionEntity>,
        purchasesReport: PurchasesDetailedReport,
        period: PeriodFilter
    ): ExpensesAndDrawingsReport {
        val periodExpenses = expenses.filter { it.expenseDateMs in period.startMs..period.endMs }
            .sortedByDescending { it.expenseDateMs }
        val totalExp = sumMoney(periodExpenses.map { it.amount })
        val cashExp = sumMoney(
            periodExpenses.filter { it.paymentMethod == com.example.data.local.PaymentMethod.CASH }.map { it.amount }
        )
        val unpaidExp = AccountingEngine.roundMoney((totalExp - cashExp).coerceAtLeast(0.0))

        val byCat = periodExpenses
            .groupBy { it.category.ifBlank { "مصاريف عامة" } }
            .map { (cat, list) ->
                val amt = sumMoney(list.map { it.amount })
                ExpenseCategoryBreakdown(
                    category = cat,
                    totalAmount = amt,
                    count = list.size,
                    sharePercent = if (totalExp > 0.0) AccountingEngine.roundMoney((amt / totalExp) * 100.0) else 0.0
                )
            }
            .sortedByDescending { it.totalAmount }

        val periodDrawings = cashTransactions
            .filter { it.txType == CashTxType.PERSONAL_DRAWING && it.occurredAtMs in period.startMs..period.endMs }
            .sortedByDescending { it.occurredAtMs }
        val totalDrawings = sumMoney(periodDrawings.map { -it.amountSigned })
        val totalOtherOut = sumMoney(
            cashTransactions.filter {
                it.txType == CashTxType.OTHER_OUTFLOW && it.occurredAtMs in period.startMs..period.endMs
            }.map { -it.amountSigned }
        )

        return ExpensesAndDrawingsReport(
            totalOperatingExpenses = totalExp,
            cashExpenses = cashExp,
            unpaidExpenses = unpaidExp,
            expenseCount = periodExpenses.size,
            expensesByCategory = byCat,
            expenses = periodExpenses,
            totalPersonalDrawings = totalDrawings,
            drawingsCount = periodDrawings.size,
            personalDrawings = periodDrawings,
            totalOtherOutflows = totalOtherOut,
            totalPurchasesExcluded = purchasesReport.netPurchases
        )
    }

    fun buildCashboxStatementReport(
        cashTransactions: List<CashTransactionEntity>,
        cashAccounts: List<CashAccountEntity>,
        cashboxClosings: List<CashboxClosingEntity>,
        globalCashboxBalance: Double,
        selectedAccountId: Long?,
        period: PeriodFilter
    ): CashboxStatementReport {
        val scopedTxs = if (selectedAccountId == null) {
            cashTransactions
        } else {
            cashTransactions.filter { it.accountId == selectedAccountId }
        }
        val selectedName = if (selectedAccountId == null) {
            "جميع الحسابات النقدية"
        } else {
            cashAccounts.firstOrNull { it.id == selectedAccountId }?.name ?: "الصندوق الرئيسي"
        }

        val opening = sumMoney(
            scopedTxs.filter { it.occurredAtMs < period.startMs }.map { it.amountSigned }
        )
        val inPeriodChronological = scopedTxs
            .filter { it.occurredAtMs in period.startMs..period.endMs }
            .sortedWith(compareBy<CashTransactionEntity> { it.occurredAtMs }.thenBy { it.id })

        var running = bd(opening)
        val rows = inPeriodChronological.map { tx ->
            running = running.add(bd(tx.amountSigned))
            CashboxLedgerEntryRow(
                tx = tx,
                runningBalance = AccountingEngine.roundMoney(running.toDouble())
            )
        }.reversed() // Display newest first while preserving exact chronological runningBalance!

        val inflows = sumMoney(inPeriodChronological.filter { it.amountSigned > 0 }.map { it.amountSigned })
        val outflows = sumMoney(inPeriodChronological.filter { it.amountSigned < 0 }.map { -it.amountSigned })
        val netChange = AccountingEngine.roundMoney(inflows - outflows)
        val closing = AccountingEngine.roundMoney(opening + netChange)

        val scopedLedgerAllTime = sumMoney(scopedTxs.map { it.amountSigned })
        val reconciled = if (selectedAccountId == null) {
            AccountingEngine.isCashboxReconciled(globalCashboxBalance, scopedLedgerAllTime)
        } else {
            AccountingEngine.isCashboxReconciled(closing, sumMoney(scopedTxs.filter { it.occurredAtMs <= period.endMs }.map { it.amountSigned }))
        }

        val latestClosing = cashboxClosings
            .filter { selectedAccountId == null || it.accountId == selectedAccountId }
            .maxByOrNull { it.closingDateMs }

        return CashboxStatementReport(
            selectedAccountId = selectedAccountId,
            selectedAccountName = selectedName,
            accounts = cashAccounts,
            openingBalanceBeforePeriod = opening,
            periodInflows = inflows,
            periodOutflows = outflows,
            netPeriodChange = netChange,
            closingBalance = closing,
            globalSystemCashBalance = AccountingEngine.roundMoney(globalCashboxBalance),
            isReconciled = reconciled,
            cashSalesReceipts = sumMoney(inPeriodChronological.filter { it.txType == CashTxType.SALE_RECEIPT }.map { it.amountSigned }),
            debtCollectionsIn = sumMoney(inPeriodChronological.filter { it.txType == CashTxType.DEBT_COLLECTION }.map { it.amountSigned }),
            capitalInjectedIn = sumMoney(inPeriodChronological.filter { it.txType == CashTxType.CAPITAL_IN }.map { it.amountSigned }),
            otherIncomeIn = sumMoney(inPeriodChronological.filter { it.txType == CashTxType.OTHER_INCOME }.map { it.amountSigned }),
            purchasePaymentsOut = sumMoney(inPeriodChronological.filter { it.txType == CashTxType.PURCHASE_PAYMENT }.map { -it.amountSigned }),
            supplierPaymentsOut = sumMoney(inPeriodChronological.filter { it.txType == CashTxType.SUPPLIER_PAYMENT }.map { -it.amountSigned }),
            operatingExpenseCashOut = sumMoney(inPeriodChronological.filter { it.txType == CashTxType.EXPENSE_PAYMENT }.map { -it.amountSigned }),
            personalDrawingsOut = sumMoney(inPeriodChronological.filter { it.txType == CashTxType.PERSONAL_DRAWING }.map { -it.amountSigned }),
            saleRefundsOut = sumMoney(inPeriodChronological.filter { it.txType == CashTxType.SALE_RETURN_REFUND }.map { -it.amountSigned }),
            latestClosing = latestClosing,
            ledgerRows = rows
        )
    }

    fun buildComprehensiveInventoryReport(
        products: List<ProductEntity>,
        productUnits: List<ProductUnitEntity>,
        stockCounts: List<StockCountEntity>,
        stockMovements: List<StockMovementEntity>,
        staleDaysThreshold: Int,
        period: PeriodFilter,
        nowMs: Long = System.currentTimeMillis()
    ): ComprehensiveInventoryReport {
        val unitsByProduct = productUnits.groupBy { it.productId }
        val staleIds = MamoAiTools.findStaleProducts(products, staleDaysThreshold, nowMs).map { it.id }.toSet()

        val rows = products.map { p ->
            val pUnits = unitsByProduct[p.id].orEmpty().map { u ->
                val factor = if (u.conversionToBase > 0.0) u.conversionToBase else 1.0
                UnitStockEquivalent(
                    unitName = u.unitName,
                    conversionToBase = factor,
                    qtyInUnit = AccountingEngine.roundQty(p.quantity / factor),
                    unitRetailPrice = u.sellingPrice,
                    unitWholesalePrice = u.wholesalePrice
                )
            }
            val costVal = AccountingEngine.roundMoney(p.quantity * p.averageCost)
            val retailVal = AccountingEngine.roundMoney(p.quantity * p.sellingPrice)
            InventoryItemValuationRow(
                productId = p.id,
                name = p.name,
                category = p.category,
                sku = p.sku,
                barcode = p.barcode,
                baseUnit = p.baseUnit,
                openingQuantity = p.openingQuantity,
                openingUnitCost = p.openingUnitCost,
                currentQuantity = p.quantity,
                weightedAverageCost = p.averageCost,
                lastPurchaseCost = p.lastPurchaseCost,
                sellingPrice = p.sellingPrice,
                wholesalePrice = p.wholesalePrice,
                totalCostValue = costVal,
                totalRetailValue = retailVal,
                potentialGrossProfit = AccountingEngine.roundMoney(retailVal - costVal),
                minStockLevel = p.minStockLevel,
                isLowStock = p.quantity <= p.minStockLevel,
                isStale = p.id in staleIds,
                unitEquivalents = pUnits
            )
        }.sortedByDescending { it.totalCostValue }

        val periodCounts = stockCounts.filter { it.countedAtMs in period.startMs..period.endMs }
        val pendingCounts = stockCounts.filter { it.status == "PENDING" }
        val approvedCounts = periodCounts.filter { it.status == "APPROVED" }
        val damagedVal = sumMoney(
            stockMovements.filter {
                it.movementType == MovementType.DAMAGED && it.occurredAtMs in period.startMs..period.endMs
            }.map { abs(it.quantityDelta * it.unitCost) }
        )

        return ComprehensiveInventoryReport(
            activeProductCount = products.size,
            totalUnitsInStock = sumQty(products.map { it.quantity }),
            openingInventoryCostValue = sumMoney(products.map { it.openingQuantity * it.openingUnitCost }),
            totalValuationAtCost = sumMoney(rows.map { it.totalCostValue }),
            totalValuationAtRetail = sumMoney(rows.map { it.totalRetailValue }),
            totalPotentialProfit = sumMoney(rows.map { it.potentialGrossProfit }),
            lowStockCount = rows.count { it.isLowStock },
            outOfStockCount = rows.count { it.currentQuantity <= 0.0 },
            staleCount = rows.count { it.isStale },
            pendingStockCountSessions = pendingCounts.size,
            approvedStockCountSessions = approvedCounts.size,
            pendingVarianceNetValue = sumMoney(pendingCounts.map { it.varianceValue }),
            approvedVarianceNetValue = sumMoney(approvedCounts.map { it.varianceValue }),
            damagedWriteOffValueInPeriod = damagedVal,
            items = rows,
            stockCounts = stockCounts,
            recentMovements = stockMovements.filter { it.occurredAtMs in period.startMs..period.endMs }.take(80)
        )
    }

    fun buildCapitalPositionReport(
        products: List<ProductEntity>,
        parties: List<PartyEntity>,
        invoices: List<InvoiceWithItems>,
        cashTransactions: List<CashTransactionEntity>,
        expenses: List<ExpenseEntity>,
        stockMovements: List<StockMovementEntity>,
        returns: List<ReturnEntity>,
        auditLogs: List<AuditLogEntity>,
        cashboxBalance: Double
    ): CapitalPositionReport {
        val productsById = products.associateBy { it.id }
        val cash = AccountingEngine.roundMoney(cashboxBalance)
        val inventoryCost = sumMoney(products.map { it.quantity * it.averageCost })
        val customerParties = parties.filter { it.partyType == PartyType.CUSTOMER }
        val supplierParties = parties.filter { it.partyType == PartyType.SUPPLIER }
        val receivables = sumMoney(customerParties.map { it.balanceDue })
        val payables = sumMoney(supplierParties.map { it.balanceDue })

        val postedSales = invoices.filter {
            it.invoice.status == InvoiceStatus.POSTED && it.invoice.invoiceType == InvoiceType.SALE
        }
        val taxPayable = sumMoney(postedSales.map { it.invoice.taxAmount })
        val unpaidExpensesPayable = sumMoney(
            expenses.filter { it.paymentMethod != com.example.data.local.PaymentMethod.CASH }.map { it.amount }
        )

        val totalAssets = AccountingEngine.roundMoney(cash + inventoryCost + receivables)
        val totalLiabilities = AccountingEngine.roundMoney(payables + taxPayable + unpaidExpensesPayable)
        val netAssets = AccountingEngine.roundMoney(totalAssets - totalLiabilities)

        // Equity reconciliation side (since inception)
        val paidInCapital = sumMoney(cashTransactions.filter { it.txType == CashTxType.CAPITAL_IN }.map { it.amountSigned })
        val personalDrawings = sumMoney(cashTransactions.filter { it.txType == CashTxType.PERSONAL_DRAWING }.map { -it.amountSigned })

        val totalSalesExTax = sumMoney(postedSales.map { it.invoice.netTotal - it.invoice.taxAmount })
        val totalSalesReturns = sumMoney(returns.filter { it.returnType == ReturnType.SALE_RETURN }.map { it.totalRefundAmount })
        val netSalesAll = (totalSalesExTax - totalSalesReturns).coerceAtLeast(0.0)

        val grossCogsAll = sumMoney(postedSales.map { it.invoice.totalCost })
        val returnedCogsAll = computeReturnedCogsInRange(returns, stockMovements, productsById, 0L, Long.MAX_VALUE)
        val netCogsAll = (grossCogsAll - returnedCogsAll).coerceAtLeast(0.0)

        val totalExpAll = sumMoney(expenses.map { it.amount })
        val otherIncomeAll = sumMoney(cashTransactions.filter { it.txType == CashTxType.OTHER_INCOME }.map { it.amountSigned })
        val otherOutflowAll = sumMoney(cashTransactions.filter { it.txType == CashTxType.OTHER_OUTFLOW }.map { -it.amountSigned })
        val damagedLossAll = sumMoney(stockMovements.filter { it.movementType == MovementType.DAMAGED }.map { abs(it.quantityDelta * it.unitCost) })
        val badDebtLossAll = parseBadDebtLoss(auditLogs, 0L, Long.MAX_VALUE)

        val cumulativeOperatingProfit = AccountingEngine.roundMoney(
            (netSalesAll - netCogsAll) + otherIncomeAll - totalExpAll - otherOutflowAll - damagedLossAll - badDebtLossAll
        )
        val cumulativeInventoryAdj = sumMoney(
            stockMovements.filter { it.movementType == MovementType.ADJUSTMENT }.map { it.quantityDelta * it.unitCost }
        )
        val cumulativeCashVariances = sumMoney(
            cashTransactions.filter { it.txType == CashTxType.CLOSING_VARIANCE }.map { it.amountSigned }
        )
        val retainedEarnings = AccountingEngine.roundMoney(
            cumulativeOperatingProfit + cumulativeInventoryAdj + cumulativeCashVariances
        )
        val totalOwnerEquity = AccountingEngine.roundMoney(
            paidInCapital + retainedEarnings - personalDrawings
        )
        val diff = AccountingEngine.roundMoney(netAssets - totalOwnerEquity)

        return CapitalPositionReport(
            cashAndBanks = cash,
            inventoryAtCost = inventoryCost,
            receivablesFromCustomers = receivables,
            totalAssets = totalAssets,
            payablesToSuppliers = payables,
            taxPayable = taxPayable,
            unpaidExpensesPayable = unpaidExpensesPayable,
            totalLiabilities = totalLiabilities,
            netAssets = netAssets,
            paidInCapital = paidInCapital,
            cumulativeOperatingProfit = cumulativeOperatingProfit,
            cumulativeInventoryAdjustments = cumulativeInventoryAdj,
            cumulativeCashVariances = cumulativeCashVariances,
            cumulativeRetainedEarnings = retainedEarnings,
            personalDrawings = personalDrawings,
            totalOwnerEquity = totalOwnerEquity,
            reconciliationDiff = diff,
            isBalanced = abs(diff) < 1.0,
            customersWithDebtCount = customerParties.count { it.balanceDue > 0.0 },
            suppliersWithDebtCount = supplierParties.count { it.balanceDue > 0.0 }
        )
    }

    fun buildOfflineAnalytics(
        products: List<ProductEntity>,
        invoices: List<InvoiceWithItems>,
        expenses: List<ExpenseEntity>,
        cashTransactions: List<CashTransactionEntity>,
        stockMovements: List<StockMovementEntity>,
        returns: List<ReturnEntity>,
        salesReport: SalesDetailedReport,
        expensesReport: ExpensesAndDrawingsReport,
        period: PeriodFilter,
        nowMs: Long = System.currentTimeMillis()
    ): OfflineFinancialAnalytics {
        val productsById = products.associateBy { it.id }
        val dayMs = 86_400_000L
        val effectiveStart = if (period.startMs <= 0L) {
            val minInv = invoices.minOfOrNull { it.invoice.invoiceDateMs }
            val minExp = expenses.minOfOrNull { it.expenseDateMs }
            listOfNotNull(minInv, minExp).minOrNull() ?: (nowMs - 30L * dayMs)
        } else period.startMs
        val effectiveEnd = minOf(period.endMs, maxOf(nowMs, effectiveStart)).coerceAtLeast(effectiveStart)
        val spanMs = effectiveEnd - effectiveStart

        val windows = mutableListOf<Triple<String, String, Pair<Long, Long>>>()
        if (spanMs <= dayMs + 3_600_000L) {
            val baseCal = Calendar.getInstance().apply {
                timeInMillis = effectiveStart
                set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val fmt = SimpleDateFormat("dd/MM", Locale.US)
            val dLbl = fmt.format(Date(effectiveStart))
            listOf(0 to "فجر", 6 to "صباح", 12 to "ظهر", 18 to "مساء").forEach { (h, lbl) ->
                val bS = (baseCal.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, h) }.timeInMillis
                val bE = (baseCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, h + 5); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
                }.timeInMillis
                windows.add(Triple(lbl, "$dLbl • $lbl", bS to bE))
            }
        } else if (spanMs <= 35L * dayMs) {
            val sdfShort = SimpleDateFormat("dd/MM", Locale.US)
            val sdfDetail = SimpleDateFormat("yyyy/MM/dd", Locale.US)
            val cal = Calendar.getInstance().apply {
                timeInMillis = effectiveStart
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            var guard = 0
            while (cal.timeInMillis <= effectiveEnd && guard < 36) {
                val bS = cal.timeInMillis
                val bE = (cal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
                }.timeInMillis
                val dt = Date(bS)
                windows.add(Triple(sdfShort.format(dt), sdfDetail.format(dt), bS to bE))
                cal.add(Calendar.DAY_OF_YEAR, 1)
                guard++
            }
        } else {
            val sdfShort = SimpleDateFormat("MM/yy", Locale.US)
            val sdfDetail = SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("ar"))
            val cal = Calendar.getInstance().apply {
                timeInMillis = effectiveStart
                set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            var guard = 0
            while (cal.timeInMillis <= effectiveEnd && guard < 36) {
                val bS = cal.timeInMillis
                val next = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                val bE = next.timeInMillis - 1L
                val dt = Date(bS)
                windows.add(Triple(sdfShort.format(dt), sdfDetail.format(dt), bS to bE))
                cal.add(Calendar.MONTH, 1)
                guard++
            }
        }

        val timeSeries = windows.map { (shortLbl, detailLbl, bounds) ->
            val (bS, bE) = bounds
            val bSales = invoices.filter {
                it.invoice.status == InvoiceStatus.POSTED &&
                    it.invoice.invoiceType == InvoiceType.SALE &&
                    it.invoice.invoiceDateMs in bS..bE
            }
            val bPurchases = invoices.filter {
                it.invoice.status == InvoiceStatus.POSTED &&
                    it.invoice.invoiceType == InvoiceType.PURCHASE &&
                    it.invoice.invoiceDateMs in bS..bE
            }
            val bSaleReturns = returns.filter { it.returnType == ReturnType.SALE_RETURN && it.returnDateMs in bS..bE }
            val bPurReturns = returns.filter { it.returnType == ReturnType.PURCHASE_RETURN && it.returnDateMs in bS..bE }

            val salesExTax = sumMoney(bSales.map { it.invoice.netTotal - it.invoice.taxAmount })
            val sRetTotal = sumMoney(bSaleReturns.map { it.totalRefundAmount })
            val netS = AccountingEngine.roundMoney((salesExTax - sRetTotal).coerceAtLeast(0.0))

            val purTotal = sumMoney(bPurchases.map { it.invoice.netTotal })
            val pRetTotal = sumMoney(bPurReturns.map { it.totalRefundAmount })
            val netP = AccountingEngine.roundMoney((purTotal - pRetTotal).coerceAtLeast(0.0))

            val bCogsGross = sumMoney(bSales.map { it.invoice.totalCost })
            val bCogsRet = computeReturnedCogsInRange(returns, stockMovements, productsById, bS, bE)
            val bCogsNet = (bCogsGross - bCogsRet).coerceAtLeast(0.0)
            val bExp = sumMoney(expenses.filter { it.expenseDateMs in bS..bE }.map { it.amount })
            val bOtherInc = sumMoney(cashTransactions.filter { it.txType == CashTxType.OTHER_INCOME && it.occurredAtMs in bS..bE }.map { it.amountSigned })
            val bProfit = AccountingEngine.roundMoney(netS - bCogsNet + bOtherInc - bExp)

            TimeSeriesFinancialPoint(
                label = shortLbl,
                detailLabel = detailLbl,
                netSales = netS,
                netPurchases = netP,
                operatingExpenses = bExp,
                netProfit = bProfit
            )
        }

        val totalCatSales = sumMoney(salesReport.categoryBreakdown.map { it.netSales })
        val salesByCategory = salesReport.categoryBreakdown.map {
            CategoryShareSlice(
                label = it.category,
                amount = it.netSales,
                sharePercent = if (totalCatSales > 0.0) AccountingEngine.roundMoney((it.netSales / totalCatSales) * 100.0) else 0.0
            )
        }

        val expensesByCat = expensesReport.expensesByCategory.map {
            CategoryShareSlice(label = it.category, amount = it.totalAmount, sharePercent = it.sharePercent)
        }

        val cashTotal = sumMoney(salesReport.invoices.filter { it.invoice.paymentMethod == com.example.data.local.PaymentMethod.CASH }.map { it.invoice.netTotal })
        val creditTotal = sumMoney(salesReport.invoices.filter { it.invoice.paymentMethod == com.example.data.local.PaymentMethod.CREDIT }.map { it.invoice.netTotal })
        val partialTotal = sumMoney(salesReport.invoices.filter { it.invoice.paymentMethod == com.example.data.local.PaymentMethod.PARTIAL }.map { it.invoice.netTotal })
        val mixTotal = AccountingEngine.roundMoney(cashTotal + creditTotal + partialTotal)
        val paymentMix = listOf(
            CategoryShareSlice("مبيعات نقدية", cashTotal, if (mixTotal > 0.0) AccountingEngine.roundMoney((cashTotal / mixTotal) * 100.0) else 0.0),
            CategoryShareSlice("مبيعات آجلة", creditTotal, if (mixTotal > 0.0) AccountingEngine.roundMoney((creditTotal / mixTotal) * 100.0) else 0.0),
            CategoryShareSlice("دفع جزئي", partialTotal, if (mixTotal > 0.0) AccountingEngine.roundMoney((partialTotal / mixTotal) * 100.0) else 0.0)
        ).filter { it.amount > 0.0 }

        return OfflineFinancialAnalytics(
            periodLabel = period.label,
            timeSeries = timeSeries,
            salesByCategory = salesByCategory,
            expensesByCategory = expensesByCat,
            paymentMix = paymentMix,
            totalNetSales = sumMoney(timeSeries.map { it.netSales }),
            totalNetPurchases = sumMoney(timeSeries.map { it.netPurchases }),
            totalExpenses = sumMoney(timeSeries.map { it.operatingExpenses }),
            totalNetProfit = sumMoney(timeSeries.map { it.netProfit })
        )
    }

    private fun buildPeriodSnapshotRow(
        products: List<ProductEntity>,
        invoices: List<InvoiceWithItems>,
        expenses: List<ExpenseEntity>,
        cashTransactions: List<CashTransactionEntity>,
        stockMovements: List<StockMovementEntity>,
        returns: List<ReturnEntity>,
        auditLogs: List<AuditLogEntity>,
        debtPayments: List<DebtPaymentEntity>,
        filter: PeriodFilter
    ): PeriodSnapshotRow {
        val sr = buildSalesDetailedReport(products, invoices, returns, stockMovements, debtPayments, filter)
        val pr = buildPurchasesDetailedReport(invoices, returns, debtPayments, filter)
        val tp = buildTrueProfitDetailedReport(sr, pr, expenses, cashTransactions, stockMovements, auditLogs, filter)
        return PeriodSnapshotRow(
            label = filter.label,
            periodFilter = filter,
            grossSales = sr.grossSalesExTaxAfterDiscounts,
            salesReturns = sr.returnsTotal,
            netSales = sr.netSalesExTax,
            netPurchases = pr.netPurchases,
            operatingExpenses = tp.operatingExpenses,
            grossProfit = tp.grossProfit,
            netOperatingProfit = tp.netOperatingProfit,
            cashCollected = AccountingEngine.roundMoney(sr.cashReceivedAtSale + sr.debtCollectedInPeriod),
            creditSalesOutstanding = sr.creditSalesOutstanding,
            salesInvoiceCount = sr.invoiceCount,
            purchaseInvoiceCount = pr.invoiceCount
        )
    }

    fun buildComprehensiveBundle(
        products: List<ProductEntity>,
        productUnits: List<ProductUnitEntity>,
        parties: List<PartyEntity>,
        invoices: List<InvoiceWithItems>,
        cashTransactions: List<CashTransactionEntity>,
        cashAccounts: List<CashAccountEntity>,
        cashboxClosings: List<CashboxClosingEntity>,
        expenses: List<ExpenseEntity>,
        debtPayments: List<DebtPaymentEntity>,
        stockMovements: List<StockMovementEntity>,
        stockCounts: List<StockCountEntity>,
        returns: List<ReturnEntity>,
        auditLogs: List<AuditLogEntity>,
        archives: List<MonthlyReportArchiveEntity>,
        cashboxBalance: Double,
        staleDaysThreshold: Int,
        activePeriodFilter: PeriodFilter,
        selectedCashAccountId: Long? = null,
        currencySymbol: String = "ل.س",
        nowMs: Long = System.currentTimeMillis()
    ): ComprehensiveReportsBundle {
        val salesReport = buildSalesDetailedReport(products, invoices, returns, stockMovements, debtPayments, activePeriodFilter)
        val purchasesReport = buildPurchasesDetailedReport(invoices, returns, debtPayments, activePeriodFilter)
        val trueProfitReport = buildTrueProfitDetailedReport(salesReport, purchasesReport, expenses, cashTransactions, stockMovements, auditLogs, activePeriodFilter)
        val expensesReport = buildExpensesAndDrawingsReport(expenses, cashTransactions, purchasesReport, activePeriodFilter)
        val cashboxStatement = buildCashboxStatementReport(cashTransactions, cashAccounts, cashboxClosings, cashboxBalance, selectedCashAccountId, activePeriodFilter)
        val inventoryReport = buildComprehensiveInventoryReport(products, productUnits, stockCounts, stockMovements, staleDaysThreshold, activePeriodFilter, nowMs)
        val capitalPosition = buildCapitalPositionReport(products, parties, invoices, cashTransactions, expenses, stockMovements, returns, auditLogs, cashboxBalance)
        val analytics = buildOfflineAnalytics(products, invoices, expenses, cashTransactions, stockMovements, returns, salesReport, expensesReport, activePeriodFilter, nowMs)

        val todayF = resolvePeriodFilter(ReportPeriodPreset.TODAY, nowMs = nowMs)
        val weekF = resolvePeriodFilter(ReportPeriodPreset.SEVEN_DAYS, nowMs = nowMs)
        val monthF = resolvePeriodFilter(ReportPeriodPreset.THIS_MONTH, nowMs = nowMs)
        val yearF = resolvePeriodFilter(ReportPeriodPreset.THIS_YEAR, nowMs = nowMs)
        val allF = resolvePeriodFilter(ReportPeriodPreset.ALL, nowMs = nowMs)

        val activeSnap = PeriodSnapshotRow(
            label = activePeriodFilter.label,
            periodFilter = activePeriodFilter,
            grossSales = salesReport.grossSalesExTaxAfterDiscounts,
            salesReturns = salesReport.returnsTotal,
            netSales = salesReport.netSalesExTax,
            netPurchases = purchasesReport.netPurchases,
            operatingExpenses = trueProfitReport.operatingExpenses,
            grossProfit = trueProfitReport.grossProfit,
            netOperatingProfit = trueProfitReport.netOperatingProfit,
            cashCollected = AccountingEngine.roundMoney(salesReport.cashReceivedAtSale + salesReport.debtCollectedInPeriod),
            creditSalesOutstanding = salesReport.creditSalesOutstanding,
            salesInvoiceCount = salesReport.invoiceCount,
            purchaseInvoiceCount = purchasesReport.invoiceCount
        )

        val span = (activePeriodFilter.endMs - activePeriodFilter.startMs).coerceAtLeast(86_400_000L)
        val prevFilter = if (activePeriodFilter.startMs > 0L) {
            PeriodFilter("الفترة السابقة", (activePeriodFilter.startMs - span - 1L).coerceAtLeast(0L), activePeriodFilter.startMs - 1L)
        } else null
        val prevSnap = prevFilter?.let {
            buildPeriodSnapshotRow(products, invoices, expenses, cashTransactions, stockMovements, returns, auditLogs, debtPayments, it)
        }

        val salesGrowth = if (prevSnap != null && prevSnap.netSales > 0.0) {
            AccountingEngine.roundMoney(((activeSnap.netSales - prevSnap.netSales) / prevSnap.netSales) * 100.0)
        } else 0.0
        val profitGrowth = if (prevSnap != null && abs(prevSnap.netOperatingProfit) > 0.01) {
            AccountingEngine.roundMoney(((activeSnap.netOperatingProfit - prevSnap.netOperatingProfit) / abs(prevSnap.netOperatingProfit)) * 100.0)
        } else 0.0
        val collectionRatio = if (salesReport.grossSalesWithTax > 0.0) {
            AccountingEngine.roundMoney((salesReport.cashReceivedAtSale / salesReport.grossSalesWithTax) * 100.0)
        } else 100.0

        val periodDashboard = PeriodDashboardReport(
            activePeriod = activeSnap,
            todaySnapshot = buildPeriodSnapshotRow(products, invoices, expenses, cashTransactions, stockMovements, returns, auditLogs, debtPayments, todayF),
            weekSnapshot = buildPeriodSnapshotRow(products, invoices, expenses, cashTransactions, stockMovements, returns, auditLogs, debtPayments, weekF),
            monthSnapshot = buildPeriodSnapshotRow(products, invoices, expenses, cashTransactions, stockMovements, returns, auditLogs, debtPayments, monthF),
            yearSnapshot = buildPeriodSnapshotRow(products, invoices, expenses, cashTransactions, stockMovements, returns, auditLogs, debtPayments, yearF),
            allTimeSnapshot = buildPeriodSnapshotRow(products, invoices, expenses, cashTransactions, stockMovements, returns, auditLogs, debtPayments, allF),
            salesGrowthVsPreviousPct = salesGrowth,
            profitGrowthVsPreviousPct = profitGrowth,
            collectionRatioPct = collectionRatio
        )

        val drillDowns = buildDrillDownsMap(
            salesReport = salesReport,
            purchasesReport = purchasesReport,
            trueProfitReport = trueProfitReport,
            expensesReport = expensesReport,
            cashboxStatement = cashboxStatement,
            inventoryReport = inventoryReport,
            capitalPosition = capitalPosition,
            parties = parties,
            stockMovements = stockMovements,
            debtPayments = debtPayments,
            auditLogs = auditLogs,
            period = activePeriodFilter,
            cur = currencySymbol
        )

        return ComprehensiveReportsBundle(
            generatedAtMs = nowMs,
            periodFilter = activePeriodFilter,
            periodDashboard = periodDashboard,
            salesReport = salesReport,
            purchasesReport = purchasesReport,
            trueProfitReport = trueProfitReport,
            expensesDrawingsReport = expensesReport,
            cashboxStatement = cashboxStatement,
            inventoryReport = inventoryReport,
            capitalPosition = capitalPosition,
            offlineAnalytics = analytics,
            archives = archives.sortedByDescending { it.yearMonth },
            drillDowns = drillDowns
        )
    }

    private fun buildDrillDownsMap(
        salesReport: SalesDetailedReport,
        purchasesReport: PurchasesDetailedReport,
        trueProfitReport: TrueProfitDetailedReport,
        expensesReport: ExpensesAndDrawingsReport,
        cashboxStatement: CashboxStatementReport,
        inventoryReport: ComprehensiveInventoryReport,
        capitalPosition: CapitalPositionReport,
        parties: List<PartyEntity>,
        stockMovements: List<StockMovementEntity>,
        debtPayments: List<DebtPaymentEntity>,
        auditLogs: List<AuditLogEntity>,
        period: PeriodFilter,
        cur: String
    ): Map<String, DrillDownPayload> {
        fun saleRow(wi: InvoiceWithItems) = DrillDownRow(
            id = wi.invoice.syncId,
            title = "${wi.invoice.invoiceNumber} — ${wi.invoice.partyName}",
            subtitle = "الدفع: ${ArabicFormatters.paymentMethodLabel(wi.invoice.paymentMethod)} • ${wi.items.size} صنف • خصم: ${ArabicFormatters.formatMoney(wi.invoice.discountAmount, cur)}",
            amountFormatted = ArabicFormatters.formatMoney(wi.invoice.netTotal, cur),
            dateFormatted = ArabicFormatters.formatDateTime(wi.invoice.invoiceDateMs),
            statusBadge = if (wi.invoice.remainingAmount > 0.0) "آجل ${ArabicFormatters.formatMoney(wi.invoice.remainingAmount, cur)}" else "مسددة",
            tone = if (wi.invoice.remainingAmount > 0.0) ReportTone.WARN else ReportTone.PROFIT,
            targetSectionName = "INVOICES_HUB",
            targetTab = 0
        )

        fun purchaseRow(wi: InvoiceWithItems) = DrillDownRow(
            id = wi.invoice.syncId,
            title = "${wi.invoice.invoiceNumber} — ${wi.invoice.partyName}",
            subtitle = "شحن: ${ArabicFormatters.formatMoney(wi.invoice.extraCosts, cur)} • ${wi.items.size} صنف",
            amountFormatted = ArabicFormatters.formatMoney(wi.invoice.netTotal, cur),
            dateFormatted = ArabicFormatters.formatDateTime(wi.invoice.invoiceDateMs),
            statusBadge = if (wi.invoice.remainingAmount > 0.0) "متبقي ${ArabicFormatters.formatMoney(wi.invoice.remainingAmount, cur)}" else "مدفوعة",
            tone = ReportTone.NEUTRAL,
            targetSectionName = "PURCHASES",
            targetTab = 0
        )

        val saleReturnRows = salesReport.returns.map { r ->
            DrillDownRow(
                id = r.syncId,
                title = "${r.returnNumber} — ${r.productName}",
                subtitle = "فاتورة ${r.originalInvoiceNumber} • ${ArabicFormatters.formatNumber(r.returnedQty)} ${r.unitName} (${r.reason})",
                amountFormatted = ArabicFormatters.formatMoney(r.totalRefundAmount, cur),
                dateFormatted = ArabicFormatters.formatDateTime(r.returnDateMs),
                statusBadge = r.partyName,
                tone = ReportTone.LOSS,
                targetSectionName = "INVOICES_HUB",
                targetTab = 2
            )
        }

        val purchaseReturnRows = purchasesReport.returns.map { r ->
            DrillDownRow(
                id = r.syncId,
                title = "${r.returnNumber} — ${r.productName}",
                subtitle = "فاتورة شراء ${r.originalInvoiceNumber} • ${ArabicFormatters.formatNumber(r.returnedQty)} ${r.unitName}",
                amountFormatted = ArabicFormatters.formatMoney(r.totalRefundAmount, cur),
                dateFormatted = ArabicFormatters.formatDateTime(r.returnDateMs),
                statusBadge = r.partyName,
                tone = ReportTone.WARN,
                targetSectionName = "INVOICES_HUB",
                targetTab = 2
            )
        }

        return mapOf(
            "SALES_NET" to DrillDownPayload(
                key = "SALES_NET",
                title = "فواتير المبيعات المعتمدة",
                explanation = "كل فواتير البيع المعتمدة خلال الفترة (${salesReport.invoiceCount} فاتورة) قبل وبعد المرتجعات",
                totalFormatted = ArabicFormatters.formatMoney(salesReport.netSalesExTax, cur),
                targetSectionName = "SALES",
                rows = salesReport.invoices.map(::saleRow)
            ),
            "SALES_CREDIT" to DrillDownPayload(
                key = "SALES_CREDIT",
                title = "المبيعات الآجلة غير المحصلة",
                explanation = "المبيعات الآجلة والجزئية لا تدخل الصندوق حتى يتم تحصيلها عبر سندات القبض",
                totalFormatted = ArabicFormatters.formatMoney(salesReport.creditSalesOutstanding, cur),
                targetSectionName = "PARTIES",
                targetTab = 0,
                rows = salesReport.invoices.filter { it.invoice.remainingAmount > 0.0 }.map(::saleRow)
            ),
            "SALES_RETURNS" to DrillDownPayload(
                key = "SALES_RETURNS",
                title = "تفاصيل مرتجعات المبيعات",
                explanation = "تُخصم من صافي المبيعات وتُعاد كميتها للمخزون وتُعكس تكلفتها من COGS (${ArabicFormatters.formatMoney(salesReport.returnedCogs, cur)})",
                totalFormatted = ArabicFormatters.formatMoney(salesReport.returnsTotal, cur),
                targetSectionName = "INVOICES_HUB",
                targetTab = 2,
                rows = saleReturnRows
            ),
            "DEBT_COLLECTIONS" to DrillDownPayload(
                key = "DEBT_COLLECTIONS",
                title = "تحصيلات ديون الزبائن",
                explanation = "سندات قبض الديون المستلمة خلال الفترة وتدخل الصندوق مباشرة",
                totalFormatted = ArabicFormatters.formatMoney(salesReport.debtCollectedInPeriod, cur),
                targetSectionName = "PARTIES",
                targetTab = 2,
                rows = debtPayments.filter { it.partyType == PartyType.CUSTOMER && it.paymentDateMs in period.startMs..period.endMs }
                    .map { dp ->
                        DrillDownRow(
                            id = dp.syncId,
                            title = dp.partyName,
                            subtitle = dp.notes.ifBlank { "دفعة تحصيل دين" },
                            amountFormatted = ArabicFormatters.formatMoney(dp.amount, cur),
                            dateFormatted = ArabicFormatters.formatDateTime(dp.paymentDateMs),
                            statusBadge = dp.staffName,
                            tone = ReportTone.PROFIT,
                            targetSectionName = "PARTIES",
                            targetTab = 2
                        )
                    }
            ),
            "PURCHASES_NET" to DrillDownPayload(
                key = "PURCHASES_NET",
                title = "فواتير المشتريات المعتمدة",
                explanation = "تزيد قيمة المخزون بالمتوسط المرجح ولا تُحسب مصروفاً تشغيلياً في الأرباح والخسائر",
                totalFormatted = ArabicFormatters.formatMoney(purchasesReport.netPurchases, cur),
                targetSectionName = "PURCHASES",
                rows = purchasesReport.invoices.map(::purchaseRow)
            ),
            "PURCHASE_RETURNS" to DrillDownPayload(
                key = "PURCHASE_RETURNS",
                title = "تفاصيل مرتجعات المشتريات",
                explanation = "تخفض رصيد المخزون وتُخفض ذمم الموردين أو تُرد نقداً للصندوق",
                totalFormatted = ArabicFormatters.formatMoney(purchasesReport.returnsTotal, cur),
                targetSectionName = "INVOICES_HUB",
                targetTab = 2,
                rows = purchaseReturnRows
            ),
            "SUPPLIER_PAYABLES" to DrillDownPayload(
                key = "SUPPLIER_PAYABLES",
                title = "المتبقي للموردين",
                explanation = "إجمالي الالتزامات الحالية المستحقة للموردين",
                totalFormatted = ArabicFormatters.formatMoney(capitalPosition.payablesToSuppliers, cur),
                targetSectionName = "PARTIES",
                targetTab = 1,
                rows = parties.filter { it.partyType == PartyType.SUPPLIER && it.balanceDue > 0.0 }.map { p ->
                    DrillDownRow(
                        id = p.syncId,
                        title = p.name,
                        subtitle = "إجمالي التعامل: ${ArabicFormatters.formatMoney(p.totalAmount, cur)} • مسدد: ${ArabicFormatters.formatMoney(p.paidAmount, cur)}",
                        amountFormatted = ArabicFormatters.formatMoney(p.balanceDue, cur),
                        dateFormatted = ArabicFormatters.formatDate(p.updatedAtMs),
                        statusBadge = p.phone,
                        tone = ReportTone.LOSS,
                        targetSectionName = "PARTIES",
                        targetTab = 1
                    )
                }
            ),
            "CUSTOMER_RECEIVABLES" to DrillDownPayload(
                key = "CUSTOMER_RECEIVABLES",
                title = "ذمم العملاء المدينة (لنا)",
                explanation = "إجمالي المبالغ المستحقة على الزبائن",
                totalFormatted = ArabicFormatters.formatMoney(capitalPosition.receivablesFromCustomers, cur),
                targetSectionName = "PARTIES",
                targetTab = 0,
                rows = parties.filter { it.partyType == PartyType.CUSTOMER && it.balanceDue > 0.0 }.map { p ->
                    DrillDownRow(
                        id = p.syncId,
                        title = p.name,
                        subtitle = "إجمالي الفواتير: ${ArabicFormatters.formatMoney(p.totalAmount, cur)} • محصل: ${ArabicFormatters.formatMoney(p.paidAmount, cur)}",
                        amountFormatted = ArabicFormatters.formatMoney(p.balanceDue, cur),
                        dateFormatted = ArabicFormatters.formatDate(p.updatedAtMs),
                        statusBadge = p.phone,
                        tone = ReportTone.GOLD,
                        targetSectionName = "PARTIES",
                        targetTab = 0
                    )
                }
            ),
            "COGS_NET" to DrillDownPayload(
                key = "COGS_NET",
                title = "تفاصيل تكلفة البضاعة المباعة (COGS)",
                explanation = "تعتمد على التكلفة التاريخية المثبتة وقت البيع (${ArabicFormatters.formatMoney(trueProfitReport.grossCogs, cur)}) ناقص تكلفة المرتجعات (${ArabicFormatters.formatMoney(trueProfitReport.returnedCogs, cur)})",
                totalFormatted = ArabicFormatters.formatMoney(trueProfitReport.netCogs, cur),
                targetSectionName = "SALES",
                rows = trueProfitReport.productProfits.map { row ->
                    DrillDownRow(
                        id = "cogs_${row.productId}",
                        title = row.productName,
                        subtitle = "كمية صافية: ${ArabicFormatters.formatNumber(row.netBaseQty)} ${row.baseUnit} • مبيعات: ${ArabicFormatters.formatMoney(row.netRevenue, cur)}",
                        amountFormatted = ArabicFormatters.formatMoney(row.netCost, cur),
                        dateFormatted = row.category,
                        statusBadge = "ربح ${ArabicFormatters.formatNumber(row.marginPercent)}%",
                        tone = ReportTone.GOLD,
                        targetSectionName = "INVENTORY"
                    )
                }
            ),
            "OPERATING_EXPENSES" to DrillDownPayload(
                key = "OPERATING_EXPENSES",
                title = "المصاريف التشغيلية",
                explanation = "المصاريف الإدارية والتشغيلية فقط — لا تشمل المشتريات ولا السحوبات الشخصية",
                totalFormatted = ArabicFormatters.formatMoney(expensesReport.totalOperatingExpenses, cur),
                targetSectionName = "CASH_EXPENSES",
                targetTab = 1,
                rows = expensesReport.expenses.map { e ->
                    DrillDownRow(
                        id = e.syncId,
                        title = "${e.category} — ${e.description.ifBlank { "مصروف تشغيلي" }}",
                        subtitle = "الدفع: ${ArabicFormatters.paymentMethodLabel(e.paymentMethod)} • ${e.staffName}",
                        amountFormatted = ArabicFormatters.formatMoney(e.amount, cur),
                        dateFormatted = ArabicFormatters.formatDateTime(e.expenseDateMs),
                        tone = ReportTone.LOSS,
                        targetSectionName = "CASH_EXPENSES",
                        targetTab = 1
                    )
                }
            ),
            "PERSONAL_DRAWINGS" to DrillDownPayload(
                key = "PERSONAL_DRAWINGS",
                title = "السحوبات الشخصية للمدير",
                explanation = "تُخفض النقدية وحقوق الملكية فقط ولا تُخصم من صافي الربح التشغيلي",
                totalFormatted = ArabicFormatters.formatMoney(expensesReport.totalPersonalDrawings, cur),
                targetSectionName = "CASH_EXPENSES",
                targetTab = 0,
                rows = expensesReport.personalDrawings.map { tx ->
                    DrillDownRow(
                        id = tx.syncId,
                        title = tx.description.ifBlank { "سحب شخصي للمدير" },
                        subtitle = "${tx.accountName} • ${tx.staffName}",
                        amountFormatted = ArabicFormatters.formatMoney(-tx.amountSigned, cur),
                        dateFormatted = ArabicFormatters.formatDateTime(tx.occurredAtMs),
                        tone = ReportTone.WARN,
                        targetSectionName = "CASH_EXPENSES",
                        targetTab = 0
                    )
                }
            ),
            "CASHBOX_LEDGER" to DrillDownPayload(
                key = "CASHBOX_LEDGER",
                title = "حركات الصندوق النقدي",
                explanation = "الرصيد الافتتاحي ${ArabicFormatters.formatMoney(cashboxStatement.openingBalanceBeforePeriod, cur)} + مقبوضات - مدفوعات",
                totalFormatted = ArabicFormatters.formatMoney(cashboxStatement.closingBalance, cur),
                targetSectionName = "CASH_EXPENSES",
                targetTab = 0,
                rows = cashboxStatement.ledgerRows.take(80).map { row ->
                    DrillDownRow(
                        id = row.tx.syncId,
                        title = "${ArabicFormatters.cashTxTypeLabel(row.tx.txType)} — ${row.tx.description}",
                        subtitle = "${row.tx.accountName} • الرصيد بعدها: ${ArabicFormatters.formatMoney(row.runningBalance, cur)}",
                        amountFormatted = ArabicFormatters.formatMoney(row.tx.amountSigned, cur),
                        dateFormatted = ArabicFormatters.formatDateTime(row.tx.occurredAtMs),
                        statusBadge = row.tx.staffName,
                        tone = if (row.tx.amountSigned >= 0) ReportTone.PROFIT else ReportTone.LOSS,
                        targetSectionName = "CASH_EXPENSES",
                        targetTab = 0
                    )
                }
            ),
            "INVENTORY_VALUATION" to DrillDownPayload(
                key = "INVENTORY_VALUATION",
                title = "أرصدة المخزون بالتكلفة المرجحة",
                explanation = "إجمالي قيمة المخزون الحالي مقوماً بالمتوسط المرجح المتحرك",
                totalFormatted = ArabicFormatters.formatMoney(inventoryReport.totalValuationAtCost, cur),
                targetSectionName = "INVENTORY",
                rows = inventoryReport.items.map { item ->
                    DrillDownRow(
                        id = "inv_${item.productId}",
                        title = item.name,
                        subtitle = "كمية: ${ArabicFormatters.formatNumber(item.currentQuantity)} ${item.baseUnit} × ${ArabicFormatters.formatMoney(item.weightedAverageCost, cur)}",
                        amountFormatted = ArabicFormatters.formatMoney(item.totalCostValue, cur),
                        dateFormatted = item.category,
                        statusBadge = if (item.isLowStock) "ناقص" else "متوفر",
                        tone = if (item.isLowStock) ReportTone.WARN else ReportTone.GOLD,
                        targetSectionName = "INVENTORY"
                    )
                }
            ),
            "DAMAGED_AND_BAD_DEBT" to DrillDownPayload(
                key = "DAMAGED_AND_BAD_DEBT",
                title = "خسائر البضاعة التالفة والديون المعدومة",
                explanation = "شطب التالف وشطب الديون المعدومة المعتمدة خلال الفترة",
                totalFormatted = ArabicFormatters.formatMoney(trueProfitReport.damagedStockLoss + trueProfitReport.badDebtLoss, cur),
                targetSectionName = "INVENTORY",
                rows = stockMovements.filter { it.movementType == MovementType.DAMAGED && it.occurredAtMs in period.startMs..period.endMs }.map { mv ->
                    DrillDownRow(
                        id = mv.syncId,
                        title = "تلف: ${mv.productName}",
                        subtitle = mv.reason,
                        amountFormatted = ArabicFormatters.formatMoney(abs(mv.quantityDelta * mv.unitCost), cur),
                        dateFormatted = ArabicFormatters.formatDateTime(mv.occurredAtMs),
                        tone = ReportTone.LOSS,
                        targetSectionName = "INVENTORY"
                    )
                } + auditLogs.filter { it.action == "شطب دين معدوم" && it.occurredAtMs in period.startMs..period.endMs }.map { a ->
                    DrillDownRow(
                        id = a.syncId,
                        title = a.action,
                        subtitle = a.details,
                        amountFormatted = a.staffName,
                        dateFormatted = ArabicFormatters.formatDateTime(a.occurredAtMs),
                        tone = ReportTone.LOSS,
                        targetSectionName = "PARTIES",
                        targetTab = 2
                    )
                }
            )
        )
    }

    fun buildMonthlyArchiveEntity(
        yearMonth: String,
        products: List<ProductEntity>,
        parties: List<PartyEntity>,
        invoices: List<InvoiceWithItems>,
        cashTransactions: List<CashTransactionEntity>,
        expenses: List<ExpenseEntity>,
        debtPayments: List<DebtPaymentEntity>,
        stockMovements: List<StockMovementEntity>,
        returns: List<ReturnEntity>,
        auditLogs: List<AuditLogEntity>,
        cashboxBalance: Double,
        isClosed: Boolean,
        isAutoArchived: Boolean,
        archivedByStaff: String,
        nowMs: Long = System.currentTimeMillis()
    ): MonthlyReportArchiveEntity {
        val (startMs, endMs) = monthBounds(yearMonth)
        val label = arabicMonthLabel(yearMonth)
        val filter = PeriodFilter(label, startMs, endMs)
        val sr = buildSalesDetailedReport(products, invoices, returns, stockMovements, debtPayments, filter)
        val pr = buildPurchasesDetailedReport(invoices, returns, debtPayments, filter)
        val tp = buildTrueProfitDetailedReport(sr, pr, expenses, cashTransactions, stockMovements, auditLogs, filter)
        val cap = buildCapitalPositionReport(products, parties, invoices, cashTransactions, expenses, stockMovements, returns, auditLogs, cashboxBalance)
        val expTotal = tp.operatingExpenses
        val drawings = tp.personalDrawingsExcludedFromPl

        // Cash balance strictly as of endMs
        val cashAtEndOfMonth = sumMoney(cashTransactions.filter { it.occurredAtMs <= endMs }.map { it.amountSigned })

        val payloadJson = JSONObject().apply {
            put("yearMonth", yearMonth)
            put("periodLabel", label)
            put("grossSales", sr.grossSalesExTaxAfterDiscounts)
            put("salesDiscounts", sr.totalDiscounts)
            put("salesReturns", sr.returnsTotal)
            put("netSales", sr.netSalesExTax)
            put("cogsNet", sr.netCogs)
            put("grossProfit", tp.grossProfit)
            put("operatingExpenses", expTotal)
            put("otherIncome", tp.otherIncome)
            put("damagedLoss", tp.damagedStockLoss)
            put("badDebtLoss", tp.badDebtLoss)
            put("netOperatingProfit", tp.netOperatingProfit)
            put("purchasesNet", pr.netPurchases)
            put("personalDrawings", drawings)
            put("endingCashBalance", cashAtEndOfMonth)
            put("inventoryValuationAtCost", cap.inventoryAtCost)
            put("receivablesTotal", cap.receivablesFromCustomers)
            put("payablesTotal", cap.payablesToSuppliers)
            put("netAssets", cap.netAssets)
            put("ownerEquity", cap.totalOwnerEquity)
            put("salesInvoiceCount", sr.invoiceCount)
            put("purchaseInvoiceCount", pr.invoiceCount)
        }.toString()

        val checksum = AccountingEngine.sha256Hex(payloadJson)

        return MonthlyReportArchiveEntity(
            yearMonth = yearMonth,
            periodLabel = label,
            periodStartMs = startMs,
            periodEndMs = endMs,
            grossSales = sr.grossSalesExTaxAfterDiscounts,
            salesDiscounts = sr.totalDiscounts,
            salesReturns = sr.returnsTotal,
            netSales = sr.netSalesExTax,
            cogsNet = sr.netCogs,
            grossProfit = tp.grossProfit,
            operatingExpenses = expTotal,
            netOperatingProfit = tp.netOperatingProfit,
            purchasesNet = pr.netPurchases,
            personalDrawings = drawings,
            endingCashBalance = cashAtEndOfMonth,
            inventoryValuationAtCost = cap.inventoryAtCost,
            receivablesTotal = cap.receivablesFromCustomers,
            payablesTotal = cap.payablesToSuppliers,
            netAssets = cap.netAssets,
            ownerEquity = cap.totalOwnerEquity,
            salesInvoiceCount = sr.invoiceCount,
            purchaseInvoiceCount = pr.invoiceCount,
            isAutoArchived = isAutoArchived,
            isClosed = isClosed,
            archivedByStaff = archivedByStaff,
            archivedAtMs = nowMs,
            snapshotChecksumSha256 = checksum,
            snapshotJson = payloadJson
        )
    }

    fun findCompletedMonthsNeedingArchive(
        activityTimestamps: List<Long>,
        existingArchives: List<MonthlyReportArchiveEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<String> {
        if (activityTimestamps.isEmpty()) return emptyList()
        val earliestMs = activityTimestamps.minOrNull() ?: return emptyList()
        val existingSet = existingArchives.map { it.yearMonth }.toSet()

        val currentMonthStart = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val cursor = Calendar.getInstance().apply {
            timeInMillis = earliestMs
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val toArchive = mutableListOf<String>()
        var guard = 0
        while (cursor.timeInMillis < currentMonthStart && guard < 120) {
            val ym = formatYearMonth(cursor.timeInMillis)
            if (ym !in existingSet) {
                toArchive.add(ym)
            }
            cursor.add(Calendar.MONTH, 1)
            guard++
        }
        return toArchive
    }

    fun compareArchives(
        newer: MonthlyReportArchiveEntity,
        older: MonthlyReportArchiveEntity
    ): MonthComparisonDiff {
        fun pct(curr: Double, prev: Double): Double =
            if (abs(prev) > 0.01) AccountingEngine.roundMoney(((curr - prev) / abs(prev)) * 100.0) else 0.0

        return MonthComparisonDiff(
            currentMonth = newer,
            previousMonth = older,
            netSalesDelta = AccountingEngine.roundMoney(newer.netSales - older.netSales),
            netSalesDeltaPct = pct(newer.netSales, older.netSales),
            netProfitDelta = AccountingEngine.roundMoney(newer.netOperatingProfit - older.netOperatingProfit),
            netProfitDeltaPct = pct(newer.netOperatingProfit, older.netOperatingProfit),
            expensesDelta = AccountingEngine.roundMoney(newer.operatingExpenses - older.operatingExpenses),
            cashDelta = AccountingEngine.roundMoney(newer.endingCashBalance - older.endingCashBalance),
            inventoryDelta = AccountingEngine.roundMoney(newer.inventoryValuationAtCost - older.inventoryValuationAtCost)
        )
    }
}
