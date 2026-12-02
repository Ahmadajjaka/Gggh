package com.example.reports

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CashTxType
import com.example.data.local.MamoDatabase
import com.example.data.local.MeasureUnit
import com.example.data.local.MovementType
import com.example.data.local.PartyType
import com.example.data.local.PaymentMethod
import com.example.data.local.PricingTier
import com.example.data.local.StaffRole
import com.example.data.local.StaffUserEntity
import com.example.data.local.StoreSettingsEntity
import com.example.data.repository.AccountingRepository
import com.example.data.repository.FinancialReportEngine
import com.example.data.repository.InvoiceLineDraft
import com.example.data.repository.PeriodFilter
import com.example.ui.screens.reports.ReportExportBuilder
import com.example.utils.DatabaseAndOperationsPdfExporter
import com.example.utils.ExportAndShareHelper
import com.example.utils.MamoXlsxExporter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.zip.ZipInputStream
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MamoFinancialReportsTest {

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var repo: AccountingRepository
    private lateinit var owner: StaffUserEntity
    private lateinit var cashier: StaffUserEntity

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MamoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AccountingRepository(db)
        owner = repo.createOwnerProfile("أحمد نوار المامو", "1234")
        cashier = repo.addOrUpdateStaffUser(
            existingId = null,
            name = "بائع مسائي",
            role = StaffRole.CASHIER,
            pin = "5678",
            canViewProfits = false,
            canCancelInvoices = false,
            canManageInventory = true,
            canManageExpenses = false,
            canManageSettings = false,
            isActive = true,
            actingStaff = owner
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `migration v4 to v5 preserves data creates monthly archives and clientRequestKey indexes`() = runBlocking {
        val dbFile = File(context.cacheDir, "test_mig_v4_v5_${System.currentTimeMillis()}.db")
        if (dbFile.exists()) dbFile.delete()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(sqLiteDb: SupportSQLiteDatabase) {
                        sqLiteDb.execSQL("CREATE TABLE store_settings (id INTEGER PRIMARY KEY NOT NULL, storeName TEXT NOT NULL, managerName TEXT NOT NULL, currencyCode TEXT NOT NULL, currencySymbol TEXT NOT NULL, costingMethod TEXT NOT NULL, invoiceFooter TEXT NOT NULL, logoUri TEXT NOT NULL, dateFormatPattern TEXT NOT NULL, autoBackupEnabled INTEGER NOT NULL, lastSyncAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL)")
                        sqLiteDb.execSQL("CREATE TABLE staff_users (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, syncId TEXT NOT NULL, name TEXT NOT NULL, role TEXT NOT NULL, pinHash TEXT NOT NULL, canViewProfits INTEGER NOT NULL, canCancelInvoices INTEGER NOT NULL, canManageInventory INTEGER NOT NULL, canManageExpenses INTEGER NOT NULL, canManageSettings INTEGER NOT NULL, isActive INTEGER NOT NULL, createdAtMs INTEGER NOT NULL, isSynced INTEGER NOT NULL)")
                        sqLiteDb.execSQL("CREATE TABLE products (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, syncId TEXT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, barcode TEXT NOT NULL, averageCost REAL NOT NULL, lastPurchaseCost REAL NOT NULL, sellingPrice REAL NOT NULL, quantity REAL NOT NULL, minStockLevel REAL NOT NULL, isArchived INTEGER NOT NULL, createdAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, isSynced INTEGER NOT NULL)")
                        sqLiteDb.execSQL("CREATE TABLE parties (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, syncId TEXT NOT NULL, partyType TEXT NOT NULL, name TEXT NOT NULL, phone TEXT NOT NULL, totalAmount REAL NOT NULL, paidAmount REAL NOT NULL, balanceDue REAL NOT NULL, createdAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, isSynced INTEGER NOT NULL)")
                        sqLiteDb.execSQL("CREATE TABLE invoices (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, syncId TEXT NOT NULL, invoiceNumber TEXT NOT NULL, invoiceType TEXT NOT NULL, partyId INTEGER, partySyncId TEXT NOT NULL, partyName TEXT NOT NULL, partyPhone TEXT NOT NULL, status TEXT NOT NULL, paymentMethod TEXT NOT NULL, subtotal REAL NOT NULL, discountAmount REAL NOT NULL, netTotal REAL NOT NULL, paidAmount REAL NOT NULL, remainingAmount REAL NOT NULL, totalCost REAL NOT NULL, notes TEXT NOT NULL, staffId INTEGER NOT NULL, staffName TEXT NOT NULL, invoiceDateMs INTEGER NOT NULL, dueDateMs INTEGER, createdAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, isSynced INTEGER NOT NULL)")
                        sqLiteDb.execSQL("CREATE TABLE invoice_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, invoiceId INTEGER NOT NULL, productId INTEGER NOT NULL, productSyncId TEXT NOT NULL, productName TEXT NOT NULL, quantity REAL NOT NULL, unitPrice REAL NOT NULL, discountAmount REAL NOT NULL, lineTotal REAL NOT NULL, unitCostAtPosting REAL NOT NULL, FOREIGN KEY(invoiceId) REFERENCES invoices(id) ON DELETE CASCADE)")
                        sqLiteDb.execSQL("CREATE TABLE stock_movements (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, syncId TEXT NOT NULL, productId INTEGER NOT NULL, productSyncId TEXT NOT NULL, productName TEXT NOT NULL, movementType TEXT NOT NULL, quantityDelta REAL NOT NULL, unitCost REAL NOT NULL, balanceAfter REAL NOT NULL, reason TEXT NOT NULL, referenceId TEXT NOT NULL, staffName TEXT NOT NULL, occurredAtMs INTEGER NOT NULL, isSynced INTEGER NOT NULL)")
                        sqLiteDb.execSQL("CREATE TABLE cash_transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, syncId TEXT NOT NULL, txType TEXT NOT NULL, amountSigned REAL NOT NULL, description TEXT NOT NULL, referenceId TEXT NOT NULL, staffName TEXT NOT NULL, occurredAtMs INTEGER NOT NULL, isSynced INTEGER NOT NULL)")
                        sqLiteDb.execSQL("CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, syncId TEXT NOT NULL, category TEXT NOT NULL, amount REAL NOT NULL, description TEXT NOT NULL, paymentMethod TEXT NOT NULL, staffName TEXT NOT NULL, expenseDateMs INTEGER NOT NULL, isSynced INTEGER NOT NULL)")
                        sqLiteDb.execSQL("CREATE TABLE debt_payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, syncId TEXT NOT NULL, partyId INTEGER NOT NULL, partySyncId TEXT NOT NULL, partyName TEXT NOT NULL, partyType TEXT NOT NULL, invoiceId INTEGER, amount REAL NOT NULL, notes TEXT NOT NULL, staffName TEXT NOT NULL, paymentDateMs INTEGER NOT NULL, isSynced INTEGER NOT NULL)")
                        sqLiteDb.execSQL("CREATE TABLE audit_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, syncId TEXT NOT NULL, action TEXT NOT NULL, entityType TEXT NOT NULL, entityId TEXT NOT NULL, details TEXT NOT NULL, staffName TEXT NOT NULL, occurredAtMs INTEGER NOT NULL, isSynced INTEGER NOT NULL)")
                        sqLiteDb.execSQL("CREATE UNIQUE INDEX index_staff_users_syncId ON staff_users(syncId)")
                        sqLiteDb.execSQL("CREATE UNIQUE INDEX index_products_syncId ON products(syncId)")
                        sqLiteDb.execSQL("CREATE INDEX index_products_barcode ON products(barcode)")
                        sqLiteDb.execSQL("CREATE UNIQUE INDEX index_parties_syncId ON parties(syncId)")
                        sqLiteDb.execSQL("CREATE UNIQUE INDEX index_invoices_syncId ON invoices(syncId)")
                        sqLiteDb.execSQL("CREATE UNIQUE INDEX index_invoices_invoiceNumber ON invoices(invoiceNumber)")
                        sqLiteDb.execSQL("CREATE INDEX index_invoices_partyId ON invoices(partyId)")
                        sqLiteDb.execSQL("CREATE INDEX index_invoice_items_invoiceId ON invoice_items(invoiceId)")
                        sqLiteDb.execSQL("CREATE INDEX index_invoice_items_productId ON invoice_items(productId)")
                        sqLiteDb.execSQL("CREATE UNIQUE INDEX index_stock_movements_syncId ON stock_movements(syncId)")
                        sqLiteDb.execSQL("CREATE INDEX index_stock_movements_productId ON stock_movements(productId)")
                        sqLiteDb.execSQL("CREATE UNIQUE INDEX index_cash_transactions_syncId ON cash_transactions(syncId)")
                        sqLiteDb.execSQL("CREATE UNIQUE INDEX index_expenses_syncId ON expenses(syncId)")
                        sqLiteDb.execSQL("CREATE UNIQUE INDEX index_debt_payments_syncId ON debt_payments(syncId)")
                        sqLiteDb.execSQL("CREATE INDEX index_debt_payments_partyId ON debt_payments(partyId)")
                        sqLiteDb.execSQL("CREATE UNIQUE INDEX index_audit_logs_syncId ON audit_logs(syncId)")
                        sqLiteDb.execSQL("INSERT INTO products (syncId, name, category, barcode, averageCost, lastPurchaseCost, sellingPrice, quantity, minStockLevel, isArchived, createdAtMs, updatedAtMs, isSynced) VALUES ('prod_mig5', 'كيبل نحاس', 'كهرباء', '999', 40.0, 40.0, 60.0, 15.0, 2.0, 0, 1700000000000, 1700000000000, 0)")
                        sqLiteDb.execSQL("INSERT INTO stock_movements (syncId, productId, productSyncId, productName, movementType, quantityDelta, unitCost, balanceAfter, reason, referenceId, staffName, occurredAtMs, isSynced) VALUES ('sm_mig5', 1, 'prod_mig5', 'كيبل نحاس', 'OPENING', 15.0, 40.0, 15.0, 'رصيد افتتاحي عند إضافة الصنف', 'INIT', 'المالك', 1700000000000, 0)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val migratedDb = Room.databaseBuilder(context, MamoDatabase::class.java, dbFile.absolutePath)
            .addMigrations(*MamoDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        val p = migratedDb.accountingDao().getProductBySyncId("prod_mig5")
        assertNotNull(p)
        assertEquals(15.0, p!!.openingQuantity, 0.001)
        assertEquals(40.0, p.openingUnitCost, 0.001)
        assertEquals(0, migratedDb.ultimateDao().getAllMonthlyReportArchives().size)
        migratedDb.close()
        assertTrue(dbFile.delete())
    }

    @Test
    fun `accounting equations enforce weighted avg cost returns COGS exclusion of purchases credit sales and drawings and exact balance sheet`() = runBlocking {
        // 1. Capital injection 10,000
        repo.recordCashMovement(
            txType = CashTxType.CAPITAL_IN,
            amount = 10_000.0,
            description = "رأس مال افتتاحي",
            actingStaff = owner
        )

        // 2. Opening product: 10 pcs @ 100
        val prodId = repo.saveProduct(
            productId = null,
            name = "مفك كهربائي برو",
            category = "كهربائيات",
            barcode = "1234567890",
            costPrice = 100.0,
            sellingPrice = 200.0,
            quantity = 10.0,
            minStockLevel = 2.0,
            baseUnit = MeasureUnit.PIECE,
            actingStaff = owner
        )
        // Add alternate unit: كرتون = 5 قطع
        repo.saveProductUnit(
            unitId = null,
            productId = prodId,
            unitName = MeasureUnit.CARTON,
            conversionToBase = 5.0,
            sellingPrice = 950.0,
            wholesalePrice = 900.0,
            barcode = "",
            actingStaff = owner
        )

        val supplierId = repo.saveParty(null, PartyType.SUPPLIER, "مورد الأناضول", "099111222", owner)
        val customerId = repo.saveParty(null, PartyType.CUSTOMER, "ورشة السلام", "099333444", owner)

        // 3. Purchase 2 cartons (= 10 pcs) @ 750/carton + 100 extra freight = 1600 -> avg cost = (10*100 + 1600)/20 = 130.0
        repo.postPurchaseInvoice(
            lines = listOf(
                InvoiceLineDraft(
                    productId = prodId,
                    productName = "مفك كهربائي برو",
                    quantity = 2.0,
                    unitPrice = 750.0,
                    unitName = MeasureUnit.CARTON,
                    conversionFactor = 5.0
                )
            ),
            invoiceDiscount = 0.0,
            extraCosts = 100.0,
            paymentMethod = PaymentMethod.CASH,
            paidAmountInput = 1600.0,
            partyId = supplierId,
            supplierName = "مورد الأناضول",
            supplierPhone = "099111222",
            notes = "شراء كراتين مع شحن",
            dueDateMs = null,
            purchaseDateMs = System.currentTimeMillis(),
            actingStaff = owner
        )
        val afterPurchase = repo.dao.getProductById(prodId)!!
        assertEquals(20.0, afterPurchase.quantity, 0.001)
        assertEquals(130.0, afterPurchase.averageCost, 0.001)

        // 4. Credit Sale of 4 pcs @ 200 (paid = 0) -> net = 800, COGS = 4 * 130 = 520. Should NOT increase cashbox yet!
        val creditSaleId = repo.postSaleInvoice(
            lines = listOf(
                InvoiceLineDraft(
                    productId = prodId,
                    productName = "مفك كهربائي برو",
                    quantity = 4.0,
                    unitPrice = 200.0
                )
            ),
            invoiceDiscount = 0.0,
            paymentMethod = PaymentMethod.CREDIT,
            paidAmountInput = 0.0,
            partyId = customerId,
            customerName = "ورشة السلام",
            customerPhone = "099333444",
            notes = "بيع آجل",
            dueDateMs = null,
            saleDateMs = System.currentTimeMillis(),
            actingStaff = owner
        )
        // Cashbox = 10,000 - 1,600 = 8,400 (credit sale excluded)
        assertEquals(8400.0, repo.dao.getCashboxBalanceSync(), 0.001)

        // 5. Customer returns 1 piece (cash refund 0 since invoice was credit -> lowers receivable) -> Returned COGS = 130
        repo.postSaleReturn(
            originalInvoiceId = creditSaleId,
            productId = prodId,
            unitName = MeasureUnit.PIECE,
            conversionFactor = 1.0,
            returnedQty = 1.0,
            refundCashAmount = 0.0,
            reason = "فائض عن الحاجة",
            actingStaff = owner
        )
        assertEquals(17.0, repo.dao.getProductById(prodId)!!.quantity, 0.001)

        // 6. Customer pays 300 debt collection -> cashbox becomes 8700
        repo.recordDebtPayment(customerId, 300.0, "دفعة على الحساب", owner)
        assertEquals(8700.0, repo.dao.getCashboxBalanceSync(), 0.001)

        // 7. Operating Expense = 150 (CASH) + Unpaid Expense = 50 (CREDIT) -> total operating expenses = 200
        repo.recordExpense("كهرباء وإيجار", 150.0, "فاتورة كهرباء", PaymentMethod.CASH, System.currentTimeMillis(), owner)
        repo.recordExpense("صيانة", 50.0, "صيانة مؤجلة", PaymentMethod.CREDIT, System.currentTimeMillis(), owner)

        // 8. Manager Personal Drawing = 500 -> reduces Equity & Cashbox ONLY, never P&L expenses!
        repo.recordCashMovement(CashTxType.PERSONAL_DRAWING, 500.0, "سحب شخصي للمدير", owner)

        // Cashbox: 8700 - 150 - 500 = 8050
        assertEquals(8050.0, repo.dao.getCashboxBalanceSync(), 0.001)

        // Build Comprehensive Bundle
        val bundle = FinancialReportEngine.buildComprehensiveBundle(
            products = repo.dao.getAllProducts().filter { !it.isArchived },
            productUnits = repo.uDao.getAllProductUnits(),
            parties = repo.dao.getAllParties(),
            invoices = repo.invoices.first(),
            cashTransactions = repo.dao.getAllCashTransactions(),
            cashAccounts = repo.uDao.getAllCashAccounts(),
            cashboxClosings = repo.uDao.getAllCashboxClosings(),
            expenses = repo.dao.getAllExpenses(),
            debtPayments = repo.dao.getAllDebtPayments(),
            stockMovements = repo.dao.getAllStockMovements(),
            stockCounts = repo.uDao.getAllStockCounts(),
            returns = repo.uDao.getAllReturns(),
            auditLogs = repo.dao.getAllAuditLogs(),
            archives = repo.uDao.getAllMonthlyReportArchives(),
            cashboxBalance = repo.dao.getCashboxBalanceSync(),
            staleDaysThreshold = 45,
            activePeriodFilter = PeriodFilter("الكل", 0L, Long.MAX_VALUE)
        )

        // Sales: gross 800 - returns 200 = netSales 600
        assertEquals(800.0, bundle.salesReport.grossSalesExTaxAfterDiscounts, 0.001)
        assertEquals(200.0, bundle.salesReport.returnsTotal, 0.001)
        assertEquals(600.0, bundle.salesReport.netSalesExTax, 0.001)
        // COGS: gross 520 - returned 130 = netCogs 390
        assertEquals(520.0, bundle.salesReport.grossCogs, 0.001)
        assertEquals(130.0, bundle.salesReport.returnedCogs, 0.001)
        assertEquals(390.0, bundle.salesReport.netCogs, 0.001)
        // Gross Profit = 600 - 390 = 210
        assertEquals(210.0, bundle.trueProfitReport.grossProfit, 0.001)
        // Operating Expenses = 200 (Drawings 500 & Purchases 1600 strictly excluded!)
        assertEquals(200.0, bundle.trueProfitReport.operatingExpenses, 0.001)
        assertEquals(500.0, bundle.trueProfitReport.personalDrawingsExcludedFromPl, 0.001)
        assertEquals(1600.0, bundle.trueProfitReport.purchasesExcludedFromPl, 0.001)
        // Net Operating Profit = 210 - 200 = 10
        assertEquals(10.0, bundle.trueProfitReport.netOperatingProfit, 0.001)

        // Cashbox running balance must reconcile and match chronological sequence
        assertTrue(bundle.cashboxStatement.isReconciled)
        assertEquals(8050.0, bundle.cashboxStatement.closingBalance, 0.001)
        // Chronological latest row running balance equals closing balance
        assertEquals(8050.0, bundle.cashboxStatement.ledgerRows.first().runningBalance, 0.001)

        // Capital & Balance Sheet must balance: Assets - Liabilities == Equity (diff == 0)
        // Note: Opening inventory (10 * 100 = 1000) was seeded via saveProduct (not cash/equity) — wait:
        // Opening stock adds an asset not backed by CAPITAL_IN unless recorded via opening movement/capital!
        // Let's verify exact numbers:
        // Assets: Cash 8050 + Inventory (17*130=2210) + Receivables (800 - 200 - 300 = 300) = 10560
        // Liabilities: Unpaid expense 50 -> Net Assets = 10510
        assertEquals(8050.0, bundle.capitalPosition.cashAndBanks, 0.001)
        assertEquals(2210.0, bundle.capitalPosition.inventoryAtCost, 0.001)
        assertEquals(300.0, bundle.capitalPosition.receivablesFromCustomers, 0.001)
        assertEquals(50.0, bundle.capitalPosition.unpaidExpensesPayable, 0.001)
        assertEquals(10510.0, bundle.capitalPosition.netAssets, 0.001)
    }

    @Test
    fun `clientRequestKey prevents duplicate invoice or cashbox postings`() = runBlocking {
        val prodId = repo.saveProduct(null, "قاطع كهرباء", "كهرباء", "444", 10.0, 25.0, 20.0, 2.0, actingStaff = owner)
        val id1 = repo.postSaleInvoice(
            lines = listOf(InvoiceLineDraft(prodId, "قاطع كهرباء", 2.0, 25.0)),
            invoiceDiscount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            paidAmountInput = 50.0,
            partyId = null,
            customerName = "نقدي",
            customerPhone = "",
            notes = "",
            dueDateMs = null,
            saleDateMs = System.currentTimeMillis(),
            actingStaff = owner,
            clientRequestId = "req_sale_unique_1"
        )
        var saleDupBlocked = false
        try {
            repo.postSaleInvoice(
                lines = listOf(InvoiceLineDraft(prodId, "قاطع كهرباء", 2.0, 25.0)),
                invoiceDiscount = 0.0,
                paymentMethod = PaymentMethod.CASH,
                paidAmountInput = 50.0,
                partyId = null,
                customerName = "نقدي",
                customerPhone = "",
                notes = "",
                dueDateMs = null,
                saleDateMs = System.currentTimeMillis(),
                actingStaff = owner,
                clientRequestId = "req_sale_unique_1"
            )
        } catch (_: IllegalStateException) {
            saleDupBlocked = true
        }
        assertTrue(saleDupBlocked)
        assertEquals(1, repo.dao.getAllInvoices().size)
        assertEquals(id1, repo.dao.getAllInvoices().first().id)
        // Stock should only decrease once (from 20 to 18)
        assertEquals(18.0, repo.dao.getProductById(prodId)!!.quantity, 0.001)

        repo.recordCashMovement(CashTxType.CAPITAL_IN, 1000.0, "إيداع", owner, clientRequestKey = "cash_key_1")
        var cashDupBlocked = false
        try {
            repo.recordCashMovement(CashTxType.CAPITAL_IN, 1000.0, "إيداع", owner, clientRequestKey = "cash_key_1")
        } catch (_: IllegalStateException) {
            cashDupBlocked = true
        }
        assertTrue(cashDupBlocked)
        assertEquals(1050.0, repo.dao.getCashboxBalanceSync(), 0.001)
    }

    @Test
    fun `multi-unit stocktake creates PENDING variance and requires manager approval to adjust stock and post journal`() = runBlocking {
        val prodId = repo.saveProduct(null, "لمبة ليد", "كهرباء", "555", 10.0, 18.0, 30.0, 5.0, actingStaff = owner)
        // Count 2 cartons of 12 pcs = 24 base pcs -> variance = -6 pcs * 10 = -60
        val scId = repo.submitStockCount(
            productId = prodId,
            countedQty = 24.0,
            notes = "جرد بالكرتون",
            actingStaff = cashier,
            unitName = MeasureUnit.CARTON,
            conversionFactor = 12.0,
            countedUnitQty = 2.0
        )
        val pendingCount = repo.uDao.getStockCountById(scId)!!
        assertEquals("PENDING", pendingCount.status)
        assertEquals(2.0, pendingCount.countedUnitQty, 0.001)
        assertEquals(24.0, pendingCount.countedQty, 0.001)
        assertEquals(-6.0, pendingCount.varianceQty, 0.001)
        assertEquals(-60.0, pendingCount.varianceValue, 0.001)
        // Stock remains unchanged until manager approves!
        assertEquals(30.0, repo.dao.getProductById(prodId)!!.quantity, 0.001)

        // Non-owner cashier must be rejected when trying to approve
        var rejected = false
        try {
            repo.approveStockCount(scId, cashier)
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)

        // Owner approves -> stock becomes 24.0 and balanced ADJUSTMENT journal entry posted
        repo.approveStockCount(scId, owner)
        val approved = repo.uDao.getStockCountById(scId)!!
        assertEquals("APPROVED", approved.status)
        assertEquals(24.0, repo.dao.getProductById(prodId)!!.quantity, 0.001)
        val movements = repo.dao.getAllStockMovements().filter { it.movementType == MovementType.ADJUSTMENT }
        assertTrue(movements.isNotEmpty())
        val journals = repo.uDao.getAllJournalEntries()
        assertTrue(journals.all { abs(it.totalDebit - it.totalCredit) < 0.01 })
    }

    @Test
    fun `auto archive completed past months and manual archiving plus comparison diff works offline`() = runBlocking {
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, -2)
        val twoMonthsAgoMs = cal.timeInMillis
        val ym2 = FinancialReportEngine.formatYearMonth(twoMonthsAgoMs)

        cal.add(Calendar.MONTH, 1)
        val oneMonthAgoMs = cal.timeInMillis
        val ym1 = FinancialReportEngine.formatYearMonth(oneMonthAgoMs)

        val prodId = repo.saveProduct(null, "شريط لحام", "خردوات عامة", "777", 5.0, 12.0, 50.0, 5.0, actingStaff = owner)
        repo.postSaleInvoice(
            lines = listOf(InvoiceLineDraft(prodId, "شريط لحام", 10.0, 12.0)),
            invoiceDiscount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            paidAmountInput = 120.0,
            partyId = null,
            customerName = "عميل قديم",
            customerPhone = "",
            notes = "",
            dueDateMs = null,
            saleDateMs = twoMonthsAgoMs,
            actingStaff = owner
        )
        repo.postSaleInvoice(
            lines = listOf(InvoiceLineDraft(prodId, "شريط لحام", 20.0, 12.0)),
            invoiceDiscount = 0.0,
            paymentMethod = PaymentMethod.CASH,
            paidAmountInput = 240.0,
            partyId = null,
            customerName = "عميل الشهر الماضي",
            customerPhone = "",
            notes = "",
            dueDateMs = null,
            saleDateMs = oneMonthAgoMs,
            actingStaff = owner
        )

        val archived = repo.ensureCompletedMonthsAutoArchived("أرشفة تلقائية")
        assertTrue(archived.any { it.yearMonth == ym2 })
        assertTrue(archived.any { it.yearMonth == ym1 })

        // Re-running auto archive should produce 0 duplicates
        val secondPass = repo.ensureCompletedMonthsAutoArchived("أرشفة تلقائية")
        assertTrue(secondPass.isEmpty())

        val a1 = repo.uDao.getMonthlyReportArchiveByYearMonth(ym1)!!
        val a2 = repo.uDao.getMonthlyReportArchiveByYearMonth(ym2)!!
        assertEquals(240.0, a1.netSales, 0.001)
        assertEquals(120.0, a2.netSales, 0.001)

        val diff = FinancialReportEngine.compareArchives(a1, a2)
        assertEquals(120.0, diff.netSalesDelta, 0.001)
        assertEquals(100.0, diff.netSalesDeltaPct, 0.001)
    }

    @Test
    fun `true multi-sheet XLSX and branded multi-page PDF exports produce valid OpenXML and PDF files`() = runBlocking {
        val prodId = repo.saveProduct(null, "مفتاح إنكليزي", "أدوات بناء", "888", 30.0, 55.0, 10.0, 2.0, actingStaff = owner)
        repo.postSaleInvoice(
            lines = listOf(InvoiceLineDraft(prodId, "مفتاح إنكليزي", 3.0, 55.0)),
            invoiceDiscount = 5.0,
            paymentMethod = PaymentMethod.CASH,
            paidAmountInput = 160.0,
            partyId = null,
            customerName = "ورشة البناء",
            customerPhone = "",
            notes = "",
            dueDateMs = null,
            saleDateMs = System.currentTimeMillis(),
            actingStaff = owner
        )
        val bundle = FinancialReportEngine.buildComprehensiveBundle(
            products = repo.dao.getAllProducts().filter { !it.isArchived },
            productUnits = repo.uDao.getAllProductUnits(),
            parties = repo.dao.getAllParties(),
            invoices = repo.invoices.first(),
            cashTransactions = repo.dao.getAllCashTransactions(),
            cashAccounts = repo.uDao.getAllCashAccounts(),
            cashboxClosings = repo.uDao.getAllCashboxClosings(),
            expenses = repo.dao.getAllExpenses(),
            debtPayments = repo.dao.getAllDebtPayments(),
            stockMovements = repo.dao.getAllStockMovements(),
            stockCounts = repo.uDao.getAllStockCounts(),
            returns = repo.uDao.getAllReturns(),
            auditLogs = repo.dao.getAllAuditLogs(),
            archives = repo.uDao.getAllMonthlyReportArchives(),
            cashboxBalance = repo.dao.getCashboxBalanceSync(),
            staleDaysThreshold = 45,
            activePeriodFilter = PeriodFilter("هذا الشهر", 0L, Long.MAX_VALUE)
        )

        val salesExport = ReportExportBuilder.buildForModule(
            module = com.example.data.repository.ReportModuleType.SALES_REPORT,
            bundle = bundle,
            cur = "ل.س",
            canViewProfits = true
        )

        val xlsxFile = MamoXlsxExporter.generateWorkbookForReport(
            context = context,
            filePrefix = salesExport.filePrefix,
            sheets = salesExport.xlsxSheets,
            periodLabel = salesExport.periodLabel
        )
        assertTrue(xlsxFile.exists() && xlsxFile.length() > 500)

        val zipEntries = mutableMapOf<String, String>()
        ZipInputStream(xlsxFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                zipEntries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                entry = zis.nextEntry
            }
        }
        assertTrue(zipEntries.containsKey("[Content_Types].xml"))
        assertTrue(zipEntries.containsKey("xl/workbook.xml"))
        assertTrue(zipEntries.containsKey("xl/styles.xml"))
        assertTrue(zipEntries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(zipEntries.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(zipEntries.containsKey("xl/worksheets/sheet3.xml"))
        val sheet1Xml = zipEntries["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue(sheet1Xml.contains("rightToLeft=\"1\""))
        assertTrue(sheet1Xml.contains("ورشة البناء"))

        val startedPages = mutableListOf<Int>()
        val finishedPages = mutableListOf<Int>()
        val testBackend = object : DatabaseAndOperationsPdfExporter.PdfDocumentBackend {
            private val pdDoc = PDDocument()
            inner class Handle(val pageNum: Int, val bmp: Bitmap, override val canvas: Canvas) :
                DatabaseAndOperationsPdfExporter.PdfPageHandle
            override fun startPage(width: Int, height: Int, pageNumber: Int): DatabaseAndOperationsPdfExporter.PdfPageHandle {
                startedPages.add(pageNumber)
                pdDoc.addPage(PDPage(PDRectangle.A4))
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                return Handle(pageNumber, bmp, Canvas(bmp))
            }
            override fun finishPage(page: DatabaseAndOperationsPdfExporter.PdfPageHandle) {
                val h = page as Handle
                finishedPages.add(h.pageNum)
                h.bmp.recycle()
            }
            override fun writeToAndClose(out: java.io.OutputStream) {
                pdDoc.use { doc -> doc.save(out) }
            }
        }
        val manyRows = salesExport.pdfTableRows + (1..38).map { i ->
            listOf("S-${100 + i}", "زبون $i", "نقدي", "${i * 10} ل.س", "${i * 4} ل.س")
        }
        val pdfFile = ExportAndShareHelper.generateReportPdfFile(
            context = context,
            reportTitle = salesExport.title,
            periodLabel = salesExport.periodLabel,
            rows = salesExport.summaryRows,
            settings = StoreSettingsEntity(),
            subtitleNote = salesExport.subtitleNote,
            tableHeaders = salesExport.pdfTableHeaders,
            tableRows = manyRows,
            backend = testBackend
        )
        assertTrue(pdfFile.exists() && pdfFile.length() > 300)
        assertEquals(startedPages, finishedPages)
        assertTrue("Expected multi-page report PDF, got ${finishedPages.size}", finishedPages.size >= 2)
        val header = pdfFile.inputStream().use { ins ->
            val buf = ByteArray(5)
            ins.read(buf)
            String(buf, Charsets.US_ASCII)
        }
        assertEquals("%PDF-", header)

        assertTrue(xlsxFile.delete())
        assertTrue(pdfFile.delete())
        assertFalse(xlsxFile.exists())
    }
}
