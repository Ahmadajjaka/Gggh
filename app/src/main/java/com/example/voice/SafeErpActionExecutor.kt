package com.example.voice

import com.example.data.local.AuditLogEntity
import com.example.data.local.CashTxType
import com.example.data.local.PartyType
import com.example.data.local.StaffRole
import com.example.data.local.StaffUserEntity
import com.example.data.repository.AccountingRepository
import com.example.data.repository.InvoiceLineDraft
import com.example.ui.MamoMainUiState
import com.example.ui.screens.ErpSection
import com.example.utils.ArabicFormatters

sealed interface VoiceEvaluationResult {
    data class ImmediateFeedback(
        val replyText: String,
        val spokenText: String = replyText,
        val navigationRequest: VoiceNavigationRequest? = null,
        val screenCommandEvent: VoiceScreenCommandEvent? = null,
        val toggleDarkMode: Boolean? = null
    ) : VoiceEvaluationResult

    data class NeedsConfirmation(
        val confirmation: PendingVoiceConfirmation,
        val replyText: String,
        val spokenText: String = replyText
    ) : VoiceEvaluationResult

    data class DeniedOrClarify(
        val replyText: String,
        val spokenText: String = replyText,
        val suggestions: List<String> = emptyList(),
        val isPermissionError: Boolean = false
    ) : VoiceEvaluationResult
}

/**
 * Enforces Staff RBAC permissions, strictly prevents unauthorized or raw SQL operations,
 * gates ALL create/update/delete operations behind an interactive confirmation card,
 * and records every voice execution in audit_logs.
 */
object SafeErpActionExecutor {

    fun evaluateAction(
        action: VoiceCommandAction,
        transcript: String,
        state: MamoMainUiState,
        staff: StaffUserEntity?,
        isAppLocked: Boolean,
        isVerifiedOwner: Boolean
    ): VoiceEvaluationResult {
        if (isAppLocked || staff == null) {
            return VoiceEvaluationResult.DeniedOrClarify(
                replyText = "التطبيق مقفل أو لا توجد جلسة موظف نشطة. افتح القفل أولاً ثم أعد المحاولة.",
                isPermissionError = true
            )
        }

        val cur = state.settings.currencySymbol
        val isOwner = staff.role == StaffRole.OWNER || isVerifiedOwner
        val isAuditor = staff.role == StaffRole.AUDITOR

        fun denyIfAuditorOrMissing(allowed: Boolean, reason: String): VoiceEvaluationResult.DeniedOrClarify? {
            if (isAuditor) {
                return VoiceEvaluationResult.DeniedOrClarify(
                    replyText = "وضع المراقب (${ArabicFormatters.staffRoleLabel(staff.role)}) مخصص للعرض فقط ولا يسمح بـ $reason.",
                    isPermissionError = true
                )
            }
            if (!allowed) {
                return VoiceEvaluationResult.DeniedOrClarify(
                    replyText = "عذراً ${staff.name}، صلاحياتك الحالية لا تسمح بـ $reason.",
                    isPermissionError = true
                )
            }
            return null
        }

        return when (action) {
            is VoiceCommandAction.PermissionDenied -> {
                VoiceEvaluationResult.DeniedOrClarify(replyText = action.reasonAr, isPermissionError = true)
            }

            is VoiceCommandAction.ClarificationNeeded -> {
                VoiceEvaluationResult.DeniedOrClarify(
                    replyText = action.questionAr,
                    suggestions = action.suggestions
                )
            }

            is VoiceCommandAction.ToggleTheme -> {
                val targetDark = action.darkMode ?: !state.isDarkTheme
                val label = if (targetDark) "الوضع الليلي" else "الوضع النهاري"
                VoiceEvaluationResult.ImmediateFeedback(
                    replyText = "تم التبديل إلى $label.",
                    toggleDarkMode = targetDark
                )
            }

            is VoiceCommandAction.NavigateToSection -> {
                val restricted = (action.section == ErpSection.USER_MANAGEMENT ||
                    action.section == ErpSection.DATABASE_ADMIN ||
                    action.section == ErpSection.RESTORE_DATABASE ||
                    action.section == ErpSection.SHA_FINGERPRINTS) && !isOwner && !staff.canManageSettings
                if (restricted) {
                    return VoiceEvaluationResult.DeniedOrClarify(
                        replyText = "عذراً، شاشة «${action.section.title}» متاحة للمدير/المالك فقط.",
                        isPermissionError = true
                    )
                }
                VoiceEvaluationResult.ImmediateFeedback(
                    replyText = action.spokenFeedback,
                    navigationRequest = VoiceNavigationRequest(
                        targetSection = action.section,
                        subTabIndex = action.subTabIndex,
                        openCreator = action.openCreator
                    ),
                    screenCommandEvent = if (action.subTabIndex > 0 || action.openCreator) {
                        VoiceScreenCommandEvent(
                            targetSection = action.section,
                            subTabIndex = action.subTabIndex,
                            openCreator = action.openCreator
                        )
                    } else null
                )
            }

            is VoiceCommandAction.SearchAndFilterScreen -> {
                val sec = action.targetSection ?: ErpSection.INVENTORY
                VoiceEvaluationResult.ImmediateFeedback(
                    replyText = action.spokenFeedback,
                    navigationRequest = VoiceNavigationRequest(targetSection = sec),
                    screenCommandEvent = VoiceScreenCommandEvent(
                        targetSection = sec,
                        searchQuery = action.searchQuery,
                        categoryFilter = action.categoryFilter,
                        lowStockOnly = action.lowStockOnly,
                        staleOnly = action.staleOnly
                    )
                )
            }

            is VoiceCommandAction.FillScreenFields -> {
                VoiceEvaluationResult.ImmediateFeedback(
                    replyText = action.spokenFeedback,
                    screenCommandEvent = VoiceScreenCommandEvent(
                        targetSection = action.targetSection,
                        searchQuery = action.searchQuery,
                        productName = action.productName,
                        quantity = action.quantity,
                        unitPrice = action.unitPrice,
                        costPrice = action.costPrice,
                        amount = action.amount,
                        partyName = action.partyName,
                        phone = action.phone,
                        description = action.description
                    )
                )
            }

            is VoiceCommandAction.QueryAccountingAnswer -> {
                VoiceEvaluationResult.ImmediateFeedback(
                    replyText = action.answerText,
                    spokenText = action.spokenText
                )
            }

            is VoiceCommandAction.CreateSaleInvoice -> {
                denyIfAuditorOrMissing(true, "إنشاء فواتير البيع")?.let { return it }
                val unmatched = action.items.filter { it.matchedProductId == null }
                if (unmatched.isNotEmpty()) {
                    return VoiceEvaluationResult.DeniedOrClarify(
                        replyText = "تعذر العثور على الصنف «${unmatched.first().productQuery}» في المخزون. يرجى ذكر الاسم بدقة أو إضافته أولاً."
                    )
                }
                val totalEstimate = action.items.sumOf { line ->
                    val prod = state.products.firstOrNull { it.id == line.matchedProductId }
                    val price = line.unitPrice ?: prod?.sellingPrice ?: 0.0
                    price * line.quantity
                }
                val linesText = action.items.map { line ->
                    val prod = state.products.firstOrNull { it.id == line.matchedProductId }
                    val price = line.unitPrice ?: prod?.sellingPrice ?: 0.0
                    "• ${line.matchedProductName}: ${ArabicFormatters.formatNumber(line.quantity)} ${line.unitName} × ${ArabicFormatters.formatMoney(price, cur)}"
                }
                val payLabel = if (action.paymentMethod == "CREDIT") "آجل (دين)" else "نقداً"
                val confirmation = PendingVoiceConfirmation(
                    action = action,
                    titleAr = "تأكيد إنشاء فاتورة بيع",
                    summaryLines = listOf("الزبون: ${action.customerName} | الدفع: $payLabel") +
                        linesText +
                        listOf("الإجمالي التقديري: ${ArabicFormatters.formatMoney(totalEstimate, cur)}"),
                    impactWarningAr = "سيتم خصم الكميات من المخزون وتحديث الصندوق/الذمة بعد تأكيدك.",
                    originalTranscript = transcript
                )
                VoiceEvaluationResult.NeedsConfirmation(
                    confirmation = confirmation,
                    replyText = "جهزت فاتورة بيع بقيمة ${ArabicFormatters.formatMoney(totalEstimate, cur)} للزبون ${action.customerName}. اضغط «تأكيد وتنفيذ» للاعتماد.",
                    spokenText = "جهزت فاتورة بيع للزبون ${action.customerName} بقيمة ${ArabicFormatters.formatMoney(totalEstimate, cur)}. هل تريد التأكيد؟"
                )
            }

            is VoiceCommandAction.CreatePurchaseInvoice -> {
                denyIfAuditorOrMissing(
                    staff.canManageInventory || staff.role == StaffRole.ACCOUNTANT || isOwner,
                    "إنشاء فواتير الشراء"
                )?.let { return it }
                val unmatched = action.items.filter { it.matchedProductId == null }
                if (unmatched.isNotEmpty()) {
                    return VoiceEvaluationResult.DeniedOrClarify(
                        replyText = "الصنف «${unmatched.first().productQuery}» غير موجود في قاعدة المخزون."
                    )
                }
                val totalEstimate = action.items.sumOf { line ->
                    val prod = state.products.firstOrNull { it.id == line.matchedProductId }
                    val cost = line.unitPrice ?: prod?.averageCost ?: 0.0
                    cost * line.quantity
                }
                val linesText = action.items.map { line ->
                    val prod = state.products.firstOrNull { it.id == line.matchedProductId }
                    val cost = line.unitPrice ?: prod?.averageCost ?: 0.0
                    "• ${line.matchedProductName}: ${ArabicFormatters.formatNumber(line.quantity)} ${line.unitName} × ${ArabicFormatters.formatMoney(cost, cur)}"
                }
                val confirmation = PendingVoiceConfirmation(
                    action = action,
                    titleAr = "تأكيد فاتورة شراء جديدة",
                    summaryLines = listOf("المورد: ${action.supplierName}") +
                        linesText +
                        listOf("الإجمالي التقديري: ${ArabicFormatters.formatMoney(totalEstimate, cur)}"),
                    impactWarningAr = "سيتم زيادة المخزون وتحديث رصيد المورد/الصندوق بعد تأكيدك.",
                    originalTranscript = transcript
                )
                VoiceEvaluationResult.NeedsConfirmation(
                    confirmation = confirmation,
                    replyText = "جهزت فاتورة شراء من ${action.supplierName} بقيمة ${ArabicFormatters.formatMoney(totalEstimate, cur)}. بانتظار تأكيدك."
                )
            }

            is VoiceCommandAction.CreateOrUpdateProduct -> {
                denyIfAuditorOrMissing(staff.canManageInventory || isOwner, "إضافة أو تعديل الأصناف")?.let { return it }
                val confirmation = PendingVoiceConfirmation(
                    action = action,
                    titleAr = if (action.existingProductId == null) "تأكيد إضافة صنف جديد" else "تأكيد تعديل صنف",
                    summaryLines = listOf(
                        "الصنف: ${action.name}",
                        "التصنيف: ${action.category} | الوحدة: ${action.baseUnit}",
                        "الكمية: ${ArabicFormatters.formatNumber(action.quantity)} | سعر البيع: ${ArabicFormatters.formatMoney(action.sellingPrice, cur)} | التكلفة: ${ArabicFormatters.formatMoney(action.costPrice, cur)}"
                    ),
                    impactWarningAr = "سيتم حفظ الصنف في قاعدة SQLite المحلية بعد تأكيدك.",
                    originalTranscript = transcript
                )
                VoiceEvaluationResult.NeedsConfirmation(
                    confirmation = confirmation,
                    replyText = "هل تؤكد إضافة الصنف «${action.name}» بتصنيف ${action.category} وسعر ${ArabicFormatters.formatMoney(action.sellingPrice, cur)}؟"
                )
            }

            is VoiceCommandAction.AdjustProductStock -> {
                denyIfAuditorOrMissing(staff.canManageInventory || isOwner, "تعديل كميات المخزون")?.let { return it }
                val confirmation = PendingVoiceConfirmation(
                    action = action,
                    titleAr = "تأكيد تعديل كمية المخزون",
                    summaryLines = listOf(
                        "الصنف: ${action.productName}",
                        "الكمية الجديدة: ${ArabicFormatters.formatNumber(action.newQuantity)}",
                        "السبب: ${action.reason}"
                    ),
                    impactWarningAr = "سيتم تعديل الرصيد الفعلي في المستودع وتسجيل حركة جرد.",
                    originalTranscript = transcript
                )
                VoiceEvaluationResult.NeedsConfirmation(
                    confirmation = confirmation,
                    replyText = "هل تؤكد تعديل كمية «${action.productName}» إلى ${ArabicFormatters.formatNumber(action.newQuantity)}؟"
                )
            }

            is VoiceCommandAction.RecordExpense -> {
                denyIfAuditorOrMissing(staff.canManageExpenses || staff.role == StaffRole.ACCOUNTANT || isOwner, "تسجيل المصاريف")?.let { return it }
                val confirmation = PendingVoiceConfirmation(
                    action = action,
                    titleAr = "تأكيد تسجيل مصروف",
                    summaryLines = listOf(
                        "التصنيف: ${action.category}",
                        "المبلغ: ${ArabicFormatters.formatMoney(action.amount, cur)}",
                        "البيان: ${action.description}"
                    ),
                    impactWarningAr = "سيُخصم المبلغ من رصيد الصندوق عند التأكيد.",
                    originalTranscript = transcript
                )
                VoiceEvaluationResult.NeedsConfirmation(
                    confirmation = confirmation,
                    replyText = "هل تؤكد تسجيل مصروف «${action.category}» بمبلغ ${ArabicFormatters.formatMoney(action.amount, cur)}؟"
                )
            }

            is VoiceCommandAction.RecordCashMovement -> {
                denyIfAuditorOrMissing(staff.canWithdrawDeposit || isOwner, "إجراء حركات الصندوق")?.let { return it }
                val typeAr = when (action.txType) {
                    CashTxType.PERSONAL_DRAWING -> "سحب شخصي للمالك"
                    CashTxType.OTHER_OUTFLOW -> "سحب نقدي من الصندوق"
                    CashTxType.CAPITAL_IN -> "إيداع رأس مال"
                    else -> "إيداع نقدي في الصندوق"
                }
                val confirmation = PendingVoiceConfirmation(
                    action = action,
                    titleAr = "تأكيد $typeAr",
                    summaryLines = listOf(
                        "النوع: $typeAr",
                        "المبلغ: ${ArabicFormatters.formatMoney(action.amount, cur)}",
                        "التفاصيل: ${action.description}"
                    ),
                    impactWarningAr = "سيتم تعديل رصيد الصندوق فوراً بعد التأكيد.",
                    originalTranscript = transcript
                )
                VoiceEvaluationResult.NeedsConfirmation(
                    confirmation = confirmation,
                    replyText = "هل تؤكد تسجيل $typeAr بمبلغ ${ArabicFormatters.formatMoney(action.amount, cur)}؟"
                )
            }

            is VoiceCommandAction.RecordDebtPayment -> {
                denyIfAuditorOrMissing(true, "تسجيل دفعات الديون")?.let { return it }
                val confirmation = PendingVoiceConfirmation(
                    action = action,
                    titleAr = "تأكيد تسجيل دفعة دين",
                    summaryLines = listOf(
                        "الطرف: ${action.partyName}",
                        "مبلغ الدفعة: ${ArabicFormatters.formatMoney(action.amount, cur)}"
                    ),
                    impactWarningAr = "سيتم تحديث الذمة المالية ورصيد الصندوق بعد التأكيد.",
                    originalTranscript = transcript
                )
                VoiceEvaluationResult.NeedsConfirmation(
                    confirmation = confirmation,
                    replyText = "هل تؤكد تسجيل دفعة بمبلغ ${ArabicFormatters.formatMoney(action.amount, cur)} لـ ${action.partyName}؟"
                )
            }

            is VoiceCommandAction.CreateOrUpdateParty -> {
                denyIfAuditorOrMissing(true, "إضافة عميل أو مورد")?.let { return it }
                val kind = if (action.partyType == PartyType.SUPPLIER) "مورد" else "زبون"
                val confirmation = PendingVoiceConfirmation(
                    action = action,
                    titleAr = "تأكيد إضافة $kind جديد",
                    summaryLines = listOf(
                        "الاسم: ${action.name}",
                        "الهاتف: ${action.phone.ifBlank { "غير محدد" }}"
                    ),
                    originalTranscript = transcript
                )
                VoiceEvaluationResult.NeedsConfirmation(
                    confirmation = confirmation,
                    replyText = "هل تؤكد حفظ $kind «${action.name}»؟"
                )
            }

            is VoiceCommandAction.CancelOrReturnInvoice -> {
                denyIfAuditorOrMissing(staff.canCancelInvoices || isOwner, "إلغاء أو إرجاع الفواتير")?.let { return it }
                val confirmation = PendingVoiceConfirmation(
                    action = action,
                    titleAr = "تأكيد إلغاء الفاتورة ${action.invoiceNumber}",
                    summaryLines = listOf(
                        "رقم الفاتورة: ${action.invoiceNumber}",
                        "السبب: ${action.reason}"
                    ),
                    impactWarningAr = "تحذير محاسبي: سيتم إنشاء قيد عكسي وإعادة الكميات إلى المخزون عند التأكيد.",
                    originalTranscript = transcript
                )
                VoiceEvaluationResult.NeedsConfirmation(
                    confirmation = confirmation,
                    replyText = "تنبيه حساس: هل تؤكد إلغاء الفاتورة رقم ${action.invoiceNumber} وإرجاع كمياتها للمخزون؟"
                )
            }
        }
    }

    suspend fun executeConfirmedAction(
        confirmation: PendingVoiceConfirmation,
        state: MamoMainUiState,
        staff: StaffUserEntity,
        repo: AccountingRepository,
        onPostSale: (
            lines: List<InvoiceLineDraft>,
            paymentMethod: String,
            paidAmount: Double,
            partyId: Long?,
            customerName: String,
            notes: String
        ) -> Unit,
        onPostPurchase: (
            lines: List<InvoiceLineDraft>,
            paymentMethod: String,
            paidAmount: Double,
            partyId: Long?,
            supplierName: String,
            notes: String
        ) -> Unit
    ): Result<String> {
        val cur = state.settings.currencySymbol
        val action = confirmation.action
        return runCatching {
            val resultMessage = when (action) {
                is VoiceCommandAction.CreateSaleInvoice -> {
                    val drafts = action.items.mapNotNull { line ->
                        val prod = state.products.firstOrNull { it.id == line.matchedProductId } ?: return@mapNotNull null
                        val price = line.unitPrice ?: prod.sellingPrice
                        InvoiceLineDraft(
                            productId = prod.id,
                            productName = prod.name,
                            quantity = line.quantity,
                            unitPrice = price,
                            availableStock = prod.quantity,
                            currentCost = prod.averageCost,
                            unitName = line.unitName,
                            minSellingPrice = prod.minSellingPrice
                        )
                    }
                    if (drafts.isEmpty()) error("لا توجد أصناف مطابقة للفاتورة")
                    val total = drafts.sumOf { it.quantity * it.unitPrice }
                    val paid = action.paidAmount ?: if (action.paymentMethod == "CASH") total else 0.0
                    onPostSale(drafts, action.paymentMethod, paid, action.partyId, action.customerName, action.notes)
                    "تم اعتماد فاتورة البيع للزبون ${action.customerName} بإجمالي ${ArabicFormatters.formatMoney(total, cur)}."
                }
                is VoiceCommandAction.CreatePurchaseInvoice -> {
                    val drafts = action.items.mapNotNull { line ->
                        val prod = state.products.firstOrNull { it.id == line.matchedProductId } ?: return@mapNotNull null
                        val cost = line.unitPrice ?: prod.averageCost
                        InvoiceLineDraft(
                            productId = prod.id,
                            productName = prod.name,
                            quantity = line.quantity,
                            unitPrice = cost,
                            availableStock = prod.quantity,
                            currentCost = prod.averageCost,
                            unitName = line.unitName
                        )
                    }
                    if (drafts.isEmpty()) error("لا توجد أصناف مطابقة لفاتورة الشراء")
                    val total = drafts.sumOf { it.quantity * it.unitPrice }
                    val paid = action.paidAmount ?: if (action.paymentMethod == "CASH") total else 0.0
                    onPostPurchase(drafts, action.paymentMethod, paid, action.partyId, action.supplierName, action.notes)
                    "تم اعتماد فاتورة الشراء من ${action.supplierName} بإجمالي ${ArabicFormatters.formatMoney(total, cur)}."
                }
                is VoiceCommandAction.CreateOrUpdateProduct -> {
                    repo.saveProduct(
                        productId = action.existingProductId,
                        name = action.name,
                        category = action.category,
                        barcode = "",
                        costPrice = action.costPrice,
                        sellingPrice = action.sellingPrice,
                        quantity = action.quantity,
                        minStockLevel = action.minStockLevel,
                        actingStaff = staff,
                        baseUnit = action.baseUnit
                    )
                    "تم حفظ الصنف «${action.name}» بنجاح في قاعدة البيانات."
                }
                is VoiceCommandAction.AdjustProductStock -> {
                    repo.adjustProductStock(action.productId, action.newQuantity, action.reason, staff)
                    "تم تعديل كمية «${action.productName}» إلى ${ArabicFormatters.formatNumber(action.newQuantity)}."
                }
                is VoiceCommandAction.RecordExpense -> {
                    repo.recordExpense(
                        category = action.category,
                        amount = action.amount,
                        description = action.description,
                        paymentMethod = action.paymentMethod,
                        expenseDateMs = System.currentTimeMillis(),
                        actingStaff = staff
                    )
                    "تم تسجيل مصروف «${action.category}» بمبلغ ${ArabicFormatters.formatMoney(action.amount, cur)}."
                }
                is VoiceCommandAction.RecordCashMovement -> {
                    repo.recordCashMovement(action.txType, action.amount, action.description, staff)
                    "تم تنفيذ حركة الصندوق بمبلغ ${ArabicFormatters.formatMoney(action.amount, cur)}."
                }
                is VoiceCommandAction.RecordDebtPayment -> {
                    repo.recordDebtPayment(action.partyId, action.amount, action.notes, staff)
                    "تم تسجيل دفعة بمبلغ ${ArabicFormatters.formatMoney(action.amount, cur)} للطرف ${action.partyName}."
                }
                is VoiceCommandAction.CreateOrUpdateParty -> {
                    repo.saveParty(null, action.partyType, action.name, action.phone, staff, action.address)
                    "تم حفظ ${if (action.partyType == PartyType.SUPPLIER) "المورد" else "الزبون"} «${action.name}»."
                }
                is VoiceCommandAction.CancelOrReturnInvoice -> {
                    repo.cancelInvoice(action.invoiceId, action.reason, staff)
                    "تم إلغاء الفاتورة رقم ${action.invoiceNumber} وإرجاع الكميات للمخزون."
                }
                else -> "تم تنفيذ العملية."
            }

            runCatching {
                repo.dao.insertAuditLog(
                    AuditLogEntity(
                        action = "VOICE_COMMAND_EXECUTED",
                        entityType = "OfflineVoiceAssistant",
                        entityId = confirmation.id.toString(),
                        details = "${confirmation.titleAr} | الأمر الصوتي: ${confirmation.originalTranscript.take(120)}",
                        staffName = staff.name
                    )
                )
            }

            resultMessage
        }
    }
}
