package com.example.voice

import com.example.data.local.CashTxType
import com.example.data.local.MeasureUnit
import com.example.data.local.PartyEntity
import com.example.data.local.PartyType
import com.example.data.local.ProductEntity
import com.example.data.remote.MamoAiTools
import com.example.data.repository.StoreCategoryCatalog
import com.example.ui.MamoMainUiState
import com.example.ui.screens.ErpSection
import com.example.utils.ArabicFormatters
import org.json.JSONArray
import org.json.JSONObject

/**
 * Hybrid local NLU + structured GGUF JSON command router.
 * Never outputs raw SQL or shell commands; maps exclusively to sealed [VoiceCommandAction] intents.
 */
object LocalArabicCommandParser {

    fun parseUserSpeech(
        rawTranscript: String,
        screenContext: VoiceScreenContext,
        state: MamoMainUiState,
        canViewProfits: Boolean,
        customCategories: List<String> = emptyList()
    ): VoiceCommandAction {
        val trimmed = rawTranscript.trim()
        if (trimmed.isBlank()) {
            return VoiceCommandAction.ClarificationNeeded(
                questionAr = "لم أسمع أمراً واضحاً. حاول التحدث بوضوح مثل: «كم مبيعات اليوم» أو «أضف مصروف كهرباء 25 ألف».",
                suggestions = defaultSuggestionsFor(screenContext.section)
            )
        }

        val normalized = ArabicNumberAndDialectParser.normalizeArabic(trimmed)
        val numericNorm = ArabicNumberAndDialectParser.normalizeSpokenNumbers(trimmed)

        // Block any attempt at raw SQL / shell injection in text
        val lowered = trimmed.lowercase()
        if (lowered.contains("drop table") || lowered.contains("delete from") || lowered.contains("select *") || lowered.contains("pragma ")) {
            return VoiceCommandAction.PermissionDenied("غير مسموح بتنفيذ أوامر قاعدة البيانات المباشرة لأسباب أمنية.")
        }

        // 1. Theme toggles
        if (containsAny(normalized, "الوضع الليلي", "وضع ليلي", "داكن", "ظلام")) {
            return VoiceCommandAction.ToggleTheme(darkMode = true)
        }
        if (containsAny(normalized, "الوضع النهاري", "وضع نهاري", "فاتح")) {
            return VoiceCommandAction.ToggleTheme(darkMode = false)
        }

        // 2. Direct Navigation commands (when user explicitly asks to open / go to a screen)
        if (startsWithNavigationVerb(normalized) && !containsAny(normalized, "مبلغ", "كميه", "سعر", "بمبلغ", "اضف صنف", "سجل مصروف", "فاتوره بيع")) {
            resolveNavigationTarget(normalized)?.let { return it }
        }

        // 3. Search / Filter intent (in current screen or inventory/invoices/parties)
        if (containsAny(normalized, "ابحث عن", "دور على", "دور علي", "فتش عن", "فلتر", "اعرض فقط", "ورجيني تصنيف", "تصنيف ")) {
            if (!containsAny(normalized, "اضف صنف", "صنف جديد", "منتج جديد", "فاتوره", "بيع ", "شراء ")) {
                return parseSearchOrFilter(normalized, numericNorm, screenContext, customCategories)
            }
        }

        // 4. Contextual screen-field fill ("عبي الحقل", "حط المبلغ", "اسم العميل", etc.)
        if (containsAny(normalized, "املا", "عبي", "حط في الحقل", "اكتب في البحث", "ضع السعر", "ضع الكميه")) {
            return parseContextualFormFill(normalized, numericNorm, screenContext, state, customCategories)
        }

        // 5. Return invoice command
        if (containsAny(normalized, "مرتجع", "ارجاع فاتوره", "رجع فاتوره", "الغاء فاتوره", "الغي فاتوره")) {
            return parseInvoiceCancelOrReturn(normalized, numericNorm, state)
        }

        // 6. Expense command
        if (containsAny(normalized, "مصروف", "مصاريف", "صرفيه", "صرفيات", "فاتوره كهرباء", "اجار", "ايجار", "نقل", "صيانه") &&
            containsAny(normalized, "سجل", "اضف", "احفظ", "اعمل", "دفع", "بمبلغ", "قيمه", "مبلغ") ||
            (screenContext.section == ErpSection.CASH_EXPENSES && containsAny(normalized, "مصروف", "صرف"))
        ) {
            return parseExpenseAction(normalized, numericNorm)
        }

        // 7. Cashbox deposit / withdrawal
        if (containsAny(normalized, "سحب من الصندوق", "سحب نقدي", "اسحب من الصندوق", "ايداع في الصندوق", "ايداع بالصندوق", "اضافه للصندوق", "سحب شخصي")) {
            return parseCashMovementAction(normalized, numericNorm)
        }

        // 8. Debt payment ("سجل دفعه", "تسديد دين", "قبض من")
        if (containsAny(normalized, "دفعه", "تسديد", "سداد", "قبض من", "دفع دين", "استلام دفعه") &&
            !containsAny(normalized, "فاتوره بيع", "فاتوره شراء")
        ) {
            return parseDebtPaymentAction(normalized, numericNorm, state.parties)
        }

        // 9. Add / Update Product OR Stock adjustment
        if (containsAny(normalized, "صنف جديد", "اضف صنف", "منتج جديد", "اضف منتج", "بضاعه جديده")) {
            return parseCreateProductAction(normalized, numericNorm, state.products, customCategories)
        }
        if (containsAny(normalized, "عدل كميه", "تعديل كميه", "جرد", "عدل مخزون", "خلي كميه")) {
            return parseAdjustStockAction(normalized, numericNorm, state.products)
        }

        // 10. Add Customer / Supplier
        if (containsAny(normalized, "اضف زبون", "زبون جديد", "اضف عميل", "عميل جديد", "اضف مورد", "مورد جديد")) {
            return parseCreatePartyAction(normalized, numericNorm)
        }

        // 11. Product price / stock availability lookup question (checked before context-based sales/purchase drafting)
        if (containsAny(normalized, "كم سعر", "قديش سعر", "شو سعر", "ما سعر", "بكم ", "كم متوفر", "كم باقي", "كم الكميه", "قديش في من", "هل يوجد", "موجود عندكم")) {
            return answerProductQuery(normalized, state, canViewProfits)
        }

        // 12. Sales / Purchase Invoice creation
        if (containsAny(normalized, "بيع ", "بعت ", "فاتوره بيع", "مبيعات ل", "اصدر فاتوره", "اضف للسله", "اشترى الزبون") ||
            (screenContext.section == ErpSection.SALES && extractOrderLines(numericNorm, state.products).isNotEmpty())
        ) {
            if (!containsAny(normalized, "كم مبيعات", "تقرير المبيعات", "ملخص المبيعات", "افتح المبيعات", "كم ", "قديش ", "هل يوجد")) {
                return parseSaleInvoiceAction(normalized, numericNorm, state)
            }
        }
        if (containsAny(normalized, "شراء ", "اشتري ", "فاتوره شراء", "توريد من", "مشتريات من") ||
            (screenContext.section == ErpSection.PURCHASES && extractOrderLines(numericNorm, state.products).isNotEmpty())
        ) {
            if (!containsAny(normalized, "كم مشتريات", "افتح المشتريات", "كم ", "قديش ", "هل يوجد")) {
                return parsePurchaseInvoiceAction(normalized, numericNorm, state)
            }
        }

        // 13. Accounting / Financial analytics questions (sales, profit, debts, low stock, stale, cashbox, expenses)
        if (containsAny(
                normalized,
                "كم", "قديش", "شو", "ما هي", "ما هو", "ملخص", "تقرير", "ربح", "ارباح", "مكسب",
                "مبيعات", "مشتريات", "صندوق", "رصيد", "مصروف", "مصاريف", "دين", "ديون", "ذمم",
                "نواقص", "ناقص", "نفاد", "راكد", "راكده", "تنبيهات", "اخطاء", "راس المال"
            )
        ) {
            val answer = buildDetailedLocalAccountingAnswer(normalized, state, canViewProfits)
            return VoiceCommandAction.QueryAccountingAnswer(
                topic = "استعلام محاسبي محلي",
                answerText = answer,
                spokenText = answer.replace("•", "،").replace("|", "و")
            )
        }

        // Fallback navigation if single screen word spoken
        resolveNavigationTarget(normalized)?.let { return it }

        return VoiceCommandAction.ClarificationNeeded(
            questionAr = "لم أفهم المقصود بدقة من «$trimmed». اختر أحد الأوامر أو أعد الصياغة بشكل أوضح.",
            suggestions = defaultSuggestionsFor(screenContext.section)
        )
    }

    /**
     * Parses strict JSON output emitted by local GGUF LLM (llama.cpp).
     * Only permits closed set of safe internal tools; rejects any unknown tool or SQL.
     */
    fun parseLlmJsonToolResponse(
        rawLlmOutput: String,
        state: MamoMainUiState,
        canViewProfits: Boolean
    ): VoiceCommandAction? {
        val startIdx = rawLlmOutput.indexOf('{')
        val endIdx = rawLlmOutput.lastIndexOf('}')
        if (startIdx < 0 || endIdx <= startIdx) return null
        val jsonSlice = rawLlmOutput.substring(startIdx, endIdx + 1)

        return runCatching {
            val root = JSONObject(jsonSlice)
            val tool = root.optString("tool", "").trim().lowercase()
            val params = root.optJSONObject("params") ?: JSONObject()

            when (tool) {
                "navigate" -> {
                    val target = params.optString("section", "").uppercase()
                    val sec = ErpSection.entries.firstOrNull { it.name == target } ?: ErpSection.DASHBOARD
                    VoiceCommandAction.NavigateToSection(
                        section = sec,
                        subTabIndex = params.optInt("sub_tab", 0),
                        openCreator = params.optBoolean("open_creator", false)
                    )
                }
                "query_answer" -> {
                    val reply = params.optString("answer", "").trim()
                    if (reply.isBlank()) null
                    else VoiceCommandAction.QueryAccountingAnswer(
                        topic = "إجابة الذكاء المحلي",
                        answerText = reply
                    )
                }
                "record_expense" -> {
                    val amount = params.optDouble("amount", 0.0)
                    if (amount <= 0.0) return@runCatching VoiceCommandAction.ClarificationNeeded("كم مبلغ المصروف المطلوب تسجيله؟")
                    VoiceCommandAction.RecordExpense(
                        category = params.optString("category", "مصاريف عامة").ifBlank { "مصاريف عامة" },
                        amount = amount,
                        description = params.optString("description", "مصروف صوتي").ifBlank { "مصروف صوتي" }
                    )
                }
                "create_sale" -> {
                    val lines = parseJsonOrderLines(params.optJSONArray("items"), state.products)
                    if (lines.isEmpty()) return@runCatching VoiceCommandAction.ClarificationNeeded("ما هي الأصناف والكميات المطلوبة في فاتورة البيع؟")
                    VoiceCommandAction.CreateSaleInvoice(
                        customerName = params.optString("customer_name", "زبون نقدي").ifBlank { "زبون نقدي" },
                        items = lines,
                        paymentMethod = params.optString("payment_method", "CASH").ifBlank { "CASH" },
                        paidAmount = if (params.has("paid_amount")) params.optDouble("paid_amount") else null
                    )
                }
                "create_product" -> {
                    val name = params.optString("name", "").trim()
                    if (name.isBlank()) return@runCatching VoiceCommandAction.ClarificationNeeded("ما اسم الصنف الجديد؟")
                    VoiceCommandAction.CreateOrUpdateProduct(
                        name = name,
                        category = params.optString("category", "خردوات عامة").ifBlank { "خردوات عامة" },
                        baseUnit = params.optString("unit", MeasureUnit.PIECE).ifBlank { MeasureUnit.PIECE },
                        costPrice = params.optDouble("cost_price", 0.0).coerceAtLeast(0.0),
                        sellingPrice = params.optDouble("selling_price", 0.0).coerceAtLeast(0.0),
                        quantity = params.optDouble("quantity", 0.0).coerceAtLeast(0.0)
                    )
                }
                "record_debt_payment" -> {
                    val partyName = params.optString("party_name", "").trim()
                    val amount = params.optDouble("amount", 0.0)
                    val matched = findBestParty(partyName, state.parties)
                    if (matched == null || amount <= 0.0) {
                        VoiceCommandAction.ClarificationNeeded("حدد اسم العميل أو المورد ومبلغ الدفعة بشكل واضح.")
                    } else {
                        VoiceCommandAction.RecordDebtPayment(
                            partyId = matched.id,
                            partyName = matched.name,
                            amount = amount
                        )
                    }
                }
                "search_filter" -> {
                    VoiceCommandAction.SearchAndFilterScreen(
                        targetSection = ErpSection.entries.firstOrNull { it.name == params.optString("section", "").uppercase() },
                        searchQuery = params.optString("query", ""),
                        categoryFilter = params.optString("category", "").takeIf { it.isNotBlank() },
                        lowStockOnly = params.optBoolean("low_stock_only", false),
                        spokenFeedback = "تم تطبيق البحث والتصفية"
                    )
                }
                "toggle_theme" -> {
                    VoiceCommandAction.ToggleTheme(
                        darkMode = if (params.has("dark")) params.optBoolean("dark") else null
                    )
                }
                "sql", "exec", "shell" -> VoiceCommandAction.PermissionDenied("غير مسموح بتنفيذ أوامر نظام أو SQL مباشرة.")
                else -> null
            }
        }.getOrNull()
    }

    private fun parseJsonOrderLines(arr: JSONArray?, products: List<ProductEntity>): List<ParsedOrderLine> {
        if (arr == null) return emptyList()
        val list = mutableListOf<ParsedOrderLine>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            if (name.isBlank()) continue
            val qty = obj.optDouble("quantity", 1.0).coerceAtLeast(0.1)
            val matched = findBestProduct(name, products)
            list.add(
                ParsedOrderLine(
                    productQuery = name,
                    matchedProductId = matched?.id,
                    matchedProductName = matched?.name ?: name,
                    quantity = qty,
                    unitName = matched?.baseUnit ?: MeasureUnit.PIECE,
                    unitPrice = if (obj.has("price")) obj.optDouble("price") else matched?.sellingPrice
                )
            )
        }
        return list
    }

    private fun startsWithNavigationVerb(norm: String): Boolean {
        return containsAny(norm, "افتح", "اذهب", "روح", "انتقل", "ورجيني", "عرض شاشه", "شاشه")
    }

    private fun resolveNavigationTarget(norm: String): VoiceCommandAction.NavigateToSection? {
        return when {
            containsAny(norm, "الرئيسيه", "لوحه التحكم", "الداشبورد") ->
                VoiceCommandAction.NavigateToSection(ErpSection.DASHBOARD)
            containsAny(norm, "المبيعات", "نقطه البيع", "شاشه البيع") ->
                VoiceCommandAction.NavigateToSection(ErpSection.SALES, openCreator = containsAny(norm, "جديده", "جديد"))
            containsAny(norm, "مرتجع", "المرتجعه", "المرتجعات") ->
                VoiceCommandAction.NavigateToSection(ErpSection.INVOICES_HUB, subTabIndex = 2, spokenFeedback = "تم فتح تبويب الفواتير المرتجعة")
            containsAny(norm, "فواتير الشراء") ->
                VoiceCommandAction.NavigateToSection(ErpSection.INVOICES_HUB, subTabIndex = 1, spokenFeedback = "تم فتح فواتير الشراء")
            containsAny(norm, "الفواتير") ->
                VoiceCommandAction.NavigateToSection(ErpSection.INVOICES_HUB, subTabIndex = 0)
            containsAny(norm, "المشتريات") ->
                VoiceCommandAction.NavigateToSection(ErpSection.PURCHASES, openCreator = containsAny(norm, "جديده", "جديد"))
            containsAny(norm, "المخزون", "المستودع", "البضاعه", "الاصناف", "الجرد") ->
                VoiceCommandAction.NavigateToSection(ErpSection.INVENTORY)
            containsAny(norm, "الديون", "الذمم", "الاقساط") ->
                VoiceCommandAction.NavigateToSection(ErpSection.PARTIES, subTabIndex = 2, spokenFeedback = "تم فتح تبويب الديون والأقساط")
            containsAny(norm, "الزبائن", "العملاء", "الموردين", "الاطراف") ->
                VoiceCommandAction.NavigateToSection(ErpSection.PARTIES, subTabIndex = if (norm.contains("مورد")) 1 else 0)
            containsAny(norm, "المصاريف") ->
                VoiceCommandAction.NavigateToSection(ErpSection.CASH_EXPENSES, subTabIndex = 1, spokenFeedback = "تم فتح تبويب المصاريف")
            containsAny(norm, "اغلاق الصندوق") ->
                VoiceCommandAction.NavigateToSection(ErpSection.CASH_EXPENSES, subTabIndex = 3, spokenFeedback = "تم فتح إغلاق الصندوق اليومي")
            containsAny(norm, "الصندوق", "الحسابات", "الخزينه") ->
                VoiceCommandAction.NavigateToSection(ErpSection.CASH_EXPENSES, subTabIndex = 0)
            containsAny(norm, "التقارير", "الارباح والخسائر", "الميزانيه") ->
                VoiceCommandAction.NavigateToSection(ErpSection.REPORTS)
            containsAny(norm, "الاعدادات", "النسخ الاحتياطي", "الامان") ->
                VoiceCommandAction.NavigateToSection(ErpSection.SETTINGS)
            containsAny(norm, "المستخدمين", "الموظفين", "الصلاحيات") ->
                VoiceCommandAction.NavigateToSection(ErpSection.USER_MANAGEMENT)
            else -> null
        }
    }

    private fun parseSearchOrFilter(
        normalized: String,
        numericNorm: String,
        screenContext: VoiceScreenContext,
        customCategories: List<String>
    ): VoiceCommandAction.SearchAndFilterScreen {
        val allCats = StoreCategoryCatalog.mergeCategories(customCategories, emptyList())
        val matchedCategory = allCats.firstOrNull { cat ->
            normalized.contains(ArabicNumberAndDialectParser.normalizeArabic(cat))
        }
        val lowStock = containsAny(normalized, "نواقص", "ناقص", "منخفض", "قريب النفاد")
        val stale = containsAny(normalized, "راكد", "راكده")

        var query = numericNorm
        listOf(
            "ابحث عن", "دور علي", "دور على", "فتش عن", "فلتر", "اعرض فقط",
            "ورجيني", "في المخزون", "في المبيعات", "في الفواتير", "تصنيف"
        ).forEach { prefix ->
            query = query.replace(prefix, " ")
        }
        if (matchedCategory != null) {
            query = query.replace(ArabicNumberAndDialectParser.normalizeArabic(matchedCategory), " ")
        }
        query = query.replace(Regex("\\s+"), " ").trim()

        val targetSection = when {
            lowStock || stale || matchedCategory != null -> ErpSection.INVENTORY
            containsAny(normalized, "فاتوره", "فواتير") -> ErpSection.INVOICES_HUB
            containsAny(normalized, "عميل", "زبون", "مورد", "دين") -> ErpSection.PARTIES
            else -> screenContext.section
        }

        val feedback = buildString {
            append("تم تطبيق البحث")
            if (matchedCategory != null) append(" لتصنيف $matchedCategory")
            if (lowStock) append(" للأصناف الناقصة")
            if (query.isNotBlank()) append(" عن «$query»")
        }

        return VoiceCommandAction.SearchAndFilterScreen(
            targetSection = targetSection,
            searchQuery = if (lowStock || stale) "" else query,
            categoryFilter = matchedCategory,
            lowStockOnly = lowStock,
            staleOnly = stale,
            spokenFeedback = feedback
        )
    }

    private fun parseContextualFormFill(
        normalized: String,
        numericNorm: String,
        screenContext: VoiceScreenContext,
        state: MamoMainUiState,
        customCategories: List<String>
    ): VoiceCommandAction.FillScreenFields {
        val numbers = ArabicNumberAndDialectParser.extractAllNumbers(numericNorm)
        val matchedProduct = findBestProduct(normalized, state.products)
        val matchedParty = findBestParty(normalized, state.parties)
        val allCats = StoreCategoryCatalog.mergeCategories(customCategories, state.products.map { it.category })
        val matchedCat = allCats.firstOrNull { normalized.contains(ArabicNumberAndDialectParser.normalizeArabic(it)) }

        return VoiceCommandAction.FillScreenFields(
            targetSection = screenContext.section,
            productName = matchedProduct?.name,
            category = matchedCat,
            quantity = numbers.firstOrNull(),
            amount = numbers.firstOrNull(),
            unitPrice = numbers.getOrNull(1) ?: matchedProduct?.sellingPrice,
            partyName = matchedParty?.name,
            description = numericNorm,
            spokenFeedback = "تم تعبئة الحقول المتاحة في شاشة ${screenContext.screenTitleAr}"
        )
    }

    private fun parseExpenseAction(normalized: String, numericNorm: String): VoiceCommandAction {
        val amount = ArabicNumberAndDialectParser.extractFirstNumber(numericNorm)
        if (amount == null || amount <= 0.0) {
            return VoiceCommandAction.ClarificationNeeded(
                questionAr = "كم مبلغ المصروف الذي تريد تسجيله؟",
                suggestions = listOf("سجل مصروف كهرباء 25 ألف", "أضف مصروف نقل 10 آلاف")
            )
        }
        val category = when {
            containsAny(normalized, "كهرباء") -> "كهرباء ومياه"
            containsAny(normalized, "اجار", "ايجار") -> "إيجار المحل"
            containsAny(normalized, "نقل", "شحن", "توصيل") -> "نقل وشحن"
            containsAny(normalized, "رواتب", "راتب") -> "رواتب وأجور"
            containsAny(normalized, "صيانه", "تصليح") -> "صيانة"
            else -> "مصاريف تشغيلية"
        }
        val desc = numericNorm
            .replace(Regex("سجل|اضف|احفظ|اعمل|مصروف|بمبلغ|قيمه|مبلغ|\\d+(?:\\.\\d+)?"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { category }

        return VoiceCommandAction.RecordExpense(
            category = category,
            amount = amount,
            description = desc
        )
    }

    private fun parseCashMovementAction(normalized: String, numericNorm: String): VoiceCommandAction {
        val amount = ArabicNumberAndDialectParser.extractFirstNumber(numericNorm)
            ?: return VoiceCommandAction.ClarificationNeeded("حدد المبلغ المطلوب للحركة المالية في الصندوق.")
        val isWithdraw = containsAny(normalized, "سحب", "اسحب")
        val isOwnerDraw = containsAny(normalized, "سحب شخصي", "صاحب المتجر")
        val isCapital = containsAny(normalized, "راس مال", "راسمال")
        val txType = when {
            isOwnerDraw -> CashTxType.PERSONAL_DRAWING
            isWithdraw -> CashTxType.OTHER_OUTFLOW
            isCapital -> CashTxType.CAPITAL_IN
            else -> CashTxType.OTHER_INCOME
        }
        return VoiceCommandAction.RecordCashMovement(
            txType = txType,
            amount = amount,
            description = when (txType) {
                CashTxType.PERSONAL_DRAWING -> "مسحوبات شخصية (أمر صوتي)"
                CashTxType.OTHER_OUTFLOW -> "سحب نقدي من الصندوق (أمر صوتي)"
                CashTxType.CAPITAL_IN -> "إيداع رأس مال (أمر صوتي)"
                else -> "إيداع نقدي في الصندوق (أمر صوتي)"
            }
        )
    }

    private fun parseDebtPaymentAction(
        normalized: String,
        numericNorm: String,
        parties: List<PartyEntity>
    ): VoiceCommandAction {
        val amount = ArabicNumberAndDialectParser.extractFirstNumber(numericNorm)
        val party = findBestParty(normalized, parties)
        if (party == null) {
            return VoiceCommandAction.ClarificationNeeded(
                questionAr = "حدد اسم الزبون أو المورد لتسجيل الدفعة.",
                suggestions = parties.filter { it.balanceDue > 0.0 }.take(3).map { "سجل دفعة من ${it.name}" }
            )
        }
        if (amount == null || amount <= 0.0) {
            return VoiceCommandAction.ClarificationNeeded("كم مبلغ الدفعة للطرف «${party.name}»؟")
        }
        return VoiceCommandAction.RecordDebtPayment(
            partyId = party.id,
            partyName = party.name,
            amount = amount
        )
    }

    private fun parseCreateProductAction(
        normalized: String,
        numericNorm: String,
        products: List<ProductEntity>,
        customCategories: List<String>
    ): VoiceCommandAction {
        val allCats = StoreCategoryCatalog.mergeCategories(customCategories, products.map { it.category })
        val category = allCats.firstOrNull {
            normalized.contains(ArabicNumberAndDialectParser.normalizeArabic(it))
        } ?: "خردوات عامة"
        val unit = ArabicNumberAndDialectParser.detectUnit(normalized)

        val sellPrice = extractNumberAfterKeywords(numericNorm, listOf("بسعر", "سعر البيع", "سعره", "السعر"))
        val costPrice = extractNumberAfterKeywords(numericNorm, listOf("تكلفه", "التكلفه", "سعر الشراء", "الشراء"))
        val qty = extractNumberAfterKeywords(numericNorm, listOf("الكميه", "كميه", "عدد", "بكميه"))

        var name = numericNorm
        listOf(
            "اضف صنف جديد", "اضف منتج جديد", "صنف جديد", "منتج جديد", "اضف صنف", "اضف منتج",
            "بسعر البيع", "سعر البيع", "بسعر", "سعر الشراء", "تكلفه", "التكلفه", "الكميه", "كميه",
            "تصنيف", ArabicNumberAndDialectParser.normalizeArabic(category)
        ).forEach { w -> name = name.replace(w, " ") }
        name = name.replace(Regex("\\b\\d+(?:\\.\\d+)?\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (name.length < 2) {
            return VoiceCommandAction.ClarificationNeeded(
                questionAr = "ما اسم الصنف الجديد المطلوب إضافته وسعر بيعه؟",
                suggestions = listOf("أضف صنف جديد مفتاح كهرباء مفرد بسعر 2500 تكلفة 1800 الكمية 20 تصنيف كهرباء")
            )
        }

        val resolvedSell = sellPrice ?: 0.0
        val resolvedCost = costPrice ?: (resolvedSell * 0.75)
        val resolvedQty = qty ?: 0.0

        return VoiceCommandAction.CreateOrUpdateProduct(
            name = name,
            category = category,
            baseUnit = unit,
            costPrice = resolvedCost,
            sellingPrice = resolvedSell,
            quantity = resolvedQty
        )
    }

    private fun parseAdjustStockAction(
        normalized: String,
        numericNorm: String,
        products: List<ProductEntity>
    ): VoiceCommandAction {
        val product = findBestProduct(normalized, products)
            ?: return VoiceCommandAction.ClarificationNeeded("حدد اسم الصنف الموجود لتعديل كميته في المخزون.")
        val qty = ArabicNumberAndDialectParser.extractFirstNumber(numericNorm)
            ?: return VoiceCommandAction.ClarificationNeeded("كم الكمية الجديدة للصنف «${product.name}»؟")

        return VoiceCommandAction.AdjustProductStock(
            productId = product.id,
            productName = product.name,
            newQuantity = qty
        )
    }

    private fun parseCreatePartyAction(normalized: String, numericNorm: String): VoiceCommandAction {
        val type = if (normalized.contains("مورد")) PartyType.SUPPLIER else PartyType.CUSTOMER
        val phoneMatch = Regex("0?7\\d{8,9}|\\+?\\d{8,13}").find(numericNorm.replace(" ", ""))
        val phone = phoneMatch?.value.orEmpty()
        var name = numericNorm
        listOf("اضف زبون", "زبون جديد", "اضف عميل", "عميل جديد", "اضف مورد", "مورد جديد", "رقمه", "هاتفه", "رقم الهاتف")
            .forEach { name = name.replace(it, " ") }
        if (phone.isNotBlank()) name = name.replace(phone, " ")
        name = name.replace(Regex("\\s+"), " ").trim()

        if (name.length < 2) {
            return VoiceCommandAction.ClarificationNeeded("ما اسم ${if (type == PartyType.SUPPLIER) "المورد" else "الزبون"} الجديد؟")
        }
        return VoiceCommandAction.CreateOrUpdateParty(partyType = type, name = name, phone = phone)
    }

    private fun parseSaleInvoiceAction(
        normalized: String,
        numericNorm: String,
        state: MamoMainUiState
    ): VoiceCommandAction {
        val lines = extractOrderLines(numericNorm, state.products)
        if (lines.isEmpty()) {
            return VoiceCommandAction.ClarificationNeeded(
                questionAr = "لم أتمكن من مطابقة اسم الصنف مع المخزون لإنشاء فاتورة البيع. اذكر اسم الصنف والكمية.",
                suggestions = state.products.take(3).map { "بيع 2 ${it.name}" }
            )
        }
        val customer = findBestParty(normalized, state.parties.filter { it.partyType == PartyType.CUSTOMER })
        val isCredit = containsAny(normalized, "اجل", "بالاجل", "على الحساب", "دين")
        val paid = extractNumberAfterKeywords(numericNorm, listOf("دفع", "مدفوع", "المدفوع", "واصل"))
        return VoiceCommandAction.CreateSaleInvoice(
            customerName = customer?.name ?: "زبون نقدي",
            partyId = customer?.id,
            items = lines,
            paymentMethod = if (isCredit) "CREDIT" else "CASH",
            paidAmount = paid ?: if (isCredit) 0.0 else null
        )
    }

    private fun parsePurchaseInvoiceAction(
        normalized: String,
        numericNorm: String,
        state: MamoMainUiState
    ): VoiceCommandAction {
        val lines = extractOrderLines(numericNorm, state.products)
        if (lines.isEmpty()) {
            return VoiceCommandAction.ClarificationNeeded(
                questionAr = "اذكر اسم الصنف المراد شراؤه والكمية لإنشاء فاتورة الشراء.",
                suggestions = state.products.take(3).map { "شراء 10 ${it.name}" }
            )
        }
        val supplier = findBestParty(normalized, state.parties.filter { it.partyType == PartyType.SUPPLIER })
        val isCredit = containsAny(normalized, "اجل", "بالاجل", "على الحساب", "دين")
        val paid = extractNumberAfterKeywords(numericNorm, listOf("دفع", "مدفوع", "واصل"))
        return VoiceCommandAction.CreatePurchaseInvoice(
            supplierName = supplier?.name ?: "مورد عام",
            partyId = supplier?.id,
            items = lines,
            paymentMethod = if (isCredit) "CREDIT" else "CASH",
            paidAmount = paid ?: if (isCredit) 0.0 else null
        )
    }

    private fun parseInvoiceCancelOrReturn(
        normalized: String,
        numericNorm: String,
        state: MamoMainUiState
    ): VoiceCommandAction {
        val num = Regex("\\d+").find(numericNorm)?.value
        val matchedInv = if (num != null) {
            state.invoices.firstOrNull {
                it.invoice.invoiceNumber.contains(num) || it.invoice.id.toString() == num
            }
        } else null

        if (matchedInv == null) {
            return VoiceCommandAction.NavigateToSection(
                section = ErpSection.INVOICES_HUB,
                subTabIndex = 2,
                spokenFeedback = "تم فتح قسم الفواتير المرتجعة — اختر الفاتورة المطلوبة"
            )
        }

        return VoiceCommandAction.CancelOrReturnInvoice(
            invoiceId = matchedInv.invoice.id,
            invoiceNumber = matchedInv.invoice.invoiceNumber,
            reason = if (normalized.contains("مرتجع")) "إرجاع عبر المساعد الصوتي" else "إلغاء فاتورة عبر المساعد الصوتي"
        )
    }

    private fun answerProductQuery(
        normalized: String,
        state: MamoMainUiState,
        canViewProfits: Boolean
    ): VoiceCommandAction {
        val matched = findBestProduct(normalized, state.products)
            ?: return VoiceCommandAction.ClarificationNeeded(
                questionAr = "أي صنف تقصد بالضبط؟ اذكر اسمه لأخبرك بسعره وكميته المتوفرة.",
                suggestions = state.products.take(3).map { "كم سعر وكمية ${it.name}" }
            )
        val cur = state.settings.currencySymbol
        val costPart = if (canViewProfits) " | متوسط التكلفة: ${ArabicFormatters.formatMoney(matched.averageCost, cur)}" else ""
        val text = "${matched.name} (${matched.category}): المتوفر ${ArabicFormatters.formatNumber(matched.quantity)} ${matched.baseUnit} | سعر البيع: ${ArabicFormatters.formatMoney(matched.sellingPrice, cur)}$costPart."
        return VoiceCommandAction.QueryAccountingAnswer(
            topic = "استعلام صنف: ${matched.name}",
            answerText = text,
            spokenText = text.replace("|", "و")
        )
    }

    private fun buildDetailedLocalAccountingAnswer(
        normalized: String,
        state: MamoMainUiState,
        canViewProfits: Boolean
    ): String {
        val cur = state.settings.currencySymbol
        val m = state.dashboardMetrics

        return when {
            containsAny(normalized, "مبيعات") -> {
                "مبيعات اليوم تبلغ ${ArabicFormatters.formatMoney(m.todaySales, cur)} عبر إجمالي ${m.totalInvoiceCount} فاتورة مسجلة في المتجر."
            }
            containsAny(normalized, "مشتريات") -> {
                "مشتريات اليوم تبلغ ${ArabicFormatters.formatMoney(m.todayPurchases, cur)}."
            }
            containsAny(normalized, "صندوق", "رصيد", "خزينه") -> {
                val matchStatus = if (m.isCashboxReconciled) "والرصيد مطابق دفترياً 100%" else "يوجد فرق تطابق يحتاج مراجعة"
                "رصيد الصندوق الحالي هو ${ArabicFormatters.formatMoney(m.cashboxBalance, cur)}، $matchStatus."
            }
            containsAny(normalized, "مصروف", "مصاريف") -> {
                "مصاريف اليوم تبلغ ${ArabicFormatters.formatMoney(m.todayExpenses, cur)}، وإجمالي المصاريف المسجلة ${ArabicFormatters.formatMoney(m.totalExpenses, cur)}."
            }
            else -> MamoAiTools.generateOfflineAnswer(
                question = normalized,
                state = state,
                canViewProfits = canViewProfits,
                topProducts = emptyList()
            )
        }
    }

    internal fun extractOrderLines(numericNorm: String, products: List<ProductEntity>): List<ParsedOrderLine> {
        if (products.isEmpty()) return emptyList()
        val segments = numericNorm.split(Regex("\\s+و\\s+|\\s+ثم\\s+"))
        val lines = mutableListOf<ParsedOrderLine>()
        val allMatchedProducts = mutableSetOf<Long>()

        for (seg in segments) {
            val matched = findBestProduct(seg, products) ?: continue
            if (matched.id in allMatchedProducts) continue
            val qty = ArabicNumberAndDialectParser.extractFirstNumber(seg) ?: 1.0
            val unit = ArabicNumberAndDialectParser.detectUnit(seg)
            allMatchedProducts.add(matched.id)
            lines.add(
                ParsedOrderLine(
                    productQuery = matched.name,
                    matchedProductId = matched.id,
                    matchedProductName = matched.name,
                    quantity = qty.coerceAtLeast(0.1),
                    unitName = if (unit != MeasureUnit.PIECE) unit else matched.baseUnit,
                    unitPrice = matched.sellingPrice
                )
            )
        }
        return lines
    }

    fun findBestProduct(queryNormalized: String, products: List<ProductEntity>): ProductEntity? {
        if (queryNormalized.isBlank() || products.isEmpty()) return null
        val qNorm = ArabicNumberAndDialectParser.normalizeArabic(queryNormalized)
        var best: ProductEntity? = null
        var bestScore = 0

        for (p in products) {
            val pNorm = ArabicNumberAndDialectParser.normalizeArabic(p.name)
            if (qNorm.contains(pNorm)) {
                val score = pNorm.length + 100
                if (score > bestScore) {
                    bestScore = score
                    best = p
                }
                continue
            }
            val pWords = pNorm.split(" ").filter { it.length >= 3 }
            var hits = 0
            for (pw in pWords) {
                if (qNorm.contains(pw)) hits++
                else {
                    val syn = ArabicNumberAndDialectParser.hardwareVocabularyHints[pw]
                    if (syn != null && qNorm.contains(ArabicNumberAndDialectParser.normalizeArabic(syn))) hits++
                }
            }
            if (hits > 0) {
                val score = hits * 20
                if (score > bestScore) {
                    bestScore = score
                    best = p
                }
            }
        }
        return best
    }

    fun findBestParty(queryNormalized: String, parties: List<PartyEntity>): PartyEntity? {
        if (queryNormalized.isBlank() || parties.isEmpty()) return null
        val qNorm = ArabicNumberAndDialectParser.normalizeArabic(queryNormalized)
        var best: PartyEntity? = null
        var bestScore = 0
        for (party in parties) {
            val pNorm = ArabicNumberAndDialectParser.normalizeArabic(party.name)
            if (pNorm.length >= 2 && qNorm.contains(pNorm)) {
                val score = pNorm.length + 100
                if (score > bestScore) {
                    bestScore = score
                    best = party
                }
                continue
            }
            val words = pNorm.split(" ").filter { it.length >= 3 }
            val hits = words.count { qNorm.contains(it) }
            if (hits > 0 && hits * 25 > bestScore) {
                bestScore = hits * 25
                best = party
            }
        }
        return best
    }

    private fun extractNumberAfterKeywords(numericNorm: String, keywords: List<String>): Double? {
        for (kw in keywords) {
            val idx = numericNorm.indexOf(kw)
            if (idx >= 0) {
                val sub = numericNorm.substring(idx + kw.length)
                val match = Regex("\\d+(?:\\.\\d+)?").find(sub)
                if (match != null) return match.value.toDoubleOrNull()
            }
        }
        return null
    }

    private fun containsAny(text: String, vararg terms: String): Boolean {
        return terms.any { text.contains(it) }
    }

    fun defaultSuggestionsFor(section: ErpSection): List<String> = when (section) {
        ErpSection.SALES -> listOf("بيع 5 لمبات للزبون أحمد", "كم مبيعات اليوم", "افتح الفواتير المرتجعة")
        ErpSection.PURCHASES -> listOf("شراء 20 متر سلك", "كم مشتريات اليوم", "افتح المخزون")
        ErpSection.INVENTORY -> listOf("اعرض النواقص فقط", "فلتر تصنيف كهرباء", "أضف صنف جديد")
        ErpSection.CASH_EXPENSES -> listOf("سجل مصروف كهرباء 25 ألف", "كم رصيد الصندوق", "سحب من الصندوق 50 ألف")
        ErpSection.PARTIES -> listOf("سجل دفعة دين", "مين عليه ديون", "أضف زبون جديد")
        ErpSection.INVOICES_HUB -> listOf("افتح الفواتير المرتجعة", "ابحث عن فاتورة", "كم مبيعات اليوم")
        ErpSection.REPORTS -> listOf("ملخص مالي اليوم", "تحليل الأرباح", "تنبيهات المحاسبة")
        else -> listOf("كم مبيعات اليوم", "ما هي النواقص", "افتح المبيعات", "سجل مصروف كهرباء 20 ألف")
    }
}
