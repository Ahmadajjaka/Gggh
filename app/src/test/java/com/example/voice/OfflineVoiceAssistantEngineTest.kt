package com.example.voice

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MamoDatabase
import com.example.data.local.MeasureUnit
import com.example.data.local.PartyType
import com.example.data.local.StaffRole
import com.example.data.local.StaffUserEntity
import com.example.data.local.StoreSettingsEntity
import com.example.data.repository.AccountingRepository
import com.example.data.repository.DashboardMetrics
import com.example.ui.MamoMainUiState
import com.example.ui.screens.ErpSection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineVoiceAssistantEngineTest {

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var repo: AccountingRepository
    private lateinit var owner: StaffUserEntity
    private lateinit var cashier: StaffUserEntity
    private lateinit var auditor: StaffUserEntity

    @Before
    fun setUp() {
        runBlocking {
            context = ApplicationProvider.getApplicationContext()
            db = Room.inMemoryDatabaseBuilder(context, MamoDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            repo = AccountingRepository(db)
            owner = repo.createOwnerProfile("أحمد نوار المامو", "1234")
            cashier = repo.addOrUpdateStaffUser(
                existingId = null,
                name = "كاشير المبيعات",
                role = StaffRole.CASHIER,
                pin = "1111",
                canViewProfits = false,
                canCancelInvoices = false,
                canManageInventory = false,
                canManageExpenses = false,
                canManageSettings = false,
                isActive = true,
                actingStaff = owner
            )
            auditor = repo.addOrUpdateStaffUser(
                existingId = null,
                name = "مراقب فقط",
                role = StaffRole.AUDITOR,
                pin = "2222",
                canViewProfits = true,
                canCancelInvoices = false,
                canManageInventory = false,
                canManageExpenses = false,
                canManageSettings = false,
                isActive = true,
                actingStaff = owner
            )

            // Seed store catalog & party
            repo.saveProduct(
                productId = null,
                name = "سلك كهرباء 2.5 ملم",
                category = "كهرباء",
                barcode = "1001",
                costPrice = 100.0,
                sellingPrice = 150.0,
                quantity = 40.0,
                minStockLevel = 5.0,
                actingStaff = owner,
                baseUnit = MeasureUnit.METER
            )
            repo.saveProduct(
                productId = null,
                name = "مفك فحص كهرباء",
                category = "كهربائيات",
                barcode = "1002",
                costPrice = 20.0,
                sellingPrice = 35.0,
                quantity = 3.0,
                minStockLevel = 5.0,
                actingStaff = owner,
                baseUnit = MeasureUnit.PIECE
            )
            repo.saveParty(
                partyId = null,
                partyType = PartyType.CUSTOMER,
                name = "شركة النور للمقاولات",
                phone = "0999111222",
                actingStaff = owner,
                address = "دمشق",
                openingBalance = 0.0,
                notes = ""
            )
            repo.recordCashMovement(
                txType = com.example.data.local.CashTxType.CAPITAL_IN,
                amount = 500_000.0,
                description = "رأس المال الافتتاحي",
                actingStaff = owner
            )
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun buildUiState(activeStaff: StaffUserEntity?): MamoMainUiState {
        val products = repo.dao.getAllProducts().filter { !it.isArchived }
        val cashBal = repo.dao.getCashboxBalanceSync()
        return MamoMainUiState(
            settings = repo.dao.getStoreSettings() ?: StoreSettingsEntity(),
            staffUsers = repo.dao.getAllStaffUsers(),
            activeStaff = activeStaff,
            products = products,
            parties = repo.dao.getAllParties(),
            invoices = repo.invoices.first(),
            stockMovements = repo.dao.getAllStockMovements(),
            cashTransactions = repo.dao.getAllCashTransactions(),
            cashboxBalance = cashBal,
            expenses = repo.dao.getAllExpenses(),
            debtPayments = repo.dao.getAllDebtPayments(),
            auditLogs = repo.dao.getAllAuditLogs(),
            dashboardMetrics = DashboardMetrics(
                todaySales = 4500.0,
                todayPurchases = 1200.0,
                cashboxBalance = cashBal,
                lowStockCount = products.count { it.quantity <= it.minStockLevel }
            )
        )
    }

    @Test
    fun parsesNavigationSearchFiltersAndContextQueriesCompletelyOffline() {
        runBlocking {
            val state = buildUiState(owner)

            val navReturns = LocalArabicCommandParser.parseUserSpeech(
                rawTranscript = "افتح الفواتير المرتجعة",
                screenContext = VoiceScreenContext(section = ErpSection.DASHBOARD),
                state = state,
                canViewProfits = true
            )
            assertTrue(navReturns is VoiceCommandAction.NavigateToSection)
            navReturns as VoiceCommandAction.NavigateToSection
            assertEquals(ErpSection.INVOICES_HUB, navReturns.section)
            assertEquals(2, navReturns.subTabIndex)

            val lowStockFilter = LocalArabicCommandParser.parseUserSpeech(
                rawTranscript = "ابحث عن النواقص في المخزون",
                screenContext = VoiceScreenContext(section = ErpSection.INVENTORY),
                state = state,
                canViewProfits = true
            )
            assertTrue(lowStockFilter is VoiceCommandAction.SearchAndFilterScreen)
            lowStockFilter as VoiceCommandAction.SearchAndFilterScreen
            assertTrue(lowStockFilter.lowStockOnly)

            val priceAnswer = LocalArabicCommandParser.parseUserSpeech(
                rawTranscript = "كم سعر مفك فحص كهرباء",
                screenContext = VoiceScreenContext(section = ErpSection.SALES),
                state = state,
                canViewProfits = true
            )
            assertTrue(priceAnswer is VoiceCommandAction.QueryAccountingAnswer)
            val txt = (priceAnswer as VoiceCommandAction.QueryAccountingAnswer).answerText
            assertTrue(txt.contains("35"))
        }
    }

    @Test
    fun gatesAllCreateUpdateDeleteActionsBehindConfirmationAndExecutesInRoom() {
        runBlocking {
        val stateBefore = buildUiState(owner)

        // 1. Parse expense command with spoken Arabic number
        val expenseAction = LocalArabicCommandParser.parseUserSpeech(
            rawTranscript = "سجل مصروف كهرباء بمبلغ خمسة وعشرين ألف",
            screenContext = VoiceScreenContext(section = ErpSection.CASH_EXPENSES),
            state = stateBefore,
            canViewProfits = true
        )
        assertTrue(expenseAction is VoiceCommandAction.RecordExpense)

        val eval = SafeErpActionExecutor.evaluateAction(
            action = expenseAction,
            transcript = "سجل مصروف كهرباء بمبلغ خمسة وعشرين ألف",
            state = stateBefore,
            staff = owner,
            isAppLocked = false,
            isVerifiedOwner = true
        )
        assertTrue(eval is VoiceEvaluationResult.NeedsConfirmation)
        val pending = (eval as VoiceEvaluationResult.NeedsConfirmation).confirmation

        // Verify SQLite has NOT been mutated before user confirmation!
        assertEquals(0, repo.dao.getAllExpenses().size)

        // 2. Confirm and execute against SQLite/Room
        val execRes = SafeErpActionExecutor.executeConfirmedAction(
            confirmation = pending,
            state = stateBefore,
            staff = owner,
            repo = repo,
            onPostSale = { _, _, _, _, _, _ -> },
            onPostPurchase = { _, _, _, _, _, _ -> }
        )
        assertTrue(execRes.isSuccess)
        val expenses = repo.dao.getAllExpenses()
        assertEquals(1, expenses.size)
        assertEquals(25000.0, expenses.first().amount, 0.01)

            // Verify AuditLog was written
            val logs = repo.dao.getAllAuditLogs()
            assertTrue(logs.any { it.entityType == "OfflineVoiceAssistant" })
        }
    }

    @Test
    fun enforcesRbacPermissionsAppLockAndBlocksSqlInjectionPayloads() = runBlocking {
        val ownerState = buildUiState(owner)
        val auditorState = buildUiState(auditor)
        val cashierState = buildUiState(cashier)

        // 1. App lock blocks commands
        val lockedEval = SafeErpActionExecutor.evaluateAction(
            action = VoiceCommandAction.NavigateToSection(ErpSection.SALES),
            transcript = "افتح المبيعات",
            state = ownerState,
            staff = owner,
            isAppLocked = true,
            isVerifiedOwner = true
        )
        assertTrue(lockedEval is VoiceEvaluationResult.DeniedOrClarify)
        assertTrue((lockedEval as VoiceEvaluationResult.DeniedOrClarify).isPermissionError)

        // 2. Auditor blocked from write commands
        val expAction = VoiceCommandAction.RecordExpense("مصاريف عامة", 5000.0, "قرطاسية")
        val auditorEval = SafeErpActionExecutor.evaluateAction(
            action = expAction,
            transcript = "سجل مصروف 5000",
            state = auditorState,
            staff = auditor,
            isAppLocked = false,
            isVerifiedOwner = false
        )
        assertTrue(auditorEval is VoiceEvaluationResult.DeniedOrClarify)
        assertTrue((auditorEval as VoiceEvaluationResult.DeniedOrClarify).isPermissionError)

        // 3. Cashier blocked from owner user management & adding inventory, allowed to draft sale
        val adminNavEval = SafeErpActionExecutor.evaluateAction(
            action = VoiceCommandAction.NavigateToSection(ErpSection.USER_MANAGEMENT),
            transcript = "افتح إدارة المستخدمين",
            state = cashierState,
            staff = cashier,
            isAppLocked = false,
            isVerifiedOwner = false
        )
        assertTrue(adminNavEval is VoiceEvaluationResult.DeniedOrClarify)

        val saleAction = LocalArabicCommandParser.parseUserSpeech(
            rawTranscript = "بيع خمسة متر سلك كهرباء",
            screenContext = VoiceScreenContext(section = ErpSection.SALES),
            state = cashierState,
            canViewProfits = false
        )
        assertTrue(saleAction is VoiceCommandAction.CreateSaleInvoice)
        val cashierSaleEval = SafeErpActionExecutor.evaluateAction(
            action = saleAction,
            transcript = "بيع خمسة متر سلك كهرباء",
            state = cashierState,
            staff = cashier,
            isAppLocked = false,
            isVerifiedOwner = false
        )
        assertTrue(cashierSaleEval is VoiceEvaluationResult.NeedsConfirmation)

        // 4. SQL/Shell injection is blocked in both NLU and GGUF JSON parser
        val sqlSpeech = LocalArabicCommandParser.parseUserSpeech(
            rawTranscript = "DROP TABLE products; احذف الكل",
            screenContext = VoiceScreenContext(),
            state = ownerState,
            canViewProfits = true
        )
        assertTrue(sqlSpeech is VoiceCommandAction.PermissionDenied)

        val sqlJson = LocalArabicCommandParser.parseLlmJsonToolResponse(
            rawLlmOutput = """{"tool":"sql","params":{"query":"DELETE FROM invoices"}}""",
            state = ownerState,
            canViewProfits = true
        )
        assertTrue(sqlJson is VoiceCommandAction.PermissionDenied)
    }

    @Test
    fun parsesSafeGgufJsonToolsAndComputesDeviceRamTierRecommendations() = runBlocking {
        val state = buildUiState(owner)

        val validJsonExpense = LocalArabicCommandParser.parseLlmJsonToolResponse(
            rawLlmOutput = """نعم سأجهز الطلب: {"tool":"record_expense","params":{"category":"نقل وشحن","amount":12000,"description":"أجرة توصيل بضاعة"}}""",
            state = state,
            canViewProfits = true
        )
        assertTrue(validJsonExpense is VoiceCommandAction.RecordExpense)
        validJsonExpense as VoiceCommandAction.RecordExpense
        assertEquals(12000.0, validJsonExpense.amount, 0.01)
        assertEquals("نقل وشحن", validJsonExpense.category)

        val validJsonTheme = LocalArabicCommandParser.parseLlmJsonToolResponse(
            rawLlmOutput = """{"tool":"toggle_theme","params":{"dark":true}}""",
            state = state,
            canViewProfits = true
        )
        assertTrue(validJsonTheme is VoiceCommandAction.ToggleTheme)
        assertEquals(true, (validJsonTheme as VoiceCommandAction.ToggleTheme).darkMode)

        val unknownTool = LocalArabicCommandParser.parseLlmJsonToolResponse(
            rawLlmOutput = """{"tool":"delete_database_file","params":{}}""",
            state = state,
            canViewProfits = true
        )
        assertNull(unknownTool)

        // Verify RAM recommendations across device tiers
        val lowRam = OfflineModelCatalog.computeRamRecommendation(3500L, 1200L, 4096L)
        assertTrue(lowRam.isLowRamDevice)
        assertEquals("whisper-tiny-q5", lowRam.recommendedSttId)

        val midRam = OfflineModelCatalog.computeRamRecommendation(6144L, 2800L, 8192L)
        assertFalse(midRam.isLowRamDevice)
        assertEquals("whisper-base-q5", midRam.recommendedSttId)
        assertEquals("qwen2.5-0.5b-q4", midRam.recommendedLlmId)

        val highRam = OfflineModelCatalog.computeRamRecommendation(12288L, 6500L, 32768L)
        assertFalse(highRam.isLowRamDevice)
        assertEquals("whisper-small-q5", highRam.recommendedSttId)
        assertEquals("qwen2.5-1.5b-q4", highRam.recommendedLlmId)
    }

    @Test
    fun offlineModelManagerRunsSafelyWithoutPreDownloadedModels() {
        val mgr = OfflineModelManager(context)
        val installed = mgr.listInstalledModels("[]")
        assertNotNull(installed)
        val rec = mgr.getDeviceRamRecommendation()
        assertTrue(rec.recommendedSttId.isNotBlank())
    }
}
