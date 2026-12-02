package com.example.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.local.AccountingDao
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.PartyEntity
import com.example.data.local.ProductEntity
import com.example.data.local.StoreSettingsEntity
import com.example.data.local.UltimateDao
import com.example.security.FIXED_STORE_ID
import com.example.security.MembershipStatus
import com.example.security.STORE_SETTINGS_DOC_ID
import com.example.security.StoreMemberDoc
import com.example.security.StoreRole
import com.example.security.StoreSecuritySettingsDoc
import com.example.security.StoreAccessGovernance
import com.example.data.repository.UserPreferencesRepository
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class StoreSyncProfileDoc(
    val storeId: String = FIXED_STORE_ID,
    val ownerUid: String = "",
    val storeName: String = "",
    val managerName: String = "",
    val currencyCode: String = "SYP",
    val costingMethod: String = "WEIGHTED_AVERAGE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedProductDoc(
    val syncId: String = "",
    val name: String = "",
    val category: String = "",
    val barcode: String? = null,
    val averageCost: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val quantity: Double = 0.0,
    val minStockLevel: Double = 0.0,
    @get:PropertyName("isArchived") @PropertyName("isArchived")
    val isArchived: Boolean = false,
    val updatedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedPartyDoc(
    val syncId: String = "",
    val partyType: String = "",
    val name: String = "",
    val phone: String? = null,
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val balanceDue: Double = 0.0,
    val updatedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedInvoiceItemDoc(
    val productSyncId: String = "",
    val productName: String = "",
    val quantity: Double = 0.0,
    val unitPrice: Double = 0.0,
    val discountAmount: Double = 0.0,
    val lineTotal: Double = 0.0,
    val unitCostAtPosting: Double = 0.0,
    val unitName: String = "قطعة",
    val conversionFactor: Double = 1.0,
    val baseQuantity: Double = 0.0,
    val pricingTier: String = "RETAIL"
)

@Keep
@IgnoreExtraProperties
data class SyncedInvoiceDoc(
    val syncId: String = "",
    val invoiceNumber: String = "",
    val invoiceType: String = "",
    val partySyncId: String? = null,
    val partyName: String = "",
    val status: String = "",
    val paymentMethod: String = "",
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val netTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val remainingAmount: Double = 0.0,
    val totalCost: Double = 0.0,
    val staffName: String = "",
    val invoiceDateMs: Long = 0L,
    val items: List<SyncedInvoiceItemDoc> = emptyList(),
    val updatedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedLedgerEntryDoc(
    val syncId: String = "",
    val entryKind: String = "",
    val title: String = "",
    val category: String = "",
    val amount: Double = 0.0,
    val quantityDelta: Double = 0.0,
    val referenceId: String? = null,
    val staffName: String = "",
    val occurredAtMs: Long = 0L,
    val updatedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CloudSyncSummary(
    val syncedProducts: Int = 0,
    val syncedParties: Int = 0,
    val syncedInvoices: Int = 0,
    val syncedLedgerEntries: Int = 0,
    val batchCommits: Int = 0,
    val cacheReadsSaved: Int = 0,
    val syncedAtMs: Long = System.currentTimeMillis()
)

data class CloudDeltaPullResult(
    val settings: StoreSecuritySettingsDoc? = null,
    val products: List<SyncedProductDoc> = emptyList(),
    val parties: List<SyncedPartyDoc> = emptyList(),
    val invoices: List<SyncedInvoiceDoc> = emptyList(),
    val ledgerEntries: List<SyncedLedgerEntryDoc> = emptyList(),
    val updatedWatermarks: UserPreferencesRepository.CloudSyncWatermarks = UserPreferencesRepository.CloudSyncWatermarks(),
    val serverReadsUsed: Int = 0,
    val fetchedAtMs: Long = System.currentTimeMillis()
) {
    val totalDeltaDocs: Int
        get() = products.size + parties.size + invoices.size + ledgerEntries.size + if (settings != null) 1 else 0
}

object TextOnlyFirestoreGuard {
    private val blockedUriOrBinaryPrefixes = listOf(
        "data:image",
        "data:application/pdf",
        "base64,",
        "content://",
        "file://"
    )

    fun sanitizeText(value: String, maxLen: Int, fallback: String = ""): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return fallback
        val lower = trimmed.lowercase()
        val hasBlockedContent = blockedUriOrBinaryPrefixes.any { lower.contains(it) } ||
            (lower.endsWith(".pdf") && lower.contains('/'))
        if (hasBlockedContent) {
            return fallback
        }
        return trimmed.take(maxLen)
    }
}

data class CloudDatabaseSnapshot(
    val profile: StoreSyncProfileDoc? = null,
    val products: List<SyncedProductDoc> = emptyList(),
    val parties: List<SyncedPartyDoc> = emptyList(),
    val invoices: List<SyncedInvoiceDoc> = emptyList(),
    val ledgerEntries: List<SyncedLedgerEntryDoc> = emptyList(),
    val fetchedAtMs: Long = System.currentTimeMillis()
)

data class LegacyMigrationPreview(
    val legacyUid: String = "",
    val hasProfile: Boolean = false,
    val productsCount: Int = 0,
    val partiesCount: Int = 0,
    val invoicesCount: Int = 0,
    val ledgerEntriesCount: Int = 0,
    val inspectedAtMs: Long = System.currentTimeMillis()
) {
    val totalRecords: Int
        get() = productsCount + partiesCount + invoicesCount + ledgerEntriesCount
}

data class LegacyMigrationResult(
    val legacyUid: String = "",
    val migratedProducts: Int = 0,
    val migratedParties: Int = 0,
    val migratedInvoices: Int = 0,
    val migratedLedgerEntries: Int = 0,
    val storeProductsAfter: Int = 0,
    val storePartiesAfter: Int = 0,
    val storeInvoicesAfter: Int = 0,
    val storeLedgerAfter: Int = 0,
    val completedAtMs: Long = System.currentTimeMillis()
) {
    val totalMigrated: Int
        get() = migratedProducts + migratedParties + migratedInvoices + migratedLedgerEntries
}

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val usageTracker: FirestoreUsageTracker? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        usageTracker = FirestoreUsageTracker(context.applicationContext)
    )

    private fun mainStoreDoc(): DocumentReference =
        db.collection("stores").document(FIXED_STORE_ID)

    private fun membersCollection(): CollectionReference =
        mainStoreDoc().collection("members")

    private fun settingsDoc(): DocumentReference =
        mainStoreDoc().collection("settings").document(STORE_SETTINGS_DOC_ID)

    private fun productsCollection(): CollectionReference =
        mainStoreDoc().collection("products")

    private fun partiesCollection(): CollectionReference =
        mainStoreDoc().collection("parties")

    private fun invoicesCollection(): CollectionReference =
        mainStoreDoc().collection("invoices")

    private fun ledgerCollection(): CollectionReference =
        mainStoreDoc().collection("ledger_entries")

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google قبل المزامنة السحابية.")
    }

    fun isSignedIn(): Boolean = auth.currentUser != null

    private fun handleStreamError(error: Throwable, op: OperationType, path: String, expectedUid: String): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path, auth)
        }
        return error
    }

    // ------------------------------------------------------------------------
    // Central Store Membership & RBAC (stores/mamo-main/members/{uid})
    // ------------------------------------------------------------------------

    fun observeMyMembership(): Flow<StoreMemberDoc?> = flow {
        val uid = requireUserId()
        val docRef = membersCollection().document(uid)
        emitAll(
            docRef.snapshots()
                .filter { !it.metadata.hasPendingWrites() }
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        usageTracker?.recordReads(FirestoreUsageCategory.MEMBERSHIP, 1L)
                    } else {
                        usageTracker?.recordCacheReadsSaved(1L)
                    }
                    if (snap.exists()) {
                        snap.toObject(StoreMemberDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    throw handleStreamError(error, OperationType.GET, docRef.path, uid)
                }
        )
    }

    suspend fun ensureMyMembershipRecord(
        configuredOwnerUid: String = StoreAccessGovernance.resolveConfiguredOwnerUid()
    ): Result<StoreMemberDoc> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً."))
        val uid = user.uid
        val docRef = membersCollection().document(uid)
        val cleanEmail = user.email?.trim().orEmpty().take(160)
        val cleanDisplayName = user.displayName?.trim()?.take(120).orEmpty()
            .ifBlank { cleanEmail.substringBefore('@').take(120).ifBlank { "عضو متجر المامو" } }
        val isConfiguredOwner = StoreAccessGovernance.isConfiguredOwnerUid(uid, configuredOwnerUid)

        return try {
            val snap = try {
                docRef.get(Source.SERVER).await().also {
                    usageTracker?.recordReads(FirestoreUsageCategory.MEMBERSHIP, 1L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    throw e
                }
                docRef.get().await().also { s ->
                    if (!s.metadata.isFromCache) {
                        usageTracker?.recordReads(FirestoreUsageCategory.MEMBERSHIP, 1L)
                    } else {
                        usageTracker?.recordCacheReadsSaved(1L)
                    }
                }
            }

            if (!snap.exists()) {
                val payload = if (isConfiguredOwner) {
                    buildMap<String, Any> {
                        put("uid", uid)
                        put("email", cleanEmail)
                        put("displayName", cleanDisplayName)
                        put("role", StoreRole.OWNER.wireValue)
                        put("status", MembershipStatus.APPROVED.wireValue)
                        put("approvedBy", uid)
                        put("createdAt", FieldValue.serverTimestamp())
                        put("approvedAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                } else {
                    // Fail-closed: non-owner registrations NEVER get approved/admin/owner locally or remotely.
                    buildMap<String, Any> {
                        put("uid", uid)
                        put("email", cleanEmail)
                        put("displayName", cleanDisplayName)
                        put("role", StoreRole.STAFF.wireValue)
                        put("status", MembershipStatus.PENDING.wireValue)
                        put("approvedBy", "")
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                }
                docRef.set(payload).await()
                usageTracker?.recordWrites(FirestoreUsageCategory.MEMBERSHIP, 1L)
                usageTracker?.recordCacheReadsSaved(1L)
                val created = StoreMemberDoc(
                    uid = uid,
                    email = cleanEmail,
                    displayName = cleanDisplayName,
                    role = if (isConfiguredOwner) StoreRole.OWNER.wireValue else StoreRole.STAFF.wireValue,
                    status = if (isConfiguredOwner) MembershipStatus.APPROVED.wireValue else MembershipStatus.PENDING.wireValue,
                    approvedBy = if (isConfiguredOwner) uid else "",
                    createdAt = Timestamp.now(),
                    approvedAt = if (isConfiguredOwner) Timestamp.now() else null,
                    updatedAt = Timestamp.now()
                )
                Result.success(created)
            } else {
                val existing = snap.toObject(
                    StoreMemberDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: StoreMemberDoc(uid = uid)
                if (isConfiguredOwner &&
                    (existing.role != StoreRole.OWNER.wireValue || existing.status != MembershipStatus.APPROVED.wireValue)
                ) {
                    val upgradeUpdates = buildMap<String, Any> {
                        put("displayName", cleanDisplayName)
                        put("role", StoreRole.OWNER.wireValue)
                        put("status", MembershipStatus.APPROVED.wireValue)
                        put("approvedBy", uid)
                        put("approvedAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.update(upgradeUpdates).await()
                    usageTracker?.recordWrites(FirestoreUsageCategory.MEMBERSHIP, 1L)
                    usageTracker?.recordCacheReadsSaved(1L)
                    val upgraded = existing.copy(
                        displayName = cleanDisplayName,
                        role = StoreRole.OWNER.wireValue,
                        status = MembershipStatus.APPROVED.wireValue,
                        approvedBy = uid,
                        approvedAt = Timestamp.now(),
                        updatedAt = Timestamp.now()
                    )
                    Result.success(upgraded)
                } else {
                    if (existing.uid == uid &&
                        existing.createdAt != null &&
                        cleanDisplayName.isNotBlank() &&
                        existing.displayName != cleanDisplayName
                    ) {
                        runCatching {
                            docRef.update(
                                mapOf(
                                    "displayName" to cleanDisplayName,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            usageTracker?.recordWrites(FirestoreUsageCategory.MEMBERSHIP, 1L)
                        }
                    }
                    Result.success(existing)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    fun observeAllMembers(): Flow<List<StoreMemberDoc>> = flow {
        val uid = requireUserId()
        val colRef = membersCollection()
        emitAll(
            colRef.snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        val changedDocs = snap.documentChanges.size.coerceAtLeast(1)
                        usageTracker?.recordReads(FirestoreUsageCategory.MEMBERSHIP, changedDocs.toLong())
                    } else {
                        usageTracker?.recordCacheReadsSaved(snap.size().coerceAtLeast(1).toLong())
                    }
                    snap.toObjects(StoreMemberDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<StoreMemberDoc>(
                                {
                                    when (it.status) {
                                        MembershipStatus.PENDING.wireValue -> 0
                                        MembershipStatus.APPROVED.wireValue -> 1
                                        MembershipStatus.SUSPENDED.wireValue -> 2
                                        else -> 3
                                    }
                                },
                                { it.displayName }
                            )
                        )
                }
                .catch { error ->
                    throw handleStreamError(error, OperationType.LIST, colRef.path, uid)
                }
        )
    }

    suspend fun updateMemberAccess(
        targetUid: String,
        newRole: StoreRole,
        newStatus: MembershipStatus,
        actingOwnerUid: String,
        actingOwnerName: String,
        configuredOwnerUid: String = StoreAccessGovernance.resolveConfiguredOwnerUid()
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!StoreAccessGovernance.isConfiguredOwnerUid(uid, configuredOwnerUid) || uid != actingOwnerUid) {
            return Result.failure(IllegalAccessException("إدارة العضويات والأدوار متاحة للمالك الرئيسي المعتمد فقط."))
        }
        if (targetUid == configuredOwnerUid) {
            return Result.failure(IllegalArgumentException("لا يمكن تعديل أو تخفيض صلاحية المالك الرئيسي."))
        }
        if (newRole == StoreRole.OWNER) {
            return Result.failure(IllegalArgumentException("لا يمكن ترقية مستخدم آخر إلى دور Owner — يوجد مالك رئيسي واحد فقط."))
        }

        val docRef = membersCollection().document(targetUid)
        return try {
            val existingSnap = docRef.get().await()
            if (!existingSnap.metadata.isFromCache) {
                usageTracker?.recordReads(FirestoreUsageCategory.MEMBERSHIP, 1L)
            } else {
                usageTracker?.recordCacheReadsSaved(1L)
            }
            if (!existingSnap.exists()) {
                return Result.failure(IllegalStateException("عضوية المستخدم غير موجودة في المتجر."))
            }
            val cleanApprover = TextOnlyFirestoreGuard.sanitizeText(actingOwnerName, 120, actingOwnerUid)
            val updates = buildMap<String, Any?> {
                put("role", newRole.wireValue)
                put("status", newStatus.wireValue)
                put("approvedBy", cleanApprover)
                put(
                    "approvedAt",
                    if (newStatus == MembershipStatus.APPROVED) FieldValue.serverTimestamp() else null
                )
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            usageTracker?.recordWrites(FirestoreUsageCategory.MEMBERSHIP, 1L)

            val targetEmail = existingSnap.getString("email").orEmpty()
            val targetName = existingSnap.getString("displayName").orEmpty().ifBlank { targetEmail }
            val actionId = "admin_${UUID.randomUUID().toString().replace("-", "")}"
            pushLedgerEntryIdempotent(
                entry = SyncedLedgerEntryDoc(
                    syncId = actionId,
                    entryKind = "ADMIN_ACTION",
                    title = "تحديث عضوية $targetName: ${newRole.wireValue} / ${newStatus.wireValue}",
                    category = "MEMBER_RBAC",
                    amount = 0.0,
                    quantityDelta = 0.0,
                    referenceId = targetUid,
                    staffName = cleanApprover,
                    occurredAtMs = System.currentTimeMillis(),
                    updatedByUid = uid
                ),
                isAdminOrOwner = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    // ------------------------------------------------------------------------
    // Shared Store Settings & Real-time Collections (stores/mamo-main/...)
    // ------------------------------------------------------------------------

    fun observeStoreProfile(): Flow<StoreSyncProfileDoc?> = flow {
        val uid = requireUserId()
        val docRef = settingsDoc()
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        usageTracker?.recordReads(FirestoreUsageCategory.SETTINGS, 1L)
                    } else {
                        usageTracker?.recordCacheReadsSaved(1L)
                    }
                    if (snap.exists()) {
                        snap.toObject(StoreSyncProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    throw handleStreamError(error, OperationType.GET, docRef.path, uid)
                }
        )
    }

    fun observeStoreSecuritySettings(): Flow<StoreSecuritySettingsDoc?> = flow {
        val uid = requireUserId()
        val docRef = settingsDoc()
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        usageTracker?.recordReads(FirestoreUsageCategory.SETTINGS, 1L)
                    } else {
                        usageTracker?.recordCacheReadsSaved(1L)
                    }
                    if (snap.exists()) {
                        snap.toObject(StoreSecuritySettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    throw handleStreamError(error, OperationType.GET, docRef.path, uid)
                }
        )
    }

    fun observeInvoicesInRange(
        startMs: Long,
        endMs: Long
    ): Flow<List<SyncedInvoiceDoc>> = flow {
        val uid = requireUserId()
        val colRef = invoicesCollection()
        val query = colRef
            .whereGreaterThanOrEqualTo("invoiceDateMs", startMs)
            .whereLessThanOrEqualTo("invoiceDateMs", endMs)
            .limit(200L)
        emitAll(
            query.snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        val deltaCount = snap.documentChanges.size.coerceAtLeast(1)
                        usageTracker?.recordReads(FirestoreUsageCategory.INVOICES, deltaCount.toLong())
                    } else {
                        usageTracker?.recordCacheReadsSaved(snap.size().coerceAtLeast(1).toLong())
                    }
                    snap.toObjects(
                        SyncedInvoiceDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    throw handleStreamError(error, OperationType.LIST, colRef.path, uid)
                }
        )
    }

    fun observeSyncedProducts(): Flow<List<SyncedProductDoc>> = flow {
        val uid = requireUserId()
        val colRef = productsCollection()
        emitAll(
            colRef.snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        usageTracker?.recordReads(FirestoreUsageCategory.PRODUCTS, snap.documentChanges.size.coerceAtLeast(1).toLong())
                    } else {
                        usageTracker?.recordCacheReadsSaved(snap.size().coerceAtLeast(1).toLong())
                    }
                    snap.toObjects(SyncedProductDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    throw handleStreamError(error, OperationType.LIST, colRef.path, uid)
                }
        )
    }

    fun observeSyncedParties(): Flow<List<SyncedPartyDoc>> = flow {
        val uid = requireUserId()
        val colRef = partiesCollection()
        emitAll(
            colRef.snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        usageTracker?.recordReads(FirestoreUsageCategory.PARTIES, snap.documentChanges.size.coerceAtLeast(1).toLong())
                    } else {
                        usageTracker?.recordCacheReadsSaved(snap.size().coerceAtLeast(1).toLong())
                    }
                    snap.toObjects(SyncedPartyDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    throw handleStreamError(error, OperationType.LIST, colRef.path, uid)
                }
        )
    }

    fun observeSyncedInvoices(): Flow<List<SyncedInvoiceDoc>> = flow {
        val uid = requireUserId()
        val colRef = invoicesCollection()
        emitAll(
            colRef.snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        usageTracker?.recordReads(FirestoreUsageCategory.INVOICES, snap.documentChanges.size.coerceAtLeast(1).toLong())
                    } else {
                        usageTracker?.recordCacheReadsSaved(snap.size().coerceAtLeast(1).toLong())
                    }
                    snap.toObjects(SyncedInvoiceDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    throw handleStreamError(error, OperationType.LIST, colRef.path, uid)
                }
        )
    }

    fun observeSyncedLedgerEntries(): Flow<List<SyncedLedgerEntryDoc>> = flow {
        val uid = requireUserId()
        val colRef = ledgerCollection()
        emitAll(
            colRef.snapshots()
                .map { snap ->
                    if (!snap.metadata.isFromCache) {
                        usageTracker?.recordReads(FirestoreUsageCategory.LEDGER, snap.documentChanges.size.coerceAtLeast(1).toLong())
                    } else {
                        usageTracker?.recordCacheReadsSaved(snap.size().coerceAtLeast(1).toLong())
                    }
                    snap.toObjects(SyncedLedgerEntryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    throw handleStreamError(error, OperationType.LIST, colRef.path, uid)
                }
        )
    }

    private suspend fun getFromCacheOrServer(
        docRef: DocumentReference,
        category: FirestoreUsageCategory
    ): DocumentSnapshot {
        val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
        if (cached != null && cached.exists()) {
            usageTracker?.recordCacheReadsSaved(1L)
            return cached
        }
        val serverSnap = docRef.get().await()
        if (!serverSnap.metadata.isFromCache) {
            usageTracker?.recordReads(category, 1L)
        } else {
            usageTracker?.recordCacheReadsSaved(1L)
        }
        return serverSnap
    }

    suspend fun upsertStoreProfile(
        settings: StoreSettingsEntity,
        configuredOwnerUid: String = StoreAccessGovernance.resolveConfiguredOwnerUid(),
        forceWrite: Boolean = false
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!StoreAccessGovernance.isConfiguredOwnerUid(uid, configuredOwnerUid)) {
            return Result.failure(IllegalAccessException("تعديل إعدادات المتجر السحابية متاح للمالك الرئيسي فقط."))
        }
        val docRef = settingsDoc()
        val cleanStoreName = TextOnlyFirestoreGuard.sanitizeText(settings.storeName, 120, "خردوات المامو")
        val cleanManagerName = TextOnlyFirestoreGuard.sanitizeText(settings.managerName, 120, "أحمد نوار المامو")
        val cleanCurrency = TextOnlyFirestoreGuard.sanitizeText(settings.currencyCode, 12, "SYP")
        val cleanCosting = if (settings.costingMethod in setOf("WEIGHTED_AVERAGE", "LAST_COST")) {
            settings.costingMethod
        } else {
            "WEIGHTED_AVERAGE"
        }

        return try {
            val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
            if (cached != null && cached.exists() && cached.get("createdAt") != null) {
                usageTracker?.recordCacheReadsSaved(1L)
                val matchesCache = !forceWrite &&
                    cached.getString("storeName") == cleanStoreName &&
                    cached.getString("managerName") == cleanManagerName &&
                    cached.getString("currencyCode") == cleanCurrency &&
                    cached.getString("costingMethod") == cleanCosting
                if (matchesCache) {
                    return Result.success(Unit)
                }
                val updatePayload = mapOf(
                    "storeName" to cleanStoreName,
                    "managerName" to cleanManagerName,
                    "currencyCode" to cleanCurrency,
                    "costingMethod" to cleanCosting,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
                usageTracker?.recordWrites(FirestoreUsageCategory.SETTINGS, 1L)
                return Result.success(Unit)
            }

            val existing = docRef.get().await().also { snap ->
                if (!snap.metadata.isFromCache) {
                    usageTracker?.recordReads(FirestoreUsageCategory.SETTINGS, 1L)
                } else {
                    usageTracker?.recordCacheReadsSaved(1L)
                }
            }
            if (!existing.exists()) {
                val payload = mapOf(
                    "storeId" to FIXED_STORE_ID,
                    "ownerUid" to configuredOwnerUid,
                    "storeName" to cleanStoreName,
                    "managerName" to cleanManagerName,
                    "currencyCode" to cleanCurrency,
                    "costingMethod" to cleanCosting,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                usageTracker?.recordWrites(FirestoreUsageCategory.SETTINGS, 1L)
            } else {
                val matchesServer = !forceWrite &&
                    existing.getString("storeName") == cleanStoreName &&
                    existing.getString("managerName") == cleanManagerName &&
                    existing.getString("currencyCode") == cleanCurrency &&
                    existing.getString("costingMethod") == cleanCosting
                if (!matchesServer) {
                    val updatePayload = mapOf(
                        "storeName" to cleanStoreName,
                        "managerName" to cleanManagerName,
                        "currencyCode" to cleanCurrency,
                        "costingMethod" to cleanCosting,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updatePayload).await()
                    usageTracker?.recordWrites(FirestoreUsageCategory.SETTINGS, 1L)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    private fun buildProductCreatePayload(product: ProductEntity, uid: String): Map<String, Any> = buildMap {
        put("syncId", product.syncId)
        put("name", TextOnlyFirestoreGuard.sanitizeText(product.name, 160, "صنف"))
        put("category", TextOnlyFirestoreGuard.sanitizeText(product.category, 100, "عام"))
        val safeBarcode = TextOnlyFirestoreGuard.sanitizeText(product.barcode, 80, "")
        if (safeBarcode.isNotBlank()) put("barcode", safeBarcode)
        put("averageCost", product.averageCost.coerceAtLeast(0.0))
        put("sellingPrice", product.sellingPrice.coerceAtLeast(0.0))
        put("quantity", product.quantity)
        put("minStockLevel", product.minStockLevel.coerceAtLeast(0.0))
        put("isArchived", product.isArchived)
        put("updatedByUid", uid)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    private fun buildProductUpdatePayload(
        product: ProductEntity,
        uid: String,
        isAdminOrOwner: Boolean
    ): Map<String, Any> = if (isAdminOrOwner) {
        buildMap {
            put("name", TextOnlyFirestoreGuard.sanitizeText(product.name, 160, "صنف"))
            put("category", TextOnlyFirestoreGuard.sanitizeText(product.category, 100, "عام"))
            val safeBarcode = TextOnlyFirestoreGuard.sanitizeText(product.barcode, 80, "")
            if (safeBarcode.isNotBlank()) put("barcode", safeBarcode)
            put("averageCost", product.averageCost.coerceAtLeast(0.0))
            put("sellingPrice", product.sellingPrice.coerceAtLeast(0.0))
            put("quantity", product.quantity)
            put("minStockLevel", product.minStockLevel.coerceAtLeast(0.0))
            put("isArchived", product.isArchived)
            put("updatedByUid", uid)
            put("updatedAt", FieldValue.serverTimestamp())
        }
    } else {
        // Staff role is restricted by Firestore rules to updating quantity only on existing products.
        mapOf(
            "quantity" to product.quantity,
            "updatedByUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    suspend fun pushProductIdempotent(
        product: ProductEntity,
        isAdminOrOwner: Boolean = true
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = productsCollection().document(product.syncId)
        return try {
            val existing = getFromCacheOrServer(docRef, FirestoreUsageCategory.PRODUCTS)
            if (!existing.exists()) {
                try {
                    docRef.set(buildProductCreatePayload(product, uid)).await()
                    usageTracker?.recordWrites(FirestoreUsageCategory.PRODUCTS, 1L)
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        val serverExisting = docRef.get(Source.SERVER).await()
                        usageTracker?.recordReads(FirestoreUsageCategory.PRODUCTS, 1L)
                        if (serverExisting.exists()) {
                            docRef.update(buildProductUpdatePayload(product, uid, isAdminOrOwner)).await()
                            usageTracker?.recordWrites(FirestoreUsageCategory.PRODUCTS, 1L)
                        } else {
                            throw e
                        }
                    } else {
                        throw e
                    }
                }
            } else {
                docRef.update(buildProductUpdatePayload(product, uid, isAdminOrOwner)).await()
                usageTracker?.recordWrites(FirestoreUsageCategory.PRODUCTS, 1L)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    private fun buildPartyCreatePayload(party: PartyEntity, uid: String): Map<String, Any> = buildMap {
        put("syncId", party.syncId)
        put("partyType", party.partyType)
        put("name", TextOnlyFirestoreGuard.sanitizeText(party.name, 160, "عميل"))
        val safePhone = TextOnlyFirestoreGuard.sanitizeText(party.phone, 40, "")
        if (safePhone.isNotBlank()) put("phone", safePhone)
        put("totalAmount", party.totalAmount.coerceAtLeast(0.0))
        put("paidAmount", party.paidAmount.coerceAtLeast(0.0))
        put("balanceDue", party.balanceDue)
        put("updatedByUid", uid)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    private fun buildPartyUpdatePayload(party: PartyEntity, uid: String): Map<String, Any> = buildMap {
        put("name", TextOnlyFirestoreGuard.sanitizeText(party.name, 160, "عميل"))
        val safePhone = TextOnlyFirestoreGuard.sanitizeText(party.phone, 40, "")
        if (safePhone.isNotBlank()) put("phone", safePhone)
        put("totalAmount", party.totalAmount.coerceAtLeast(0.0))
        put("paidAmount", party.paidAmount.coerceAtLeast(0.0))
        put("balanceDue", party.balanceDue)
        put("updatedByUid", uid)
        put("updatedAt", FieldValue.serverTimestamp())
    }

    suspend fun pushPartyIdempotent(party: PartyEntity): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = partiesCollection().document(party.syncId)
        return try {
            val existing = getFromCacheOrServer(docRef, FirestoreUsageCategory.PARTIES)
            if (!existing.exists()) {
                try {
                    docRef.set(buildPartyCreatePayload(party, uid)).await()
                    usageTracker?.recordWrites(FirestoreUsageCategory.PARTIES, 1L)
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        val serverExisting = docRef.get(Source.SERVER).await()
                        usageTracker?.recordReads(FirestoreUsageCategory.PARTIES, 1L)
                        if (serverExisting.exists()) {
                            docRef.update(buildPartyUpdatePayload(party, uid)).await()
                            usageTracker?.recordWrites(FirestoreUsageCategory.PARTIES, 1L)
                        } else {
                            throw e
                        }
                    } else {
                        throw e
                    }
                }
            } else {
                docRef.update(buildPartyUpdatePayload(party, uid)).await()
                usageTracker?.recordWrites(FirestoreUsageCategory.PARTIES, 1L)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    private fun buildInvoiceItemMaps(items: List<InvoiceItemEntity>): List<Map<String, Any>> {
        return items.take(150).map { item ->
            mapOf(
                "productSyncId" to item.productSyncId,
                "productName" to TextOnlyFirestoreGuard.sanitizeText(item.productName, 160, "صنف"),
                "quantity" to item.quantity,
                "unitPrice" to item.unitPrice,
                "discountAmount" to item.discountAmount,
                "lineTotal" to item.lineTotal,
                "unitCostAtPosting" to item.unitCostAtPosting,
                "unitName" to TextOnlyFirestoreGuard.sanitizeText(item.unitName, 40, "قطعة"),
                "conversionFactor" to item.conversionFactor,
                "baseQuantity" to item.baseQuantity,
                "pricingTier" to TextOnlyFirestoreGuard.sanitizeText(item.pricingTier, 24, "RETAIL")
            )
        }
    }

    private fun buildInvoiceCreatePayload(
        invoice: InvoiceEntity,
        itemMaps: List<Map<String, Any>>,
        uid: String
    ): Map<String, Any> = buildMap {
        put("syncId", invoice.syncId)
        put("invoiceNumber", TextOnlyFirestoreGuard.sanitizeText(invoice.invoiceNumber, 60, invoice.syncId.take(16)))
        put("invoiceType", invoice.invoiceType)
        val safePartySyncId = TextOnlyFirestoreGuard.sanitizeText(invoice.partySyncId, 128, "")
        if (safePartySyncId.isNotBlank()) put("partySyncId", safePartySyncId)
        put("partyName", TextOnlyFirestoreGuard.sanitizeText(invoice.partyName, 160, "زبون نقدي"))
        put("status", invoice.status)
        put("paymentMethod", invoice.paymentMethod)
        put("subtotal", invoice.subtotal.coerceAtLeast(0.0))
        put("discountAmount", invoice.discountAmount.coerceAtLeast(0.0))
        put("netTotal", invoice.netTotal.coerceAtLeast(0.0))
        put("paidAmount", invoice.paidAmount.coerceAtLeast(0.0))
        put("remainingAmount", invoice.remainingAmount.coerceAtLeast(0.0))
        put("totalCost", invoice.totalCost.coerceAtLeast(0.0))
        put("staffName", TextOnlyFirestoreGuard.sanitizeText(invoice.staffName, 120, "أحمد نوار المامو"))
        put("invoiceDateMs", invoice.invoiceDateMs.coerceAtLeast(1L))
        if (itemMaps.isNotEmpty()) put("items", itemMaps)
        put("updatedByUid", uid)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    private fun buildInvoiceUpdatePayload(
        invoice: InvoiceEntity,
        itemMaps: List<Map<String, Any>>,
        uid: String,
        isAdminOrOwner: Boolean
    ): Map<String, Any> = if (isAdminOrOwner) {
        buildMap {
            val safePartySyncId = TextOnlyFirestoreGuard.sanitizeText(invoice.partySyncId, 128, "")
            if (safePartySyncId.isNotBlank()) put("partySyncId", safePartySyncId)
            put("partyName", TextOnlyFirestoreGuard.sanitizeText(invoice.partyName, 160, "زبون نقدي"))
            put("status", invoice.status)
            put("paymentMethod", invoice.paymentMethod)
            put("subtotal", invoice.subtotal.coerceAtLeast(0.0))
            put("discountAmount", invoice.discountAmount.coerceAtLeast(0.0))
            put("netTotal", invoice.netTotal.coerceAtLeast(0.0))
            put("paidAmount", invoice.paidAmount.coerceAtLeast(0.0))
            put("remainingAmount", invoice.remainingAmount.coerceAtLeast(0.0))
            put("totalCost", invoice.totalCost.coerceAtLeast(0.0))
            put("staffName", TextOnlyFirestoreGuard.sanitizeText(invoice.staffName, 120, "أحمد نوار المامو"))
            put("invoiceDateMs", invoice.invoiceDateMs.coerceAtLeast(1L))
            if (itemMaps.isNotEmpty()) put("items", itemMaps)
            put("updatedByUid", uid)
            put("updatedAt", FieldValue.serverTimestamp())
        }
    } else {
        mapOf(
            "paidAmount" to invoice.paidAmount.coerceAtLeast(0.0),
            "remainingAmount" to invoice.remainingAmount.coerceAtLeast(0.0),
            "updatedByUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    suspend fun pushInvoiceIdempotent(
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity> = emptyList(),
        isAdminOrOwner: Boolean = true
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = invoicesCollection().document(invoice.syncId)
        val itemMaps = buildInvoiceItemMaps(items)
        return try {
            val existing = getFromCacheOrServer(docRef, FirestoreUsageCategory.INVOICES)
            if (!existing.exists()) {
                try {
                    docRef.set(buildInvoiceCreatePayload(invoice, itemMaps, uid)).await()
                    usageTracker?.recordWrites(FirestoreUsageCategory.INVOICES, 1L)
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        val serverExisting = docRef.get(Source.SERVER).await()
                        usageTracker?.recordReads(FirestoreUsageCategory.INVOICES, 1L)
                        if (serverExisting.exists() && serverExisting.getString("status") == "POSTED") {
                            docRef.update(buildInvoiceUpdatePayload(invoice, itemMaps, uid, isAdminOrOwner)).await()
                            usageTracker?.recordWrites(FirestoreUsageCategory.INVOICES, 1L)
                        } else if (!serverExisting.exists()) {
                            throw e
                        }
                    } else {
                        throw e
                    }
                }
            } else if (existing.getString("status") == "POSTED") {
                docRef.update(buildInvoiceUpdatePayload(invoice, itemMaps, uid, isAdminOrOwner)).await()
                usageTracker?.recordWrites(FirestoreUsageCategory.INVOICES, 1L)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    private fun buildLedgerCreatePayload(entry: SyncedLedgerEntryDoc, uid: String): Map<String, Any> = buildMap {
        put("syncId", entry.syncId)
        put("entryKind", entry.entryKind)
        put("title", TextOnlyFirestoreGuard.sanitizeText(entry.title, 240, "-"))
        put("category", TextOnlyFirestoreGuard.sanitizeText(entry.category, 100, "GENERAL"))
        put("amount", entry.amount)
        put("quantityDelta", entry.quantityDelta)
        val safeRef = TextOnlyFirestoreGuard.sanitizeText(entry.referenceId.orEmpty(), 128, "")
        if (safeRef.isNotBlank()) put("referenceId", safeRef)
        put("staffName", TextOnlyFirestoreGuard.sanitizeText(entry.staffName, 120, "أحمد نوار المامو"))
        put("occurredAtMs", entry.occurredAtMs.coerceAtLeast(1L))
        put("updatedByUid", uid)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    private fun buildLedgerUpdatePayload(entry: SyncedLedgerEntryDoc, uid: String): Map<String, Any> = mapOf(
        "title" to TextOnlyFirestoreGuard.sanitizeText(entry.title, 240, "-"),
        "category" to TextOnlyFirestoreGuard.sanitizeText(entry.category, 100, "GENERAL"),
        "amount" to entry.amount,
        "staffName" to TextOnlyFirestoreGuard.sanitizeText(entry.staffName, 120, "أحمد نوار المامو"),
        "occurredAtMs" to entry.occurredAtMs.coerceAtLeast(1L),
        "updatedByUid" to uid,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    suspend fun pushLedgerEntryIdempotent(
        entry: SyncedLedgerEntryDoc,
        isAdminOrOwner: Boolean = true
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = ledgerCollection().document(entry.syncId)
        val isMutableKind = entry.entryKind == "STAFF_USER" || entry.entryKind == "EXPENSE"
        return try {
            val existing = getFromCacheOrServer(docRef, FirestoreUsageCategory.LEDGER)
            if (!existing.exists()) {
                try {
                    docRef.set(buildLedgerCreatePayload(entry, uid)).await()
                    usageTracker?.recordWrites(FirestoreUsageCategory.LEDGER, 1L)
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        val serverExisting = docRef.get(Source.SERVER).await()
                        usageTracker?.recordReads(FirestoreUsageCategory.LEDGER, 1L)
                        if (serverExisting.exists() && isAdminOrOwner && isMutableKind) {
                            docRef.update(buildLedgerUpdatePayload(entry, uid)).await()
                            usageTracker?.recordWrites(FirestoreUsageCategory.LEDGER, 1L)
                        } else if (!serverExisting.exists()) {
                            throw e
                        }
                    } else {
                        throw e
                    }
                }
            } else if (isAdminOrOwner && isMutableKind) {
                docRef.update(buildLedgerUpdatePayload(entry, uid)).await()
                usageTracker?.recordWrites(FirestoreUsageCategory.LEDGER, 1L)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    private class PendingBatchOp(
        val category: FirestoreUsageCategory,
        val syncId: String,
        val kind: String,
        val applyToBatch: (WriteBatch) -> Unit,
        val fallbackPush: suspend () -> Unit
    )

    suspend fun syncAllUnsyncedFromRoom(
        dao: AccountingDao,
        ultimateDao: UltimateDao? = null,
        isOwner: Boolean = false,
        isAdminOrOwner: Boolean = false,
        configuredOwnerUid: String = StoreAccessGovernance.resolveConfiguredOwnerUid()
    ): Result<CloudSyncSummary> {
        return try {
            val uid = requireUserId()
            val settings = dao.getStoreSettings() ?: StoreSettingsEntity()
            if (isOwner) {
                upsertStoreProfile(settings, configuredOwnerUid).getOrThrow()
            }
            val now = System.currentTimeMillis()
            var cacheReadsSaved = 0
            val pendingOps = mutableListOf<PendingBatchOp>()

            val syncedProductsOnlyIds = mutableListOf<String>()
            val syncedPartiesIds = mutableListOf<String>()
            val skippedInvoiceIds = mutableListOf<String>()
            val skippedCashTxIds = mutableListOf<String>()
            val skippedExpenseIds = mutableListOf<String>()
            val skippedDebtPayIds = mutableListOf<String>()
            val skippedStockMovIds = mutableListOf<String>()
            val skippedAuditLogIds = mutableListOf<String>()

            val unsyncedProducts = dao.getAllProducts().filter { !it.isSynced }
            for (product in unsyncedProducts) {
                val docRef = productsCollection().document(product.syncId)
                val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                val useUpdate = cached != null && cached.exists() && cached.get("createdAt") != null
                if (useUpdate) cacheReadsSaved++
                pendingOps += PendingBatchOp(
                    category = FirestoreUsageCategory.PRODUCTS,
                    syncId = product.syncId,
                    kind = "PRODUCT",
                    applyToBatch = { batch ->
                        if (useUpdate) {
                            batch.update(docRef, buildProductUpdatePayload(product, uid, isAdminOrOwner))
                        } else {
                            batch.set(docRef, buildProductCreatePayload(product, uid))
                        }
                    },
                    fallbackPush = {
                        pushProductIdempotent(product, isAdminOrOwner = isAdminOrOwner).getOrThrow()
                    }
                )
            }

            val unsyncedParties = dao.getAllParties().filter { !it.isSynced }
            for (party in unsyncedParties) {
                val docRef = partiesCollection().document(party.syncId)
                val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                val useUpdate = cached != null && cached.exists() && cached.get("createdAt") != null
                if (useUpdate) cacheReadsSaved++
                pendingOps += PendingBatchOp(
                    category = FirestoreUsageCategory.PARTIES,
                    syncId = party.syncId,
                    kind = "PARTY",
                    applyToBatch = { batch ->
                        if (useUpdate) {
                            batch.update(docRef, buildPartyUpdatePayload(party, uid))
                        } else {
                            batch.set(docRef, buildPartyCreatePayload(party, uid))
                        }
                    },
                    fallbackPush = {
                        pushPartyIdempotent(party).getOrThrow()
                    }
                )
            }

            val unsyncedInvoices = dao.getAllInvoices().filter { !it.isSynced }
            val itemsByInvoiceId = if (unsyncedInvoices.isNotEmpty()) {
                dao.getAllInvoiceItems().groupBy { it.invoiceId }
            } else {
                emptyMap()
            }
            for (invoice in unsyncedInvoices) {
                val docRef = invoicesCollection().document(invoice.syncId)
                val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                val existsInCache = cached != null && cached.exists() && cached.get("createdAt") != null
                if (existsInCache) {
                    cacheReadsSaved++
                    if (cached!!.getString("status") != "POSTED") {
                        // Cancelled invoices cannot be updated per Firestore rules.
                        skippedInvoiceIds += invoice.syncId
                        continue
                    }
                }
                val items = itemsByInvoiceId[invoice.id].orEmpty()
                val itemMaps = buildInvoiceItemMaps(items)
                pendingOps += PendingBatchOp(
                    category = FirestoreUsageCategory.INVOICES,
                    syncId = invoice.syncId,
                    kind = "INVOICE",
                    applyToBatch = { batch ->
                        if (existsInCache) {
                            batch.update(docRef, buildInvoiceUpdatePayload(invoice, itemMaps, uid, isAdminOrOwner))
                        } else {
                            batch.set(docRef, buildInvoiceCreatePayload(invoice, itemMaps, uid))
                        }
                    },
                    fallbackPush = {
                        pushInvoiceIdempotent(invoice, items = items, isAdminOrOwner = isAdminOrOwner).getOrThrow()
                    }
                )
            }

            for (tx in dao.getAllCashTransactions().filter { !it.isSynced }) {
                val entry = SyncedLedgerEntryDoc(
                    syncId = tx.syncId,
                    entryKind = "CASH_TX",
                    title = tx.description,
                    category = tx.txType,
                    amount = tx.amountSigned,
                    quantityDelta = 0.0,
                    referenceId = tx.referenceId.ifBlank { null },
                    staffName = tx.staffName,
                    occurredAtMs = tx.occurredAtMs
                )
                val docRef = ledgerCollection().document(entry.syncId)
                val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                if (cached != null && cached.exists() && cached.get("createdAt") != null) {
                    cacheReadsSaved++
                    skippedCashTxIds += tx.syncId
                    continue
                }
                pendingOps += PendingBatchOp(
                    category = FirestoreUsageCategory.LEDGER,
                    syncId = tx.syncId,
                    kind = "CASH_TX",
                    applyToBatch = { batch -> batch.set(docRef, buildLedgerCreatePayload(entry, uid)) },
                    fallbackPush = { pushLedgerEntryIdempotent(entry, isAdminOrOwner = isAdminOrOwner).getOrThrow() }
                )
            }

            for (exp in dao.getAllExpenses().filter { !it.isSynced }) {
                val entry = SyncedLedgerEntryDoc(
                    syncId = exp.syncId,
                    entryKind = "EXPENSE",
                    title = exp.description.ifBlank { exp.category },
                    category = exp.category,
                    amount = exp.amount,
                    quantityDelta = 0.0,
                    referenceId = null,
                    staffName = exp.staffName,
                    occurredAtMs = exp.expenseDateMs
                )
                val docRef = ledgerCollection().document(entry.syncId)
                val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                val existsInCache = cached != null && cached.exists() && cached.get("createdAt") != null
                if (existsInCache) {
                    cacheReadsSaved++
                    if (!isAdminOrOwner) {
                        skippedExpenseIds += exp.syncId
                        continue
                    }
                }
                pendingOps += PendingBatchOp(
                    category = FirestoreUsageCategory.LEDGER,
                    syncId = exp.syncId,
                    kind = "EXPENSE",
                    applyToBatch = { batch ->
                        if (existsInCache) {
                            batch.update(docRef, buildLedgerUpdatePayload(entry, uid))
                        } else {
                            batch.set(docRef, buildLedgerCreatePayload(entry, uid))
                        }
                    },
                    fallbackPush = { pushLedgerEntryIdempotent(entry, isAdminOrOwner = isAdminOrOwner).getOrThrow() }
                )
            }

            for (pay in dao.getAllDebtPayments().filter { !it.isSynced }) {
                val entry = SyncedLedgerEntryDoc(
                    syncId = pay.syncId,
                    entryKind = "DEBT_PAYMENT",
                    title = "${pay.partyName} - ${pay.notes.ifBlank { "دفعة دين" }}",
                    category = pay.partyType,
                    amount = pay.amount,
                    quantityDelta = 0.0,
                    referenceId = pay.partySyncId,
                    staffName = pay.staffName,
                    occurredAtMs = pay.paymentDateMs
                )
                val docRef = ledgerCollection().document(entry.syncId)
                val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                if (cached != null && cached.exists() && cached.get("createdAt") != null) {
                    cacheReadsSaved++
                    skippedDebtPayIds += pay.syncId
                    continue
                }
                pendingOps += PendingBatchOp(
                    category = FirestoreUsageCategory.LEDGER,
                    syncId = pay.syncId,
                    kind = "DEBT_PAYMENT",
                    applyToBatch = { batch -> batch.set(docRef, buildLedgerCreatePayload(entry, uid)) },
                    fallbackPush = { pushLedgerEntryIdempotent(entry, isAdminOrOwner = isAdminOrOwner).getOrThrow() }
                )
            }

            for (mv in dao.getAllStockMovements().filter { !it.isSynced }) {
                val entry = SyncedLedgerEntryDoc(
                    syncId = mv.syncId,
                    entryKind = "STOCK_MOVEMENT",
                    title = "${mv.productName}: ${mv.reason}",
                    category = mv.movementType,
                    amount = mv.unitCost,
                    quantityDelta = mv.quantityDelta,
                    referenceId = mv.productSyncId,
                    staffName = mv.staffName,
                    occurredAtMs = mv.occurredAtMs
                )
                val docRef = ledgerCollection().document(entry.syncId)
                val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                if (cached != null && cached.exists() && cached.get("createdAt") != null) {
                    cacheReadsSaved++
                    skippedStockMovIds += mv.syncId
                    continue
                }
                pendingOps += PendingBatchOp(
                    category = FirestoreUsageCategory.LEDGER,
                    syncId = mv.syncId,
                    kind = "STOCK_MOVEMENT",
                    applyToBatch = { batch -> batch.set(docRef, buildLedgerCreatePayload(entry, uid)) },
                    fallbackPush = { pushLedgerEntryIdempotent(entry, isAdminOrOwner = isAdminOrOwner).getOrThrow() }
                )
            }

            for (aud in dao.getAllAuditLogs().filter { !it.isSynced }) {
                val entry = SyncedLedgerEntryDoc(
                    syncId = aud.syncId,
                    entryKind = "AUDIT_LOG",
                    title = "${aud.action}: ${aud.details}",
                    category = aud.entityType,
                    amount = 0.0,
                    quantityDelta = 0.0,
                    referenceId = aud.entityId.ifBlank { null },
                    staffName = aud.staffName,
                    occurredAtMs = aud.occurredAtMs
                )
                val docRef = ledgerCollection().document(entry.syncId)
                val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                if (cached != null && cached.exists() && cached.get("createdAt") != null) {
                    cacheReadsSaved++
                    skippedAuditLogIds += aud.syncId
                    continue
                }
                pendingOps += PendingBatchOp(
                    category = FirestoreUsageCategory.LEDGER,
                    syncId = aud.syncId,
                    kind = "AUDIT_LOG",
                    applyToBatch = { batch -> batch.set(docRef, buildLedgerCreatePayload(entry, uid)) },
                    fallbackPush = { pushLedgerEntryIdempotent(entry, isAdminOrOwner = isAdminOrOwner).getOrThrow() }
                )
            }

            var batchCommits = 0
            val syncedCashTxIds = skippedCashTxIds.toMutableList()
            val syncedExpenseIds = skippedExpenseIds.toMutableList()
            val syncedDebtPayIds = skippedDebtPayIds.toMutableList()
            val syncedStockMovIds = skippedStockMovIds.toMutableList()
            val syncedAuditLogIds = skippedAuditLogIds.toMutableList()
            val syncedInvoiceIds = skippedInvoiceIds.toMutableList()

            fun recordOpSynced(op: PendingBatchOp) {
                when (op.kind) {
                    "PRODUCT" -> syncedProductsOnlyIds += op.syncId
                    "PARTY" -> syncedPartiesIds += op.syncId
                    "INVOICE" -> syncedInvoiceIds += op.syncId
                    "CASH_TX" -> syncedCashTxIds += op.syncId
                    "EXPENSE" -> syncedExpenseIds += op.syncId
                    "DEBT_PAYMENT" -> syncedDebtPayIds += op.syncId
                    "STOCK_MOVEMENT" -> syncedStockMovIds += op.syncId
                    "AUDIT_LOG" -> syncedAuditLogIds += op.syncId
                }
            }

            // Execute grouped WriteBatches of <= 400 ops each to stay comfortably below Firestore's 500 limit.
            for (chunk in pendingOps.chunked(400)) {
                val batch = db.batch()
                for (op in chunk) {
                    op.applyToBatch(batch)
                }
                try {
                    batch.commit().await()
                    batchCommits++
                    val countsByCategory = chunk.groupingBy { it.category }.eachCount().mapValues { it.value.toLong() }
                    usageTracker?.recordBatchWrites(countsByCategory)
                    for (op in chunk) {
                        recordOpSynced(op)
                    }
                } catch (batchErr: Exception) {
                    if (batchErr is CancellationException) throw batchErr
                    // Fallback per-item idempotent push only if cache miss caused rule/create conflict.
                    for (op in chunk) {
                        op.fallbackPush()
                        recordOpSynced(op)
                    }
                }
            }

            if (cacheReadsSaved > 0) {
                usageTracker?.recordCacheReadsSaved(cacheReadsSaved.toLong())
            }

            // Batch-mark synced rows in local Room DB
            for (c in syncedProductsOnlyIds.chunked(450)) dao.markProductsSynced(c)
            for (c in syncedPartiesIds.chunked(450)) dao.markPartiesSynced(c)
            for (c in syncedInvoiceIds.chunked(450)) dao.markInvoicesSynced(c)
            for (c in syncedCashTxIds.chunked(450)) dao.markCashTxListSynced(c)
            for (c in syncedExpenseIds.chunked(450)) dao.markExpensesSynced(c)
            for (c in syncedDebtPayIds.chunked(450)) dao.markDebtPaymentsSynced(c)
            for (c in syncedStockMovIds.chunked(450)) dao.markStockMovementsSynced(c)
            for (c in syncedAuditLogIds.chunked(450)) dao.markAuditLogsSynced(c)

            if (ultimateDao != null) {
                val allSyncedEntityIds = syncedProductsOnlyIds + syncedPartiesIds + syncedInvoiceIds +
                    syncedCashTxIds + syncedExpenseIds + syncedDebtPayIds + syncedStockMovIds + syncedAuditLogIds
                for (c in allSyncedEntityIds.chunked(450)) {
                    ultimateDao.markEntitiesSyncedInQueue(c, now)
                }
                for (q in ultimateDao.getPendingSyncItems()) {
                    ultimateDao.markEntitySyncedInQueue(q.entitySyncId, now)
                }
            }

            val ledgerCount = syncedCashTxIds.size + syncedExpenseIds.size +
                syncedDebtPayIds.size + syncedStockMovIds.size + syncedAuditLogIds.size
            val doneAt = System.currentTimeMillis()
            dao.upsertStoreSettings(settings.copy(lastSyncAtMs = doneAt, updatedAtMs = doneAt))
            Result.success(
                CloudSyncSummary(
                    syncedProducts = syncedProductsOnlyIds.size,
                    syncedParties = syncedPartiesIds.size,
                    syncedInvoices = syncedInvoiceIds.size,
                    syncedLedgerEntries = ledgerCount,
                    batchCommits = batchCommits,
                    cacheReadsSaved = cacheReadsSaved,
                    syncedAtMs = doneAt
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (ultimateDao != null) {
                val failNow = System.currentTimeMillis()
                for (q in ultimateDao.getPendingSyncItems()) {
                    ultimateDao.updateSyncQueueItem(
                        q.copy(
                            status = "FAILED",
                            retryCount = q.retryCount + 1,
                            lastError = (e.localizedMessage ?: "فشل المزامنة").take(240),
                            updatedAtMs = failNow
                        )
                    )
                }
            }
            Result.failure(e)
        }
    }

    /**
     * Economical incremental delta sync with cursor-based pagination (.limit(100) + startAfter).
     * Reads only documents whose `updatedAt` changed since the saved per-collection watermark
     * (with a 60s clock-skew safety overlap).
     */
    suspend fun pullIncrementalDeltaFromCloud(
        watermarks: UserPreferencesRepository.CloudSyncWatermarks,
        forceFetchSettings: Boolean = false,
        pageSize: Long = 100L
    ): Result<CloudDeltaPullResult> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val storeDoc = mainStoreDoc()
        return try {
            var totalReadsUsed = 0

            val settingsSnap = if (forceFetchSettings || watermarks.settingsMs <= 0L) {
                val snap = try {
                    settingsDoc().get(Source.SERVER).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    settingsDoc().get().await()
                }
                if (!snap.metadata.isFromCache) {
                    usageTracker?.recordReads(FirestoreUsageCategory.SETTINGS, 1L)
                    totalReadsUsed += 1
                } else {
                    usageTracker?.recordCacheReadsSaved(1L)
                }
                snap
            } else {
                val cached = runCatching { settingsDoc().get(Source.CACHE).await() }.getOrNull()
                if (cached != null && cached.exists()) {
                    usageTracker?.recordCacheReadsSaved(1L)
                    cached
                } else {
                    val snap = settingsDoc().get().await()
                    if (!snap.metadata.isFromCache) {
                        usageTracker?.recordReads(FirestoreUsageCategory.SETTINGS, 1L)
                        totalReadsUsed += 1
                    } else {
                        usageTracker?.recordCacheReadsSaved(1L)
                    }
                    snap
                }
            }

            val settingsDocObj = if (settingsSnap.exists()) {
                settingsSnap.toObject(StoreSecuritySettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            val nextSettingsMs = maxOf(
                watermarks.settingsMs,
                settingsSnap.getTimestamp("updatedAt")?.toDate()?.time ?: watermarks.settingsMs
            )

            val (products, nextProductsMs, productReads) = pullCollectionDeltaPaged(
                colRef = productsCollection(),
                category = FirestoreUsageCategory.PRODUCTS,
                sinceMs = watermarks.productsMs,
                pageSize = pageSize
            ) { doc ->
                doc.toObject(SyncedProductDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            totalReadsUsed += productReads

            val (parties, nextPartiesMs, partyReads) = pullCollectionDeltaPaged(
                colRef = partiesCollection(),
                category = FirestoreUsageCategory.PARTIES,
                sinceMs = watermarks.partiesMs,
                pageSize = pageSize
            ) { doc ->
                doc.toObject(SyncedPartyDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            totalReadsUsed += partyReads

            val (invoices, nextInvoicesMs, invoiceReads) = pullCollectionDeltaPaged(
                colRef = invoicesCollection(),
                category = FirestoreUsageCategory.INVOICES,
                sinceMs = watermarks.invoicesMs,
                pageSize = pageSize
            ) { doc ->
                doc.toObject(SyncedInvoiceDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            totalReadsUsed += invoiceReads

            val (ledger, nextLedgerMs, ledgerReads) = pullCollectionDeltaPaged(
                colRef = ledgerCollection(),
                category = FirestoreUsageCategory.LEDGER,
                sinceMs = watermarks.ledgerMs,
                pageSize = pageSize
            ) { doc ->
                doc.toObject(SyncedLedgerEntryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            totalReadsUsed += ledgerReads

            Result.success(
                CloudDeltaPullResult(
                    settings = settingsDocObj,
                    products = products,
                    parties = parties,
                    invoices = invoices,
                    ledgerEntries = ledger,
                    updatedWatermarks = UserPreferencesRepository.CloudSyncWatermarks(
                        settingsMs = nextSettingsMs,
                        productsMs = nextProductsMs,
                        partiesMs = nextPartiesMs,
                        invoicesMs = nextInvoicesMs,
                        ledgerMs = nextLedgerMs
                    ),
                    serverReadsUsed = totalReadsUsed,
                    fetchedAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, storeDoc.path, auth)
            Result.failure(e)
        }
    }

    private suspend fun <T> pullCollectionDeltaPaged(
        colRef: CollectionReference,
        category: FirestoreUsageCategory,
        sinceMs: Long,
        pageSize: Long,
        mapper: (DocumentSnapshot) -> T?
    ): Triple<List<T>, Long, Int> {
        val overlapMs = if (sinceMs > 0L) (sinceMs - 60_000L).coerceAtLeast(0L) else 0L
        var lastDoc: DocumentSnapshot? = null
        var maxWatermarkMs = sinceMs
        val collected = mutableListOf<T>()
        var totalServerReads = 0

        while (true) {
            var query: Query = if (sinceMs > 0L) {
                colRef
                    .whereGreaterThan("updatedAt", Timestamp(Date(overlapMs)))
                    .orderBy("updatedAt", Query.Direction.ASCENDING)
                    .limit(pageSize)
            } else {
                colRef
                    .orderBy("updatedAt", Query.Direction.ASCENDING)
                    .limit(pageSize)
            }
            val cursor = lastDoc
            if (cursor != null) {
                query = query.startAfter(cursor)
            }
            val snap = query.get(Source.SERVER).await()
            val pageReads = snap.size().coerceAtLeast(1)
            usageTracker?.recordReads(category, pageReads.toLong())
            totalServerReads += pageReads

            if (snap.isEmpty) break
            for (doc in snap.documents) {
                mapper(doc)?.let { collected.add(it) }
                val docUpdatedMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                if (docUpdatedMs > maxWatermarkMs) {
                    maxWatermarkMs = docUpdatedMs
                }
            }
            lastDoc = snap.documents.lastOrNull()
            if (snap.size() < pageSize.toInt()) break
        }
        return Triple(collected, maxWatermarkMs, totalServerReads)
    }

    suspend fun fetchCloudDatabaseSnapshot(pageLimit: Long = 200L): Result<CloudDatabaseSnapshot> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val storeDoc = mainStoreDoc()
        return try {
            val profileSnap = runCatching { settingsDoc().get().await() }.getOrNull()
            if (profileSnap != null) {
                if (!profileSnap.metadata.isFromCache) {
                    usageTracker?.recordReads(FirestoreUsageCategory.SETTINGS, 1L)
                } else {
                    usageTracker?.recordCacheReadsSaved(1L)
                }
            }
            val profile = if (profileSnap?.exists() == true) {
                profileSnap.toObject(StoreSyncProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null

            val productsSnap = productsCollection().limit(pageLimit).get().await()
            usageTracker?.recordReads(FirestoreUsageCategory.PRODUCTS, productsSnap.size().coerceAtLeast(1).toLong())

            val partiesSnap = partiesCollection().limit(pageLimit).get().await()
            usageTracker?.recordReads(FirestoreUsageCategory.PARTIES, partiesSnap.size().coerceAtLeast(1).toLong())

            val invoicesSnap = invoicesCollection().orderBy("invoiceDateMs", Query.Direction.DESCENDING).limit(pageLimit).get().await()
            usageTracker?.recordReads(FirestoreUsageCategory.INVOICES, invoicesSnap.size().coerceAtLeast(1).toLong())

            val ledgerSnap = ledgerCollection().orderBy("occurredAtMs", Query.Direction.DESCENDING).limit(pageLimit).get().await()
            usageTracker?.recordReads(FirestoreUsageCategory.LEDGER, ledgerSnap.size().coerceAtLeast(1).toLong())

            Result.success(
                CloudDatabaseSnapshot(
                    profile = profile,
                    products = productsSnap.toObjects(SyncedProductDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    parties = partiesSnap.toObjects(SyncedPartyDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    invoices = invoicesSnap.toObjects(SyncedInvoiceDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    ledgerEntries = ledgerSnap.toObjects(SyncedLedgerEntryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    fetchedAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, storeDoc.path, auth)
            Result.failure(e)
        }
    }

    // ------------------------------------------------------------------------
    // Non-Destructive Legacy Migration (users/{uid} -> stores/mamo-main)
    // ------------------------------------------------------------------------

    suspend fun inspectLegacyUserCloudData(legacyUid: String): Result<LegacyMigrationPreview> {
        val currentUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val targetLegacyUid = legacyUid.trim().ifBlank { currentUid }
        val legacyDoc = db.collection("users").document(targetLegacyUid)
        return try {
            val hasProfile = legacyDoc.get().await().exists()
            usageTracker?.recordReads(FirestoreUsageCategory.SETTINGS, 1L)
            val prodCount = legacyDoc.collection("products").get().await().size().also {
                usageTracker?.recordReads(FirestoreUsageCategory.PRODUCTS, it.coerceAtLeast(1).toLong())
            }
            val partyCount = legacyDoc.collection("parties").get().await().size().also {
                usageTracker?.recordReads(FirestoreUsageCategory.PARTIES, it.coerceAtLeast(1).toLong())
            }
            val invCount = legacyDoc.collection("invoices").get().await().size().also {
                usageTracker?.recordReads(FirestoreUsageCategory.INVOICES, it.coerceAtLeast(1).toLong())
            }
            val ledgerCount = legacyDoc.collection("ledger_entries").get().await().size().also {
                usageTracker?.recordReads(FirestoreUsageCategory.LEDGER, it.coerceAtLeast(1).toLong())
            }
            Result.success(
                LegacyMigrationPreview(
                    legacyUid = targetLegacyUid,
                    hasProfile = hasProfile,
                    productsCount = prodCount,
                    partiesCount = partyCount,
                    invoicesCount = invCount,
                    ledgerEntriesCount = ledgerCount
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, legacyDoc.path, auth)
            Result.failure(e)
        }
    }

    /**
     * Copies legacy `users/{legacyUid}` collections into unified `stores/mamo-main/...`
     * WITHOUT modifying or deleting any legacy source documents.
     */
    suspend fun migrateLegacyUserCloudToMainStore(
        legacyUid: String,
        actingOwnerUid: String,
        actingOwnerName: String,
        configuredOwnerUid: String = StoreAccessGovernance.resolveConfiguredOwnerUid()
    ): Result<LegacyMigrationResult> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!StoreAccessGovernance.isConfiguredOwnerUid(uid, configuredOwnerUid) || uid != actingOwnerUid) {
            return Result.failure(IllegalAccessException("ترحيل البيانات القديمة متاح للمالك الرئيسي فقط."))
        }
        val targetLegacyUid = legacyUid.trim().ifBlank { uid }
        val legacyDoc = db.collection("users").document(targetLegacyUid)
        val cleanOwnerName = TextOnlyFirestoreGuard.sanitizeText(actingOwnerName, 120, uid)

        return try {
            var migratedProducts = 0
            val existingProductIds = productsCollection().get().await().also {
                usageTracker?.recordReads(FirestoreUsageCategory.PRODUCTS, it.size().coerceAtLeast(1).toLong())
            }.documents.map { it.id }.toSet()
            val legacyProducts = legacyDoc.collection("products").get().await().also {
                usageTracker?.recordReads(FirestoreUsageCategory.PRODUCTS, it.size().coerceAtLeast(1).toLong())
            }.documents
            val prodWrites = legacyProducts.mapNotNull { doc ->
                val p = doc.toObject(SyncedProductDoc::class.java) ?: return@mapNotNull null
                val syncId = p.syncId.ifBlank { doc.id }
                if (syncId in existingProductIds) return@mapNotNull null
                val payload = buildMap<String, Any> {
                    put("syncId", syncId)
                    put("name", TextOnlyFirestoreGuard.sanitizeText(p.name, 160, "صنف مرحّل"))
                    put("category", TextOnlyFirestoreGuard.sanitizeText(p.category, 100, "عام"))
                    val safeBarcode = TextOnlyFirestoreGuard.sanitizeText(p.barcode.orEmpty(), 80, "")
                    if (safeBarcode.isNotBlank()) put("barcode", safeBarcode)
                    put("averageCost", p.averageCost.coerceAtLeast(0.0))
                    put("sellingPrice", p.sellingPrice.coerceAtLeast(0.0))
                    put("quantity", p.quantity)
                    put("minStockLevel", p.minStockLevel.coerceAtLeast(0.0))
                    put("isArchived", p.isArchived)
                    put("updatedByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                productsCollection().document(syncId) to payload
            }
            for (chunk in prodWrites.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
                batch.commit().await()
                usageTracker?.recordWrites(FirestoreUsageCategory.PRODUCTS, chunk.size.toLong())
                migratedProducts += chunk.size
            }

            var migratedParties = 0
            val existingPartyIds = partiesCollection().get().await().also {
                usageTracker?.recordReads(FirestoreUsageCategory.PARTIES, it.size().coerceAtLeast(1).toLong())
            }.documents.map { it.id }.toSet()
            val legacyParties = legacyDoc.collection("parties").get().await().also {
                usageTracker?.recordReads(FirestoreUsageCategory.PARTIES, it.size().coerceAtLeast(1).toLong())
            }.documents
            val partyWrites = legacyParties.mapNotNull { doc ->
                val pt = doc.toObject(SyncedPartyDoc::class.java) ?: return@mapNotNull null
                val syncId = pt.syncId.ifBlank { doc.id }
                if (syncId in existingPartyIds) return@mapNotNull null
                val partyType = if (pt.partyType in setOf("CUSTOMER", "SUPPLIER")) pt.partyType else "CUSTOMER"
                val payload = buildMap<String, Any> {
                    put("syncId", syncId)
                    put("partyType", partyType)
                    put("name", TextOnlyFirestoreGuard.sanitizeText(pt.name, 160, "طرف مرحّل"))
                    val safePhone = TextOnlyFirestoreGuard.sanitizeText(pt.phone.orEmpty(), 40, "")
                    if (safePhone.isNotBlank()) put("phone", safePhone)
                    put("totalAmount", pt.totalAmount.coerceAtLeast(0.0))
                    put("paidAmount", pt.paidAmount.coerceAtLeast(0.0))
                    put("balanceDue", pt.balanceDue)
                    put("updatedByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                partiesCollection().document(syncId) to payload
            }
            for (chunk in partyWrites.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
                batch.commit().await()
                usageTracker?.recordWrites(FirestoreUsageCategory.PARTIES, chunk.size.toLong())
                migratedParties += chunk.size
            }

            var migratedInvoices = 0
            val existingInvoiceIds = invoicesCollection().get().await().also {
                usageTracker?.recordReads(FirestoreUsageCategory.INVOICES, it.size().coerceAtLeast(1).toLong())
            }.documents.map { it.id }.toSet()
            val legacyInvoices = legacyDoc.collection("invoices").get().await().also {
                usageTracker?.recordReads(FirestoreUsageCategory.INVOICES, it.size().coerceAtLeast(1).toLong())
            }.documents
            val invoiceWrites = legacyInvoices.mapNotNull { doc ->
                val inv = doc.toObject(SyncedInvoiceDoc::class.java) ?: return@mapNotNull null
                val syncId = inv.syncId.ifBlank { doc.id }
                if (syncId in existingInvoiceIds) return@mapNotNull null
                val payload = buildMap<String, Any> {
                    put("syncId", syncId)
                    put("invoiceNumber", TextOnlyFirestoreGuard.sanitizeText(inv.invoiceNumber, 60, syncId.take(20)))
                    put("invoiceType", if (inv.invoiceType in setOf("SALE", "PURCHASE")) inv.invoiceType else "SALE")
                    val safePartyId = TextOnlyFirestoreGuard.sanitizeText(inv.partySyncId.orEmpty(), 128, "")
                    if (safePartyId.isNotBlank()) put("partySyncId", safePartyId)
                    put("partyName", TextOnlyFirestoreGuard.sanitizeText(inv.partyName, 160, "زبون نقدي"))
                    put("status", if (inv.status in setOf("POSTED", "CANCELLED")) inv.status else "POSTED")
                    put("paymentMethod", if (inv.paymentMethod in setOf("CASH", "CREDIT", "PARTIAL")) inv.paymentMethod else "CASH")
                    put("subtotal", inv.subtotal.coerceAtLeast(0.0))
                    put("discountAmount", inv.discountAmount.coerceAtLeast(0.0))
                    put("netTotal", inv.netTotal.coerceAtLeast(0.0))
                    put("paidAmount", inv.paidAmount.coerceAtLeast(0.0))
                    put("remainingAmount", inv.remainingAmount.coerceAtLeast(0.0))
                    put("totalCost", inv.totalCost.coerceAtLeast(0.0))
                    put("staffName", TextOnlyFirestoreGuard.sanitizeText(inv.staffName, 120, cleanOwnerName))
                    put("invoiceDateMs", inv.invoiceDateMs.coerceAtLeast(1L))
                    put("updatedByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                invoicesCollection().document(syncId) to payload
            }
            for (chunk in invoiceWrites.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
                batch.commit().await()
                usageTracker?.recordWrites(FirestoreUsageCategory.INVOICES, chunk.size.toLong())
                migratedInvoices += chunk.size
            }

            var migratedLedger = 0
            val allowedKinds = setOf("CASH_TX", "EXPENSE", "DEBT_PAYMENT", "STOCK_MOVEMENT", "STAFF_USER", "AUDIT_LOG")
            val existingLedgerIds = ledgerCollection().get().await().also {
                usageTracker?.recordReads(FirestoreUsageCategory.LEDGER, it.size().coerceAtLeast(1).toLong())
            }.documents.map { it.id }.toSet()
            val legacyLedger = legacyDoc.collection("ledger_entries").get().await().also {
                usageTracker?.recordReads(FirestoreUsageCategory.LEDGER, it.size().coerceAtLeast(1).toLong())
            }.documents
            val ledgerWrites = legacyLedger.mapNotNull { doc ->
                val entry = doc.toObject(SyncedLedgerEntryDoc::class.java) ?: return@mapNotNull null
                val syncId = entry.syncId.ifBlank { doc.id }
                if (syncId in existingLedgerIds) return@mapNotNull null
                val safeKind = if (entry.entryKind in allowedKinds) entry.entryKind else "AUDIT_LOG"
                val payload = buildMap<String, Any> {
                    put("syncId", syncId)
                    put("entryKind", safeKind)
                    put("title", TextOnlyFirestoreGuard.sanitizeText(entry.title, 240, "-"))
                    put("category", TextOnlyFirestoreGuard.sanitizeText(entry.category, 100, "MIGRATION"))
                    put("amount", entry.amount)
                    put("quantityDelta", entry.quantityDelta)
                    val safeRef = TextOnlyFirestoreGuard.sanitizeText(entry.referenceId.orEmpty(), 128, "")
                    if (safeRef.isNotBlank()) put("referenceId", safeRef)
                    put("staffName", TextOnlyFirestoreGuard.sanitizeText(entry.staffName, 120, cleanOwnerName))
                    put("occurredAtMs", entry.occurredAtMs.coerceAtLeast(1L))
                    put("updatedByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ledgerCollection().document(syncId) to payload
            }
            for (chunk in ledgerWrites.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
                batch.commit().await()
                usageTracker?.recordWrites(FirestoreUsageCategory.LEDGER, chunk.size.toLong())
                migratedLedger += chunk.size
            }

            val logSyncId = "aud_mig_${UUID.randomUUID().toString().replace("-", "")}"
            pushLedgerEntryIdempotent(
                SyncedLedgerEntryDoc(
                    syncId = logSyncId,
                    entryKind = "ADMIN_ACTION",
                    title = "ترحيل سحابي من $targetLegacyUid: $migratedProducts أصناف، $migratedParties أطراف، $migratedInvoices فواتير، $migratedLedger قيود",
                    category = "LEGACY_MIGRATION",
                    amount = 0.0,
                    quantityDelta = 0.0,
                    referenceId = targetLegacyUid,
                    staffName = cleanOwnerName,
                    occurredAtMs = System.currentTimeMillis()
                ),
                isAdminOrOwner = true
            )

            Result.success(
                LegacyMigrationResult(
                    legacyUid = targetLegacyUid,
                    migratedProducts = migratedProducts,
                    migratedParties = migratedParties,
                    migratedInvoices = migratedInvoices,
                    migratedLedgerEntries = migratedLedger,
                    storeProductsAfter = existingProductIds.size + migratedProducts,
                    storePartiesAfter = existingPartyIds.size + migratedParties,
                    storeInvoicesAfter = existingInvoiceIds.size + migratedInvoices,
                    storeLedgerAfter = existingLedgerIds.size + migratedLedger + 1
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, mainStoreDoc().path, auth)
            Result.failure(e)
        }
    }

    private suspend fun deleteCollectionInBatches(
        colRef: CollectionReference,
        category: FirestoreUsageCategory,
        batchSize: Int = 350
    ): Int {
        var totalDeleted = 0
        while (true) {
            val snap = colRef.limit(batchSize.toLong()).get().await()
            usageTracker?.recordReads(category, snap.size().coerceAtLeast(1).toLong())
            if (snap.isEmpty) break
            val batch = db.batch()
            for (doc in snap.documents) {
                batch.delete(doc.reference)
            }
            batch.commit().await()
            usageTracker?.recordDeletes(snap.size().toLong())
            totalDeleted += snap.size()
            if (snap.size() < batchSize) break
        }
        return totalDeleted
    }

    suspend fun deleteCloudData(
        collections: Set<CloudCollectionKind>,
        wipeProfile: Boolean = false,
        configuredOwnerUid: String = StoreAccessGovernance.resolveConfiguredOwnerUid()
    ): Result<CloudDeleteResult> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!StoreAccessGovernance.isConfiguredOwnerUid(uid, configuredOwnerUid)) {
            return Result.failure(IllegalAccessException("حذف بيانات المتجر السحابية متاح للمالك الرئيسي فقط."))
        }
        val storeDoc = mainStoreDoc()
        return try {
            var productsDeleted = 0
            var partiesDeleted = 0
            var invoicesDeleted = 0
            var ledgerDeleted = 0

            if (CloudCollectionKind.PRODUCTS in collections) {
                productsDeleted = deleteCollectionInBatches(productsCollection(), FirestoreUsageCategory.PRODUCTS)
            }
            if (CloudCollectionKind.PARTIES in collections) {
                partiesDeleted = deleteCollectionInBatches(partiesCollection(), FirestoreUsageCategory.PARTIES)
            }
            if (CloudCollectionKind.INVOICES in collections) {
                invoicesDeleted = deleteCollectionInBatches(invoicesCollection(), FirestoreUsageCategory.INVOICES)
            }
            if (CloudCollectionKind.LEDGER_ENTRIES in collections) {
                ledgerDeleted = deleteCollectionInBatches(ledgerCollection(), FirestoreUsageCategory.LEDGER)
            }
            // Note: firestore.rules denies deleting settings/store to keep store anchor intact.
            Result.success(
                CloudDeleteResult(
                    deletedProducts = productsDeleted,
                    deletedParties = partiesDeleted,
                    deletedInvoices = invoicesDeleted,
                    deletedLedgerEntries = ledgerDeleted,
                    deletedProfile = false && wipeProfile
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, storeDoc.path, auth)
            Result.failure(e)
        }
    }
}

enum class CloudCollectionKind(val firestoreCollection: String, val arabicLabel: String) {
    PRODUCTS("products", "الأصناف والمخزون"),
    PARTIES("parties", "الزبائن والموردين"),
    INVOICES("invoices", "الفواتير والمبيعات"),
    LEDGER_ENTRIES("ledger_entries", "القيود والصندوق والموظفين")
}

data class CloudDeleteResult(
    val deletedProducts: Int = 0,
    val deletedParties: Int = 0,
    val deletedInvoices: Int = 0,
    val deletedLedgerEntries: Int = 0,
    val deletedProfile: Boolean = false,
    val deletedAtMs: Long = System.currentTimeMillis()
) {
    val totalDeletedDocs: Int
        get() = deletedProducts + deletedParties + deletedInvoices + deletedLedgerEntries + if (deletedProfile) 1 else 0
}
