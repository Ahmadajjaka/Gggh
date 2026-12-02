package com.example.data.repository

import com.example.data.local.CashAccountEntity
import com.example.data.local.CashTransactionEntity
import com.example.data.local.CashboxClosingEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.MonthlyReportArchiveEntity
import com.example.data.local.ReturnEntity
import com.example.data.local.StockCountEntity
import com.example.data.local.StockMovementEntity

enum class ReportPeriodPreset(val arabicLabel: String) {
    TODAY("اليوم"),
    SEVEN_DAYS("الأسبوع"),
    THIS_MONTH("هذا الشهر"),
    THIS_YEAR("السنة"),
    SPECIFIC_MONTH("شهر محدد"),
    ALL("الكل"),
    CUSTOM("فترة مخصصة")
}

enum class ReportModuleType(
    val numberBadge: String,
    val title: String,
    val subtitle: String,
    val requiresProfitPermission: Boolean = false
) {
    PERIOD_DASHBOARD("01", "التقارير الدورية", "يومي • شهري • سنوي ومقارنة الفترات"),
    SALES_REPORT("02", "تقرير المبيعات", "الإجمالي، الخصومات، المرتجعات، النقدي والآجل"),
    PURCHASES_REPORT("03", "تقرير المشتريات", "فواتير الشراء، الشحن، المرتجعات والموردين"),
    TRUE_PROFIT_REPORT("04", "الأرباح الحقيقية", "صافي المبيعات - COGS - المصاريف التشغيلية", requiresProfitPermission = true),
    EXPENSES_DRAWINGS_REPORT("05", "المصاريف والسحوبات", "المصاريف التشغيلية منفصلة عن سحوبات المدير"),
    CASHBOX_STATEMENT("06", "كشف حساب الصندوق", "الافتتاحي، المقبوضات، المدفوعات والرصيد التراكمي"),
    COMPREHENSIVE_INVENTORY("07", "الجرد الشامل", "الافتتاحي، التكلفة المرجحة، الوحدات وتسوية الجرد"),
    CAPITAL_FINANCIAL_POSITION("08", "رأس المال والمركز المالي", "معادلة الأصول والالتزامات وحقوق الملكية", requiresProfitPermission = true),
    LOCAL_FINANCIAL_ANALYTICS("09", "الرسوم والتحليل المالي", "رسوم بيانية تفاعلية محلية 100% دون إنترنت"),
    MONTHLY_ARCHIVES("10", "أرشيف التقارير الشهرية", "الأرشفة التلقائية واليدوية ومقارنة الأشهر")
}

enum class ReportTone {
    NEUTRAL,
    GOLD,
    PROFIT,
    LOSS,
    WARN
}

data class DrillDownRow(
    val id: String,
    val title: String,
    val subtitle: String,
    val amountFormatted: String,
    val dateFormatted: String,
    val statusBadge: String = "",
    val tone: ReportTone = ReportTone.NEUTRAL,
    val targetSectionName: String = "",
    val targetTab: Int = 0
)

data class DrillDownPayload(
    val key: String,
    val title: String,
    val explanation: String,
    val totalFormatted: String,
    val targetSectionName: String,
    val targetTab: Int = 0,
    val rows: List<DrillDownRow>
)

data class PeriodSnapshotRow(
    val label: String,
    val periodFilter: PeriodFilter,
    val grossSales: Double,
    val salesReturns: Double,
    val netSales: Double,
    val netPurchases: Double,
    val operatingExpenses: Double,
    val grossProfit: Double,
    val netOperatingProfit: Double,
    val cashCollected: Double,
    val creditSalesOutstanding: Double,
    val salesInvoiceCount: Int,
    val purchaseInvoiceCount: Int
)

data class PeriodDashboardReport(
    val activePeriod: PeriodSnapshotRow,
    val todaySnapshot: PeriodSnapshotRow,
    val weekSnapshot: PeriodSnapshotRow,
    val monthSnapshot: PeriodSnapshotRow,
    val yearSnapshot: PeriodSnapshotRow,
    val allTimeSnapshot: PeriodSnapshotRow,
    val salesGrowthVsPreviousPct: Double,
    val profitGrowthVsPreviousPct: Double,
    val collectionRatioPct: Double
)

data class SalesCategoryBreakdown(
    val category: String,
    val quantitySold: Double,
    val grossSales: Double,
    val returnedSales: Double,
    val netSales: Double,
    val netCost: Double,
    val grossProfit: Double
)

data class SalesProductRow(
    val productId: Long,
    val productName: String,
    val category: String,
    val baseUnit: String,
    val soldBaseQty: Double,
    val returnedBaseQty: Double,
    val netBaseQty: Double,
    val grossRevenue: Double,
    val netRevenue: Double,
    val netCost: Double,
    val grossProfit: Double,
    val marginPercent: Double
)

data class SalesDetailedReport(
    val invoiceCount: Int = 0,
    val returnCount: Int = 0,
    val grossSalesSubtotal: Double = 0.0,
    val lineDiscountsTotal: Double = 0.0,
    val invoiceDiscountsTotal: Double = 0.0,
    val totalDiscounts: Double = 0.0,
    val taxCollected: Double = 0.0,
    val grossSalesExTaxAfterDiscounts: Double = 0.0,
    val grossSalesWithTax: Double = 0.0,
    val returnsTotal: Double = 0.0,
    val netSalesExTax: Double = 0.0,
    val grossCogs: Double = 0.0,
    val returnedCogs: Double = 0.0,
    val netCogs: Double = 0.0,
    val grossProfit: Double = 0.0,
    val cashReceivedAtSale: Double = 0.0,
    val creditSalesOutstanding: Double = 0.0,
    val debtCollectedInPeriod: Double = 0.0,
    val cashInvoiceCount: Int = 0,
    val creditInvoiceCount: Int = 0,
    val partialInvoiceCount: Int = 0,
    val categoryBreakdown: List<SalesCategoryBreakdown> = emptyList(),
    val productRows: List<SalesProductRow> = emptyList(),
    val invoices: List<InvoiceWithItems> = emptyList(),
    val returns: List<ReturnEntity> = emptyList()
)

data class PurchasesDetailedReport(
    val invoiceCount: Int = 0,
    val returnCount: Int = 0,
    val grossSubtotal: Double = 0.0,
    val discountsTotal: Double = 0.0,
    val extraCostsTotal: Double = 0.0,
    val grossPurchasesWithExtras: Double = 0.0,
    val returnsTotal: Double = 0.0,
    val netPurchases: Double = 0.0,
    val paidAtPurchase: Double = 0.0,
    val payableRemaining: Double = 0.0,
    val supplierDebtPaidInPeriod: Double = 0.0,
    val invoices: List<InvoiceWithItems> = emptyList(),
    val returns: List<ReturnEntity> = emptyList()
)

data class CategoryTrueProfitRow(
    val category: String,
    val netSales: Double,
    val netCogs: Double,
    val grossProfit: Double,
    val marginPercent: Double
)

data class TrueProfitDetailedReport(
    val grossSalesBeforeReturns: Double = 0.0,
    val totalDiscounts: Double = 0.0,
    val taxExcludedFromRevenue: Double = 0.0,
    val salesReturns: Double = 0.0,
    val netSales: Double = 0.0,
    val grossCogs: Double = 0.0,
    val returnedCogs: Double = 0.0,
    val netCogs: Double = 0.0,
    val grossProfit: Double = 0.0,
    val otherIncome: Double = 0.0,
    val operatingExpenses: Double = 0.0,
    val damagedStockLoss: Double = 0.0,
    val badDebtLoss: Double = 0.0,
    val totalOperatingDeductions: Double = 0.0,
    val netOperatingProfit: Double = 0.0,
    val cashVarianceNet: Double = 0.0,
    val inventoryAdjustmentsNet: Double = 0.0,
    val finalNetResult: Double = 0.0,
    val grossMarginPercent: Double = 0.0,
    val netMarginPercent: Double = 0.0,
    val personalDrawingsExcludedFromPl: Double = 0.0,
    val purchasesExcludedFromPl: Double = 0.0,
    val productProfits: List<SalesProductRow> = emptyList(),
    val categoryProfits: List<CategoryTrueProfitRow> = emptyList()
)

data class ExpenseCategoryBreakdown(
    val category: String,
    val totalAmount: Double,
    val count: Int,
    val sharePercent: Double
)

data class ExpensesAndDrawingsReport(
    val totalOperatingExpenses: Double = 0.0,
    val cashExpenses: Double = 0.0,
    val unpaidExpenses: Double = 0.0,
    val expenseCount: Int = 0,
    val expensesByCategory: List<ExpenseCategoryBreakdown> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val totalPersonalDrawings: Double = 0.0,
    val drawingsCount: Int = 0,
    val personalDrawings: List<CashTransactionEntity> = emptyList(),
    val totalOtherOutflows: Double = 0.0,
    val totalPurchasesExcluded: Double = 0.0
)

data class CashboxLedgerEntryRow(
    val tx: CashTransactionEntity,
    val runningBalance: Double
)

data class CashboxStatementReport(
    val selectedAccountId: Long? = null,
    val selectedAccountName: String = "جميع الحسابات النقدية",
    val accounts: List<CashAccountEntity> = emptyList(),
    val openingBalanceBeforePeriod: Double = 0.0,
    val periodInflows: Double = 0.0,
    val periodOutflows: Double = 0.0,
    val netPeriodChange: Double = 0.0,
    val closingBalance: Double = 0.0,
    val globalSystemCashBalance: Double = 0.0,
    val isReconciled: Boolean = true,
    val cashSalesReceipts: Double = 0.0,
    val debtCollectionsIn: Double = 0.0,
    val capitalInjectedIn: Double = 0.0,
    val otherIncomeIn: Double = 0.0,
    val purchasePaymentsOut: Double = 0.0,
    val supplierPaymentsOut: Double = 0.0,
    val operatingExpenseCashOut: Double = 0.0,
    val personalDrawingsOut: Double = 0.0,
    val saleRefundsOut: Double = 0.0,
    val latestClosing: CashboxClosingEntity? = null,
    val ledgerRows: List<CashboxLedgerEntryRow> = emptyList()
)

data class UnitStockEquivalent(
    val unitName: String,
    val conversionToBase: Double,
    val qtyInUnit: Double,
    val unitRetailPrice: Double,
    val unitWholesalePrice: Double
)

data class InventoryItemValuationRow(
    val productId: Long,
    val name: String,
    val category: String,
    val sku: String,
    val barcode: String,
    val baseUnit: String,
    val openingQuantity: Double,
    val openingUnitCost: Double,
    val currentQuantity: Double,
    val weightedAverageCost: Double,
    val lastPurchaseCost: Double,
    val sellingPrice: Double,
    val wholesalePrice: Double,
    val totalCostValue: Double,
    val totalRetailValue: Double,
    val potentialGrossProfit: Double,
    val minStockLevel: Double,
    val isLowStock: Boolean,
    val isStale: Boolean,
    val unitEquivalents: List<UnitStockEquivalent>
)

data class ComprehensiveInventoryReport(
    val activeProductCount: Int = 0,
    val totalUnitsInStock: Double = 0.0,
    val openingInventoryCostValue: Double = 0.0,
    val totalValuationAtCost: Double = 0.0,
    val totalValuationAtRetail: Double = 0.0,
    val totalPotentialProfit: Double = 0.0,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0,
    val staleCount: Int = 0,
    val pendingStockCountSessions: Int = 0,
    val approvedStockCountSessions: Int = 0,
    val pendingVarianceNetValue: Double = 0.0,
    val approvedVarianceNetValue: Double = 0.0,
    val damagedWriteOffValueInPeriod: Double = 0.0,
    val items: List<InventoryItemValuationRow> = emptyList(),
    val stockCounts: List<StockCountEntity> = emptyList(),
    val recentMovements: List<StockMovementEntity> = emptyList()
)

data class CapitalPositionReport(
    val cashAndBanks: Double = 0.0,
    val inventoryAtCost: Double = 0.0,
    val receivablesFromCustomers: Double = 0.0,
    val totalAssets: Double = 0.0,
    val payablesToSuppliers: Double = 0.0,
    val taxPayable: Double = 0.0,
    val unpaidExpensesPayable: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val netAssets: Double = 0.0,
    val paidInCapital: Double = 0.0,
    val cumulativeOperatingProfit: Double = 0.0,
    val cumulativeInventoryAdjustments: Double = 0.0,
    val cumulativeCashVariances: Double = 0.0,
    val cumulativeRetainedEarnings: Double = 0.0,
    val personalDrawings: Double = 0.0,
    val totalOwnerEquity: Double = 0.0,
    val reconciliationDiff: Double = 0.0,
    val isBalanced: Boolean = true,
    val customersWithDebtCount: Int = 0,
    val suppliersWithDebtCount: Int = 0
)

data class TimeSeriesFinancialPoint(
    val label: String,
    val detailLabel: String,
    val netSales: Double,
    val netPurchases: Double,
    val operatingExpenses: Double,
    val netProfit: Double
)

data class CategoryShareSlice(
    val label: String,
    val amount: Double,
    val sharePercent: Double
)

data class OfflineFinancialAnalytics(
    val periodLabel: String = "",
    val timeSeries: List<TimeSeriesFinancialPoint> = emptyList(),
    val salesByCategory: List<CategoryShareSlice> = emptyList(),
    val expensesByCategory: List<CategoryShareSlice> = emptyList(),
    val paymentMix: List<CategoryShareSlice> = emptyList(),
    val totalNetSales: Double = 0.0,
    val totalNetPurchases: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val totalNetProfit: Double = 0.0
)

data class MonthComparisonDiff(
    val currentMonth: MonthlyReportArchiveEntity,
    val previousMonth: MonthlyReportArchiveEntity,
    val netSalesDelta: Double,
    val netSalesDeltaPct: Double,
    val netProfitDelta: Double,
    val netProfitDeltaPct: Double,
    val expensesDelta: Double,
    val cashDelta: Double,
    val inventoryDelta: Double
)

data class ComprehensiveReportsBundle(
    val generatedAtMs: Long = System.currentTimeMillis(),
    val periodFilter: PeriodFilter = PeriodFilter("هذا الشهر", 0L, Long.MAX_VALUE),
    val periodDashboard: PeriodDashboardReport,
    val salesReport: SalesDetailedReport,
    val purchasesReport: PurchasesDetailedReport,
    val trueProfitReport: TrueProfitDetailedReport,
    val expensesDrawingsReport: ExpensesAndDrawingsReport,
    val cashboxStatement: CashboxStatementReport,
    val inventoryReport: ComprehensiveInventoryReport,
    val capitalPosition: CapitalPositionReport,
    val offlineAnalytics: OfflineFinancialAnalytics,
    val archives: List<MonthlyReportArchiveEntity>,
    val drillDowns: Map<String, DrillDownPayload>
)
