package com.example

import com.example.data.local.AuditLogEntity
import com.example.data.local.CashTransactionEntity
import com.example.data.local.CashTxType
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceStatus
import com.example.data.local.InvoiceType
import com.example.data.local.InvoiceWithItems
import com.example.data.local.MovementType
import com.example.data.local.PaymentMethod
import com.example.data.local.ReturnEntity
import com.example.data.local.ReturnType
import com.example.data.local.StockMovementEntity
import com.example.data.repository.AccountingEngine
import com.example.data.repository.BackupAndCloudPrefs
import com.example.data.repository.BackupFrequency
import com.example.data.repository.DashboardProfitPeriod
import com.example.data.repository.StoreCategoryCatalog
import com.example.ui.MamoReportCalculators
import com.example.utils.GoogleDriveBackupManager
import com.example.utils.SqliteSafBackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SqliteFirstArchitectureTest {

    @Test
    fun backupAndCloudPrefsDefaultToOfflineSqliteFirstAndOptionalFirebaseOff() {
        val defaults = BackupAndCloudPrefs()

        assertFalse(defaults.firebaseCloudEnabled)
        assertTrue(defaults.autoBackupEnabled)
        assertTrue(defaults.biometricUnlockEnabled)
        assertEquals(BackupFrequency.DAILY, defaults.autoBackupFrequency)
        assertEquals(24, defaults.autoBackupIntervalHours)
        assertEquals(10, defaults.autoBackupRetentionCount)
        assertNull(defaults.googleDriveBackupEmail)
        assertEquals(0L, defaults.lastGoogleDriveBackupAtMs)
        assertNull(defaults.lastGoogleDriveBackupFile)
        assertEquals(BackupFrequency.WEEKLY, BackupFrequency.fromId("WEEKLY"))
        assertEquals(BackupFrequency.DAILY, BackupFrequency.fromId("UNKNOWN"))
    }

    @Test
    fun googleDriveBackupConfigAndPasswordHashSupportEmailSelectionAndNoEmailLogin() {
        assertEquals("https://www.googleapis.com/auth/drive.file", GoogleDriveBackupManager.DRIVE_FILE_SCOPE)
        assertEquals("MAMO_Accounting_Backups", GoogleDriveBackupManager.DRIVE_FOLDER_NAME)

        val linked = BackupAndCloudPrefs(
            googleDriveBackupEmail = "store.backup@gmail.com",
            lastGoogleDriveBackupAtMs = 1700000000000L,
            lastGoogleDriveBackupFile = "MAMO_BACKUP_2026-11-30_120000.db"
        )
        assertEquals("store.backup@gmail.com", linked.googleDriveBackupEmail)
        assertEquals("MAMO_BACKUP_2026-11-30_120000.db", linked.lastGoogleDriveBackupFile)

        // Direct profile login accepts both text passwords and numeric PINs without requiring any email
        val h1 = AccountingEngine.hashPin("Mamo@2026")
        val h2 = AccountingEngine.hashPin("Mamo@2026")
        val hWrong = AccountingEngine.hashPin("Mamo@2025")
        assertEquals(h1, h2)
        assertNotEquals(h1, hWrong)
    }

    @Test
    fun sqliteSafBackupNamingHeaderValidationCompatibilityAndRetentionWork() {
        val sampleTime = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 30, 14, 25, 9)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val fileName = SqliteSafBackupManager.buildBackupFileName(sampleTime)
        assertTrue(fileName.startsWith("MAMO_BACKUP_"))
        assertTrue(fileName.endsWith(".db"))
        assertTrue(SqliteSafBackupManager.isMamoDbBackupName(fileName))
        assertFalse(SqliteSafBackupManager.isMamoDbBackupName("notes.txt"))

        val validHeader = "SQLite format 3\u0000EXTRA".toByteArray(Charsets.US_ASCII)
        val invalidHeader = "Not a sqlite file".toByteArray(Charsets.US_ASCII)
        assertTrue(SqliteSafBackupManager.isSqliteMagicHeader(validHeader))
        assertFalse(SqliteSafBackupManager.isSqliteMagicHeader(invalidHeader))
        assertFalse(SqliteSafBackupManager.isSqliteMagicHeader(ByteArray(4)))

        val allCoreMissing = SqliteSafBackupManager.verifyBackupTableCompatibility(emptySet())
        assertEquals(SqliteSafBackupManager.REQUIRED_CORE_TABLES.size, allCoreMissing.size)

        val partialTables = SqliteSafBackupManager.REQUIRED_CORE_TABLES - setOf("products", "audit_logs")
        val missing = SqliteSafBackupManager.verifyBackupTableCompatibility(partialTables)
        assertEquals(listOf("audit_logs", "products"), missing)

        val fullTables = SqliteSafBackupManager.REQUIRED_CORE_TABLES + "room_master_table"
        assertTrue(SqliteSafBackupManager.verifyBackupTableCompatibility(fullTables).isEmpty())

        val pruned = SqliteSafBackupManager.selectBackupsToPrune(
            sortedNewestFirst = listOf("b5", "b4", "b3", "b2", "b1"),
            retentionCount = 3
        )
        assertEquals(listOf("b2", "b1"), pruned)
        assertTrue(
            SqliteSafBackupManager.selectBackupsToPrune(listOf("b1", "b2"), retentionCount = 5).isEmpty()
        )
    }

    @Test
    fun dashboardNetProfitPeriodCalculatorsFilterTodaySevenDaysMonthAndCustomRanges() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 20, 15, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = nowCal.timeInMillis

        fun daysAgoAtNoon(days: Int): Long = (nowCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -days)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }.timeInMillis

        fun saleInvoice(num: String, net: Double, cost: Double, dateMs: Long): InvoiceWithItems =
            InvoiceWithItems(
                invoice = InvoiceEntity(
                    invoiceNumber = num,
                    invoiceType = InvoiceType.SALE,
                    partyName = "عميل",
                    status = InvoiceStatus.POSTED,
                    paymentMethod = PaymentMethod.CASH,
                    subtotal = net,
                    discountAmount = 0.0,
                    netTotal = net,
                    paidAmount = net,
                    remainingAmount = 0.0,
                    totalCost = cost,
                    staffId = 1L,
                    staffName = "المالك",
                    invoiceDateMs = dateMs
                ),
                items = emptyList()
            )

        val invoices = listOf(
            // Today: net 1000, cost 600 -> gross 400
            saleInvoice("S-001", net = 1000.0, cost = 600.0, dateMs = daysAgoAtNoon(0)),
            // 3 days ago (in 7 days & this month): net 500, cost 300 -> gross 200
            saleInvoice("S-002", net = 500.0, cost = 300.0, dateMs = daysAgoAtNoon(3)),
            // 12 days ago (in this month, outside 7 days): net 800, cost 500 -> gross 300
            saleInvoice("S-003", net = 800.0, cost = 500.0, dateMs = daysAgoAtNoon(12))
        )

        val expenses = listOf(
            ExpenseEntity(
                category = "كهرباء",
                amount = 50.0,
                description = "فاتورة اليوم",
                paymentMethod = PaymentMethod.CASH,
                staffName = "المالك",
                expenseDateMs = daysAgoAtNoon(0)
            ),
            ExpenseEntity(
                category = "نقل",
                amount = 40.0,
                description = "نقل قبل 3 أيام",
                paymentMethod = PaymentMethod.CASH,
                staffName = "المالك",
                expenseDateMs = daysAgoAtNoon(3)
            ),
            ExpenseEntity(
                category = "إيجار",
                amount = 100.0,
                description = "إيجار قبل 12 يوم",
                paymentMethod = PaymentMethod.CASH,
                staffName = "المالك",
                expenseDateMs = daysAgoAtNoon(12)
            )
        )

        val cashTxs = listOf(
            CashTransactionEntity(
                txType = CashTxType.OTHER_INCOME,
                amountSigned = 25.0,
                description = "إيراد إضافي اليوم",
                staffName = "المالك",
                occurredAtMs = daysAgoAtNoon(0)
            )
        )

        val damagedStock = listOf(
            StockMovementEntity(
                productId = 1L,
                productSyncId = "p1",
                productName = "برغي",
                movementType = MovementType.DAMAGED,
                quantityDelta = -2.0,
                unitCost = 10.0,
                balanceAfter = 8.0,
                reason = "تلف",
                staffName = "المالك",
                occurredAtMs = daysAgoAtNoon(3)
            )
        )

        val returns = emptyList<ReturnEntity>()
        val auditLogs = emptyList<AuditLogEntity>()

        // TODAY: sales 1000 - cost 600 + otherIncome 25 - exp 50 = 375
        val todaySnap = MamoReportCalculators.computeDashboardProfitSnapshot(
            invoices = invoices,
            expenses = expenses,
            cashTransactions = cashTxs,
            stockMovements = damagedStock,
            returns = returns,
            auditLogs = auditLogs,
            period = DashboardProfitPeriod.TODAY,
            nowMs = nowMs
        )
        assertEquals(1, todaySnap.invoiceCount)
        assertEquals(375.0, todaySnap.netProfit, 0.01)

        // SEVEN_DAYS: sales 1500 - cost 900 + otherIncome 25 - exp 90 - damaged 20 = 515
        val sevenDaysSnap = MamoReportCalculators.computeDashboardProfitSnapshot(
            invoices = invoices,
            expenses = expenses,
            cashTransactions = cashTxs,
            stockMovements = damagedStock,
            returns = returns,
            auditLogs = auditLogs,
            period = DashboardProfitPeriod.SEVEN_DAYS,
            nowMs = nowMs
        )
        assertEquals(2, sevenDaysSnap.invoiceCount)
        assertEquals(515.0, sevenDaysSnap.netProfit, 0.01)

        // THIS_MONTH: sales 2300 - cost 1400 + otherIncome 25 - exp 190 - damaged 20 = 715
        val monthSnap = MamoReportCalculators.computeDashboardProfitSnapshot(
            invoices = invoices,
            expenses = expenses,
            cashTransactions = cashTxs,
            stockMovements = damagedStock,
            returns = returns,
            auditLogs = auditLogs,
            period = DashboardProfitPeriod.THIS_MONTH,
            nowMs = nowMs
        )
        assertEquals(3, monthSnap.invoiceCount)
        assertEquals(715.0, monthSnap.netProfit, 0.01)

        // CUSTOM: 14 days ago .. 2 days ago -> S-002 (500-300) + S-003 (800-500) - exp (40+100) - damaged 20 = 340
        val customSnap = MamoReportCalculators.computeDashboardProfitSnapshot(
            invoices = invoices,
            expenses = expenses,
            cashTransactions = cashTxs,
            stockMovements = damagedStock,
            returns = returns,
            auditLogs = auditLogs,
            period = DashboardProfitPeriod.CUSTOM,
            customStartMs = daysAgoAtNoon(14),
            customEndMs = daysAgoAtNoon(2),
            nowMs = nowMs
        )
        assertEquals(2, customSnap.invoiceCount)
        assertEquals(340.0, customSnap.netProfit, 0.01)
    }

    @Test
    fun storeCategoryCatalogPreservesFiveDefaultsAndMergesCustomCategoriesWithoutDuplicates() {
        assertEquals(
            listOf("كهرباء", "كهربائيات", "صحية", "أدوات بناء", "خردوات عامة"),
            StoreCategoryCatalog.DEFAULT_CATEGORIES
        )

        val merged = StoreCategoryCatalog.mergeCategories(
            customCategories = listOf("دهانات", "كهرباء", "  ", "براغي وأقفال"),
            productCategories = listOf("صحية", "معدات حدائق", "دهانات")
        )

        assertEquals(
            listOf("كهرباء", "كهربائيات", "صحية", "أدوات بناء", "خردوات عامة", "دهانات", "براغي وأقفال", "معدات حدائق"),
            merged
        )
    }
}
