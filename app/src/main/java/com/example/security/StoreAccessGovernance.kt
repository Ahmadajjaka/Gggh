package com.example.security

import androidx.annotation.Keep
import com.example.BuildConfig
import com.example.data.local.ApprovalStatus
import com.example.data.local.StaffRole
import com.example.data.local.StaffUserEntity
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val FIXED_STORE_ID = "mamo-main"
const val STORE_SETTINGS_DOC_ID = "store"

enum class StoreRole(
    val wireValue: String,
    val arabicLabel: String,
    val summaryAr: String
) {
    OWNER(
        wireValue = "owner",
        arabicLabel = "المالك الرئيسي (Super Admin)",
        summaryAr = "صلاحيات كاملة: إدارة الأعضاء، الإعدادات، الترحيل، وتشخيص SHA"
    ),
    ADMIN(
        wireValue = "admin",
        arabicLabel = "مدير التشغيل والتقارير (Admin)",
        summaryAr = "إدارة المخزون والأسعار والفواتير والمصاريف والتقارير المالية"
    ),
    STAFF(
        wireValue = "staff",
        arabicLabel = "موظف مبيعات ومخزون (Staff)",
        summaryAr = "إنشاء فواتير البيع والشراء والأصناف وتحصيل الديون ضمن الصلاحيات اليومية"
    ),
    READ_ONLY(
        wireValue = "read_only",
        arabicLabel = "مراقب (عرض فقط)",
        summaryAr = "عرض السجلات والتقارير دون أي صلاحية للتعديل أو الإضافة أو الحذف"
    );

    companion object {
        fun fromWire(value: String?): StoreRole? {
            val normalized = value?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.wireValue == normalized }
        }

        val assignableByOwner: List<StoreRole>
            get() = listOf(ADMIN, STAFF, READ_ONLY)
    }
}

enum class MembershipStatus(
    val wireValue: String,
    val arabicLabel: String
) {
    PENDING("pending", "قيد انتظار الموافقة"),
    APPROVED("approved", "معتمد"),
    SUSPENDED("suspended", "موقوف"),
    REJECTED("rejected", "مرفوض");

    companion object {
        fun fromWire(value: String?): MembershipStatus? {
            val normalized = value?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.wireValue == normalized }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class StoreMemberDoc(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = StoreRole.STAFF.wireValue,
    val status: String = MembershipStatus.PENDING.wireValue,
    val approvedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    val approvedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoreSecuritySettingsDoc(
    val storeId: String = FIXED_STORE_ID,
    val ownerUid: String = "",
    val storeName: String = "خردوات المامو",
    val managerName: String = "أحمد نوار المامو",
    val currencyCode: String = "SYP",
    val costingMethod: String = "WEIGHTED_AVERAGE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class VerifiedStoreAccess(
    val storeId: String = FIXED_STORE_ID,
    val isSignedIn: Boolean = false,
    val firebaseUid: String = "",
    val firebaseEmail: String = "",
    val firebaseDisplayName: String = "",
    val configuredOwnerUid: String = "",
    val isOwnerUidConfigured: Boolean = false,
    val matchesConfiguredOwnerUid: Boolean = false,
    val membershipLoaded: Boolean = false,
    val membership: StoreMemberDoc? = null,
    val role: StoreRole? = null,
    val status: MembershipStatus? = null,
    val membershipError: String? = null
) {
    /**
     * Sole Owner privilege requires ALL of:
     * 1) Project OWNER_UID is validly configured (>= 16 chars, not placeholder).
     * 2) Current Firebase Auth UID strictly equals configured OWNER_UID.
     * 3) Server membership doc in stores/mamo-main/members/{uid} confirms role='owner' & status='approved'.
     */
    val isVerifiedOwner: Boolean
        get() = isSignedIn &&
            isOwnerUidConfigured &&
            matchesConfiguredOwnerUid &&
            membershipLoaded &&
            role == StoreRole.OWNER &&
            status == MembershipStatus.APPROVED

    val isApprovedMember: Boolean
        get() = isSignedIn &&
            membershipLoaded &&
            status == MembershipStatus.APPROVED &&
            role != null &&
            (role != StoreRole.OWNER || isVerifiedOwner)

    val isPendingApproval: Boolean
        get() = isSignedIn &&
            membershipLoaded &&
            !matchesConfiguredOwnerUid &&
            status == MembershipStatus.PENDING

    val isSuspended: Boolean
        get() = isSignedIn && membershipLoaded && status == MembershipStatus.SUSPENDED

    val isRejected: Boolean
        get() = isSignedIn && membershipLoaded && status == MembershipStatus.REJECTED

    val canAccessStoreData: Boolean
        get() = isApprovedMember

    val canWriteOperationalData: Boolean
        get() = isApprovedMember && role != StoreRole.READ_ONLY

    val isAdminOrOwner: Boolean
        get() = isVerifiedOwner || (isApprovedMember && role == StoreRole.ADMIN)

    val canManageUsers: Boolean
        get() = isVerifiedOwner

    val canManageStoreSettings: Boolean
        get() = isVerifiedOwner

    val canManageLegacyMigration: Boolean
        get() = isVerifiedOwner

    val canViewShaDiagnostics: Boolean
        get() = isVerifiedOwner

    val canManageDatabaseAdmin: Boolean
        get() = isVerifiedOwner

    val canViewFinancialReports: Boolean
        get() = isVerifiedOwner || (isApprovedMember && (role == StoreRole.ADMIN || role == StoreRole.READ_ONLY))

    val isReadOnly: Boolean
        get() = isApprovedMember && role == StoreRole.READ_ONLY

    fun effectiveCloudStaff(localStaffId: Long = 1L): StaffUserEntity? {
        if (!isApprovedMember) return null
        val resolvedName = membership?.displayName?.takeIf { it.isNotBlank() }
            ?: firebaseDisplayName.takeIf { it.isNotBlank() }
            ?: firebaseEmail.substringBefore('@').takeIf { it.isNotBlank() }
            ?: "مستخدم المتجر"

        return when (role) {
            StoreRole.OWNER -> StaffUserEntity(
                id = localStaffId,
                syncId = "member_$firebaseUid",
                name = resolvedName,
                role = StaffRole.OWNER,
                pinHash = "",
                canViewProfits = true,
                canCancelInvoices = true,
                canManageInventory = true,
                canManageExpenses = true,
                canManageSettings = true,
                isActive = true,
                approvalStatus = ApprovalStatus.APPROVED,
                loginIdentifier = firebaseEmail,
                canEditPrices = true,
                canWithdrawDeposit = true,
                canApproveStocktake = true
            )
            StoreRole.ADMIN -> StaffUserEntity(
                id = localStaffId,
                syncId = "member_$firebaseUid",
                name = resolvedName,
                role = StaffRole.ACCOUNTANT,
                pinHash = "",
                canViewProfits = true,
                canCancelInvoices = true,
                canManageInventory = true,
                canManageExpenses = true,
                canManageSettings = false,
                isActive = true,
                approvalStatus = ApprovalStatus.APPROVED,
                loginIdentifier = firebaseEmail,
                canEditPrices = true,
                canWithdrawDeposit = true,
                canApproveStocktake = true
            )
            StoreRole.STAFF -> StaffUserEntity(
                id = localStaffId,
                syncId = "member_$firebaseUid",
                name = resolvedName,
                role = StaffRole.CASHIER,
                pinHash = "",
                canViewProfits = false,
                canCancelInvoices = false,
                canManageInventory = true,
                canManageExpenses = true,
                canManageSettings = false,
                isActive = true,
                approvalStatus = ApprovalStatus.APPROVED,
                loginIdentifier = firebaseEmail,
                canEditPrices = false,
                canWithdrawDeposit = false,
                canApproveStocktake = false
            )
            StoreRole.READ_ONLY -> StaffUserEntity(
                id = localStaffId,
                syncId = "member_$firebaseUid",
                name = resolvedName,
                role = StaffRole.AUDITOR,
                pinHash = "",
                canViewProfits = true,
                canCancelInvoices = false,
                canManageInventory = false,
                canManageExpenses = false,
                canManageSettings = false,
                isActive = true,
                approvalStatus = ApprovalStatus.APPROVED,
                loginIdentifier = firebaseEmail,
                canEditPrices = false,
                canWithdrawDeposit = false,
                canApproveStocktake = false
            )
            null -> null
        }
    }
}

object StoreAccessGovernance {

    const val PENDING_APPROVAL_MESSAGE_AR =
        "طلب الانضمام إلى متجر المامو قيد انتظار موافقة المدير"

    const val SUSPENDED_MESSAGE_AR =
        "تم تعليق عضويتك في متجر المامو مؤقتاً. تواصل مع المالك الرئيسي لإعادة التفعيل."

    const val REJECTED_MESSAGE_AR =
        "تم رفض طلب الانضمام إلى متجر المامو من قِبل المالك الرئيسي."

    const val OWNER_UID_UNCONFIGURED_MESSAGE_AR =
        "لم يتم ضبط معرف المالك الرئيسي (OWNER_UID) في إعدادات المشروع بعد. تم إيقاف صلاحية المالك تلقائياً لحماية المتجر."

    fun resolveConfiguredOwnerUid(raw: String = BuildConfig.OWNER_UID): String {
        val candidate = raw.trim()
        if (candidate.length < 16) return ""
        val upper = candidate.uppercase()
        if (
            upper.contains("YOUR_FIREBASE_OWNER_UID") ||
            upper.contains("PLACEHOLDER") ||
            upper.contains("CHANGE_ME") ||
            upper.contains("TODO") ||
            candidate.any { it.isWhitespace() }
        ) {
            return ""
        }
        return candidate
    }

    fun isConfiguredOwnerUid(
        firebaseUid: String?,
        configuredOwnerUid: String = resolveConfiguredOwnerUid()
    ): Boolean {
        return configuredOwnerUid.isNotBlank() &&
            !firebaseUid.isNullOrBlank() &&
            firebaseUid == configuredOwnerUid
    }

    fun evaluateStoreAccess(
        user: FirebaseUser?,
        membership: StoreMemberDoc?,
        membershipLoaded: Boolean,
        membershipError: String? = null,
        configuredOwnerUid: String = resolveConfiguredOwnerUid()
    ): VerifiedStoreAccess = evaluateStoreAccess(
        firebaseUid = user?.uid,
        firebaseEmail = user?.email,
        firebaseDisplayName = user?.displayName,
        configuredOwnerUid = configuredOwnerUid,
        membershipLoaded = membershipLoaded,
        membership = membership,
        membershipError = membershipError
    )

    fun evaluateStoreAccess(
        firebaseUid: String?,
        firebaseEmail: String?,
        firebaseDisplayName: String?,
        configuredOwnerUid: String = resolveConfiguredOwnerUid(),
        membershipLoaded: Boolean,
        membership: StoreMemberDoc?,
        membershipError: String? = null
    ): VerifiedStoreAccess {
        val cleanUid = firebaseUid?.trim().orEmpty()
        val isSignedIn = cleanUid.isNotEmpty()
        val ownerConfigured = configuredOwnerUid.isNotBlank()
        val matchesOwner = isSignedIn && ownerConfigured && cleanUid == configuredOwnerUid

        if (!isSignedIn) {
            return VerifiedStoreAccess(
                isSignedIn = false,
                configuredOwnerUid = configuredOwnerUid,
                isOwnerUidConfigured = ownerConfigured,
                membershipLoaded = false,
                membershipError = membershipError
            )
        }

        val rawRole = StoreRole.fromWire(membership?.role)
        val rawStatus = MembershipStatus.fromWire(membership?.status)

        // Fail-closed: if a document somehow claims role="owner" without matching configured OWNER_UID,
        // refuse to honor owner privileges on the client too (rules already enforce this server-side).
        val sanitizedRole = when {
            rawRole == StoreRole.OWNER && !matchesOwner -> null
            matchesOwner && rawRole == StoreRole.OWNER -> StoreRole.OWNER
            matchesOwner && rawRole != StoreRole.OWNER && membership != null -> null
            else -> rawRole
        }

        val sanitizedStatus = if (membership?.uid?.isNotBlank() == true && membership.uid != cleanUid) {
            MembershipStatus.SUSPENDED
        } else {
            rawStatus
        }

        return VerifiedStoreAccess(
            storeId = FIXED_STORE_ID,
            isSignedIn = true,
            firebaseUid = cleanUid,
            firebaseEmail = firebaseEmail?.trim().orEmpty(),
            firebaseDisplayName = firebaseDisplayName?.trim().orEmpty(),
            configuredOwnerUid = configuredOwnerUid,
            isOwnerUidConfigured = ownerConfigured,
            matchesConfiguredOwnerUid = matchesOwner,
            membershipLoaded = membershipLoaded,
            membership = membership,
            role = sanitizedRole,
            status = sanitizedStatus,
            membershipError = membershipError
        )
    }
}
