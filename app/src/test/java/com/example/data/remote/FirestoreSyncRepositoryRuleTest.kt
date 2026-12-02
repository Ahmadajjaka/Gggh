package com.example.data.remote

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceStatus
import com.example.data.local.InvoiceType
import com.example.data.local.PaymentMethod
import com.example.data.local.ProductEntity
import com.example.data.local.StoreSettingsEntity
import com.example.security.FIXED_STORE_ID
import com.example.security.MembershipStatus
import com.example.security.StoreRole
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

class FirestoreSyncRepositoryRuleTest : FirestoreEmulatorTestBase() {

    private suspend fun isEmulatorListening(port: Int): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", port), 350)
                true
            }
        }.getOrDefault(false)
    }

    @Test
    fun configuredOwner_canSyncStoreProfileAndProductIdempotently_onSharedStorePath() = runBlocking {
        assumeTrue(
            "Auth (9099) & Firestore (8085) emulators required for live rule test",
            isEmulatorListening(9099) && isEmulatorListening(8085)
        )

        val ownerUid = signInTestUser("owner_mamo@test.com")
        val repo = FirestoreSyncRepository(firestore, auth)

        val membership = withTimeout(5000L) {
            repo.ensureMyMembershipRecord(configuredOwnerUid = ownerUid).getOrThrow()
        }
        assertEquals(StoreRole.OWNER.wireValue, membership.role)
        assertEquals(MembershipStatus.APPROVED.wireValue, membership.status)

        val settings = StoreSettingsEntity(
            storeName = "خردوات المامو",
            managerName = "أحمد نوار المامو",
            currencyCode = "SYP"
        )
        val profileRes = withTimeout(5000L) {
            repo.upsertStoreProfile(settings, configuredOwnerUid = ownerUid)
        }
        assertTrue(profileRes.isSuccess)

        val productSyncId = "prod_${UUID.randomUUID().toString().replace("-", "")}"
        val product = ProductEntity(
            syncId = productSyncId,
            name = "مفتاح إنكليزي 12 إنش",
            category = "عدد يدوية",
            barcode = "123456789",
            averageCost = 25000.0,
            lastPurchaseCost = 25000.0,
            sellingPrice = 35000.0,
            quantity = 12.0,
            minStockLevel = 3.0
        )

        val pushFirst = withTimeout(5000L) { repo.pushProductIdempotent(product) }
        assertTrue(pushFirst.isSuccess)

        val pushSecond = withTimeout(5000L) { repo.pushProductIdempotent(product.copy(quantity = 10.0)) }
        assertTrue(pushSecond.isSuccess)

        val productsSnap = withTimeout(5000L) {
            firestore.collection("stores").document(FIXED_STORE_ID)
                .collection("products").get().await()
        }
        assertEquals(1, productsSnap.documents.count { it.id == productSyncId })
    }

    @Test
    fun pendingGoogleUser_isCreatedAsPendingStaff_andDeniedStoreWrites() = runBlocking {
        assumeTrue(
            "Auth (9099) & Firestore (8085) emulators required for live rule test",
            isEmulatorListening(9099) && isEmulatorListening(8085)
        )

        signInTestUser("pending_user@test.com")
        val repo = FirestoreSyncRepository(firestore, auth)
        val member = withTimeout(5000L) {
            repo.ensureMyMembershipRecord(configuredOwnerUid = "some_other_verified_owner_uid_12345").getOrThrow()
        }
        assertEquals(StoreRole.STAFF.wireValue, member.role)
        assertEquals(MembershipStatus.PENDING.wireValue, member.status)

        val inv = InvoiceEntity(
            syncId = "inv_${UUID.randomUUID().toString().replace("-", "")}",
            invoiceNumber = "S-0001",
            invoiceType = InvoiceType.SALE,
            partyName = "زبون نقدي",
            status = InvoiceStatus.POSTED,
            paymentMethod = PaymentMethod.CASH,
            subtotal = 50000.0,
            discountAmount = 0.0,
            netTotal = 50000.0,
            paidAmount = 50000.0,
            remainingAmount = 0.0,
            totalCost = 30000.0,
            staffId = 1L,
            staffName = "موظف",
            invoiceDateMs = System.currentTimeMillis()
        )
        val pushRes = withTimeout(5000L) { repo.pushInvoiceIdempotent(inv) }
        assertTrue(pushRes.isFailure)
        val fsEx = pushRes.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
    }

    @Test
    fun unauthenticatedObserve_failsWithPermissionDeniedOrAuthRequired() = runBlocking {
        auth.signOut()
        val repo = FirestoreSyncRepository(firestore, auth)
        var caught: Exception? = null
        try {
            withTimeout(3000L) { repo.observeSyncedProducts().first() }
        } catch (e: Exception) {
            caught = e
        }
        assertTrue(
            caught is IllegalStateException ||
                caught?.unwrapFirestoreException()?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
    }

    @Test
    fun unauthenticatedWrites_failClosedBeforeTouchingFirestore() = runBlocking {
        auth.signOut()
        val repo = FirestoreSyncRepository(firestore, auth)

        val memberRes = repo.ensureMyMembershipRecord(configuredOwnerUid = "owner_uid_placeholder_123456")
        assertTrue(memberRes.isFailure)

        val profileRes = repo.upsertStoreProfile(StoreSettingsEntity(), configuredOwnerUid = "")
        assertTrue(profileRes.isFailure)

        val productRes = repo.pushProductIdempotent(
            ProductEntity(
                syncId = "prod_unauth_1",
                name = "اختبار",
                category = "عام",
                averageCost = 10.0,
                lastPurchaseCost = 10.0,
                sellingPrice = 15.0,
                quantity = 2.0,
                minStockLevel = 1.0
            )
        )
        assertTrue(productRes.isFailure)

        val inspectRes = repo.inspectLegacyUserCloudData("legacy_uid_1")
        assertTrue(inspectRes.isFailure)
    }
}
