package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ApprovalStatus
import com.example.data.local.InvoiceStatus
import com.example.data.local.InvoiceType
import com.example.data.local.MamoDatabase
import com.example.data.local.PartyType
import com.example.data.local.PaymentMethod
import com.example.data.local.StaffRole
import com.example.data.remote.SyncedInvoiceDoc
import com.example.data.remote.SyncedInvoiceItemDoc
import com.example.data.remote.SyncedLedgerEntryDoc
import com.example.data.remote.SyncedPartyDoc
import com.example.data.remote.SyncedProductDoc
import com.example.data.repository.AccountingRepository
import com.example.security.FIXED_STORE_ID
import com.example.security.MembershipStatus
import com.example.security.StoreAccessGovernance
import com.example.security.StoreMemberDoc
import com.example.security.StoreRole
import com.example.security.StoreSecuritySettingsDoc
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
class StoreSecurityGovernanceAndSyncTest {

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var repo: AccountingRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MamoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AccountingRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun unconfiguredOrPlaceholderOwnerUid_failsClosedForEveryUser() {
        assertEquals("", StoreAccessGovernance.resolveConfiguredOwnerUid(""))
        assertEquals("", StoreAccessGovernance.resolveConfiguredOwnerUid("   "))
        assertEquals("", StoreAccessGovernance.resolveConfiguredOwnerUid("YOUR_FIREBASE_OWNER_UID"))
        assertEquals("", StoreAccessGovernance.resolveConfiguredOwnerUid("short_uid"))

        val access = StoreAccessGovernance.evaluateStoreAccess(
            firebaseUid = "uid_real_user_1234567890",
            firebaseEmail = "anyone@gmail.com",
            firebaseDisplayName = "Any User",
            configuredOwnerUid = StoreAccessGovernance.resolveConfiguredOwnerUid("YOUR_FIREBASE_OWNER_UID"),
            membershipLoaded = true,
            membership = StoreMemberDoc(
                uid = "uid_real_user_1234567890",
                email = "anyone@gmail.com",
                displayName = "Any User",
                role = StoreRole.OWNER.wireValue,
                status = MembershipStatus.APPROVED.wireValue
            )
        )

        assertFalse(access.isOwnerUidConfigured)
        assertFalse(access.isVerifiedOwner)
        assertFalse(access.isApprovedMember)
        assertFalse(access.canAccessStoreData)
        assertFalse(access.canManageUsers)
        assertFalse(access.canViewShaDiagnostics)
        assertFalse(access.canManageDatabaseAdmin)
        assertNull(access.effectiveCloudStaff())
    }

    @Test
    fun soleOwnerPrivilegesAndShaAccess_requireExactOwnerUidAndApprovedOwnerDoc() {
        val ownerUid = "owner_uid_verified_9876543210"
        val ownerMember = StoreMemberDoc(
            uid = ownerUid,
            email = "owner@mamo.sy",
            displayName = "أحمد نوار المامو",
            role = StoreRole.OWNER.wireValue,
            status = MembershipStatus.APPROVED.wireValue
        )

        val ownerAccess = StoreAccessGovernance.evaluateStoreAccess(
            firebaseUid = ownerUid,
            firebaseEmail = "owner@mamo.sy",
            firebaseDisplayName = "أحمد نوار المامو",
            configuredOwnerUid = ownerUid,
            membershipLoaded = true,
            membership = ownerMember
        )

        assertEquals(FIXED_STORE_ID, ownerAccess.storeId)
        assertTrue(ownerAccess.isOwnerUidConfigured)
        assertTrue(ownerAccess.isVerifiedOwner)
        assertTrue(ownerAccess.isApprovedMember)
        assertTrue(ownerAccess.canAccessStoreData)
        assertTrue(ownerAccess.canManageUsers)
        assertTrue(ownerAccess.canManageStoreSettings)
        assertTrue(ownerAccess.canManageLegacyMigration)
        assertTrue(ownerAccess.canViewShaDiagnostics)
        assertTrue(ownerAccess.canManageDatabaseAdmin)
        assertEquals(StaffRole.OWNER, ownerAccess.effectiveCloudStaff()?.role)

        // Spoofed/mismatched UID claiming role="owner" MUST be rejected fail-closed
        val intruderUid = "attacker_uid_12345678901234"
        val spoofedAccess = StoreAccessGovernance.evaluateStoreAccess(
            firebaseUid = intruderUid,
            firebaseEmail = "attacker@gmail.com",
            firebaseDisplayName = "Attacker",
            configuredOwnerUid = ownerUid,
            membershipLoaded = true,
            membership = StoreMemberDoc(
                uid = intruderUid,
                email = "attacker@gmail.com",
                displayName = "Attacker",
                role = StoreRole.OWNER.wireValue,
                status = MembershipStatus.APPROVED.wireValue
            )
        )
        assertFalse(spoofedAccess.isVerifiedOwner)
        assertFalse(spoofedAccess.isApprovedMember)
        assertFalse(spoofedAccess.canAccessStoreData)
        assertFalse(spoofedAccess.canViewShaDiagnostics)
        assertNull(spoofedAccess.effectiveCloudStaff())
    }

    @Test
    fun newGoogleUser_startsAsPendingStaff_blockedFromStoreDataAndSha() {
        val ownerUid = "owner_uid_verified_9876543210"
        val newUserUid = "new_google_user_1234567890"
        val pendingAccess = StoreAccessGovernance.evaluateStoreAccess(
            firebaseUid = newUserUid,
            firebaseEmail = "newuser@gmail.com",
            firebaseDisplayName = "مستخدم جديد",
            configuredOwnerUid = ownerUid,
            membershipLoaded = true,
            membership = StoreMemberDoc(
                uid = newUserUid,
                email = "newuser@gmail.com",
                displayName = "مستخدم جديد",
                role = StoreRole.STAFF.wireValue,
                status = MembershipStatus.PENDING.wireValue
            )
        )

        assertEquals("طلب الانضمام إلى متجر المامو قيد انتظار موافقة المدير", StoreAccessGovernance.PENDING_APPROVAL_MESSAGE_AR)
        assertTrue(pendingAccess.isPendingApproval)
        assertFalse(pendingAccess.isApprovedMember)
        assertFalse(pendingAccess.canAccessStoreData)
        assertFalse(pendingAccess.canWriteOperationalData)
        assertFalse(pendingAccess.canViewShaDiagnostics)
        assertNull(pendingAccess.effectiveCloudStaff())
    }

    @Test
    fun rbacRoles_adminStaffAndReadOnly_enforceExactCapabilities() {
        val ownerUid = "owner_uid_verified_9876543210"
        val userUid = "approved_member_1234567890"

        val adminAccess = StoreAccessGovernance.evaluateStoreAccess(
            firebaseUid = userUid,
            firebaseEmail = "admin@mamo.sy",
            firebaseDisplayName = "مدير التشغيل",
            configuredOwnerUid = ownerUid,
            membershipLoaded = true,
            membership = StoreMemberDoc(
                uid = userUid,
                role = StoreRole.ADMIN.wireValue,
                status = MembershipStatus.APPROVED.wireValue
            )
        )
        assertFalse(adminAccess.isVerifiedOwner)
        assertTrue(adminAccess.isAdminOrOwner)
        assertTrue(adminAccess.canAccessStoreData)
        assertTrue(adminAccess.canWriteOperationalData)
        assertTrue(adminAccess.canViewFinancialReports)
        assertFalse(adminAccess.canManageUsers)
        assertFalse(adminAccess.canManageStoreSettings)
        assertFalse(adminAccess.canViewShaDiagnostics)
        assertFalse(adminAccess.canManageDatabaseAdmin)
        assertEquals(StaffRole.ACCOUNTANT, adminAccess.effectiveCloudStaff()?.role)

        val staffAccess = StoreAccessGovernance.evaluateStoreAccess(
            firebaseUid = userUid,
            firebaseEmail = "staff@mamo.sy",
            firebaseDisplayName = "موظف مبيعات",
            configuredOwnerUid = ownerUid,
            membershipLoaded = true,
            membership = StoreMemberDoc(
                uid = userUid,
                role = StoreRole.STAFF.wireValue,
                status = MembershipStatus.APPROVED.wireValue
            )
        )
        assertFalse(staffAccess.isAdminOrOwner)
        assertTrue(staffAccess.canAccessStoreData)
        assertTrue(staffAccess.canWriteOperationalData)
        assertFalse(staffAccess.canViewFinancialReports)
        assertFalse(staffAccess.canViewShaDiagnostics)
        assertEquals(StaffRole.CASHIER, staffAccess.effectiveCloudStaff()?.role)
        assertFalse(staffAccess.effectiveCloudStaff()!!.canEditPrices)

        val readOnlyAccess = StoreAccessGovernance.evaluateStoreAccess(
            firebaseUid = userUid,
            firebaseEmail = "viewer@mamo.sy",
            firebaseDisplayName = "مراقب",
            configuredOwnerUid = ownerUid,
            membershipLoaded = true,
            membership = StoreMemberDoc(
                uid = userUid,
                role = StoreRole.READ_ONLY.wireValue,
                status = MembershipStatus.APPROVED.wireValue
            )
        )
        assertTrue(readOnlyAccess.isReadOnly)
        assertTrue(readOnlyAccess.canAccessStoreData)
        assertTrue(readOnlyAccess.canViewFinancialReports)
        assertFalse(readOnlyAccess.canWriteOperationalData)
        assertFalse(readOnlyAccess.canViewShaDiagnostics)
        assertEquals(StaffRole.AUDITOR, readOnlyAccess.effectiveCloudStaff()?.role)
    }

    @Test
    fun legacyRegistration_neverAutoPromotesFirstUserToOwner() = runBlocking {
        val firstRegistered = repo.registerAccountFromLogin(
            fullName = "أول مستخدم مسجل",
            role = StaffRole.OWNER,
            password = "password123",
            ownerVerifyPin = null,
            identifier = "firstuser@gmail.com"
        )
        assertEquals(ApprovalStatus.PENDING, firstRegistered.approvalStatus)
        assertFalse(firstRegistered.isActive)
        assertEquals(StaffRole.CASHIER, firstRegistered.role)
        assertFalse(firstRegistered.canManageSettings)
    }

    @Test
    fun reconcileSharedStoreSnapshot_syncsCrossDeviceDataIdempotentlyAndPreservesUnsyncedLocalEdits() = runBlocking {
        val cloudProduct = SyncedProductDoc(
            syncId = "prod_shared_drill_1",
            name = "دريل هيلتي المامو",
            category = "عدد كهربائية",
            barcode = "621000111",
            averageCost = 120.0,
            sellingPrice = 175.0,
            quantity = 8.0,
            minStockLevel = 2.0,
            isArchived = false
        )
        val cloudParty = SyncedPartyDoc(
            syncId = "party_shared_cust_1",
            name = "ورشة الشام للمقاولات",
            partyType = PartyType.CUSTOMER,
            phone = "0999111222",
            totalAmount = 175.0,
            paidAmount = 100.0,
            balanceDue = 75.0
        )
        val cloudInvoice = SyncedInvoiceDoc(
            syncId = "inv_shared_sale_1",
            invoiceNumber = "SAL-8001",
            invoiceType = InvoiceType.SALE,
            partySyncId = "party_shared_cust_1",
            partyName = "ورشة الشام للمقاولات",
            status = InvoiceStatus.POSTED,
            paymentMethod = PaymentMethod.PARTIAL,
            subtotal = 175.0,
            discountAmount = 0.0,
            netTotal = 175.0,
            paidAmount = 100.0,
            remainingAmount = 75.0,
            totalCost = 120.0,
            staffName = "موظف جهاز آخر",
            invoiceDateMs = 1_760_000_000_000L,
            items = listOf(
                SyncedInvoiceItemDoc(
                    productSyncId = "prod_shared_drill_1",
                    productName = "دريل هيلتي المامو",
                    quantity = 1.0,
                    unitPrice = 175.0,
                    unitCostAtPosting = 120.0,
                    lineTotal = 175.0
                )
            )
        )
        val cloudExpense = SyncedLedgerEntryDoc(
            syncId = "exp_shared_1",
            entryKind = "EXPENSE",
            title = "فاتورة كهرباء المحل",
            category = "كهرباء",
            amount = 35.0,
            staffName = "أحمد",
            occurredAtMs = 1_760_000_100_000L
        )
        val cloudSettings = StoreSecuritySettingsDoc(
            storeId = FIXED_STORE_ID,
            ownerUid = "owner_uid_verified_9876543210",
            storeName = "خردوات المامو الموحد",
            managerName = "أحمد نوار المامو",
            currencyCode = "USD"
        )

        val firstRes = repo.reconcileSharedStoreSnapshot(
            cloudSettings = cloudSettings,
            cloudProducts = listOf(cloudProduct),
            cloudParties = listOf(cloudParty),
            cloudInvoices = listOf(cloudInvoice),
            cloudLedgerEntries = listOf(cloudExpense)
        )
        assertEquals(1, firstRes.productsAdded)
        assertEquals(1, firstRes.partiesAdded)
        assertEquals(1, firstRes.invoicesAdded)
        assertEquals(1, firstRes.ledgerEntriesAdded)

        val products = db.accountingDao().observeAllProductsIncludingArchived().first()
        val parties = db.accountingDao().observeParties().first()
        val invoices = db.accountingDao().observeInvoicesWithItems().first()
        val expenses = db.accountingDao().observeExpenses().first()
        val settings = db.accountingDao().getStoreSettings()

        assertEquals(1, products.size)
        assertTrue(products.first().isSynced)
        assertEquals(175.0, products.first().sellingPrice, 0.001)
        assertEquals(1, parties.size)
        assertEquals(1, invoices.size)
        assertEquals(1, invoices.first().items.size)
        assertEquals("دريل هيلتي المامو", invoices.first().items.first().productName)
        assertEquals(1, expenses.size)
        assertNotNull(settings)
        assertEquals("USD", settings?.currencyCode)

        // Second identical sync must be 100% idempotent with zero duplicates
        val secondRes = repo.reconcileSharedStoreSnapshot(
            cloudSettings = cloudSettings,
            cloudProducts = listOf(cloudProduct),
            cloudParties = listOf(cloudParty),
            cloudInvoices = listOf(cloudInvoice),
            cloudLedgerEntries = listOf(cloudExpense)
        )
        assertEquals(0, secondRes.totalChanges)
        assertEquals(1, db.accountingDao().observeAllProductsIncludingArchived().first().size)
        assertEquals(1, db.accountingDao().observeInvoicesWithItems().first().size)

        // Local unsynced offline edit MUST be preserved instead of overwritten by stale remote copy
        val localEdited = db.accountingDao().observeAllProductsIncludingArchived().first().first()
            .copy(sellingPrice = 210.0, isSynced = false)
        db.accountingDao().updateProduct(localEdited)

        repo.reconcileSharedStoreSnapshot(
            cloudSettings = null,
            cloudProducts = listOf(cloudProduct.copy(sellingPrice = 180.0)),
            cloudParties = emptyList(),
            cloudInvoices = emptyList(),
            cloudLedgerEntries = emptyList()
        )
        val afterConflictProduct = db.accountingDao().observeAllProductsIncludingArchived().first().first()
        assertEquals(210.0, afterConflictProduct.sellingPrice, 0.001)
        assertFalse(afterConflictProduct.isSynced)
    }
}
