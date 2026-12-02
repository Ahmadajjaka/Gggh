package com.example.voice

import com.example.data.local.MeasureUnit
import com.example.data.local.PartyType
import com.example.ui.screens.ErpSection

enum class VoicePhase(val arabicLabel: String) {
    IDLE("جاهز للاستماع"),
    LISTENING("يستمع لصوتك..."),
    PROCESSING_AUDIO("يعالج الصوت محلياً..."),
    THINKING("يفهم الأمر ويحلل البيانات..."),
    AWAITING_CONFIRMATION("بانتظار تأكيدك قبل التنفيذ"),
    SPEAKING("يتحدث..."),
    ERROR("تنبيه")
}

enum class VoiceQualityPreset(
    val id: String,
    val arabicLabel: String,
    val whisperThreads: Int,
    val llamaThreads: Int,
    val llamaContextSize: Int,
    val maxTokens: Int
) {
    FAST_LOW_RAM(
        id = "FAST_LOW_RAM",
        arabicLabel = "اقتصادي للبطارية والذاكرة",
        whisperThreads = 2,
        llamaThreads = 2,
        llamaContextSize = 1024,
        maxTokens = 192
    ),
    BALANCED(
        id = "BALANCED",
        arabicLabel = "متوازن (موصى به)",
        whisperThreads = 4,
        llamaThreads = 4,
        llamaContextSize = 1536,
        maxTokens = 280
    ),
    HIGH_ACCURACY(
        id = "HIGH_ACCURACY",
        arabicLabel = "أعلى دقة",
        whisperThreads = 4,
        llamaThreads = 4,
        llamaContextSize = 2048,
        maxTokens = 380
    );

    companion object {
        fun fromId(id: String?): VoiceQualityPreset =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

enum class OfflineAiModelType(val id: String, val arabicLabel: String) {
    STT_WHISPER("STT_WHISPER", "التعرف على الكلام (Whisper)"),
    LLM_GGUF("LLM_GGUF", "نموذج الذكاء اللغوي (GGUF)")
}

data class OfflineModelSpec(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val type: OfflineAiModelType,
    val fileName: String,
    val downloadUrl: String,
    val estimatedSizeMb: Int,
    val minRamGb: Int,
    val fileExtension: String,
    val isRecommendedDefault: Boolean = false
)

data class InstalledOfflineModel(
    val specId: String,
    val titleAr: String,
    val type: OfflineAiModelType,
    val filePath: String,
    val sizeBytes: Long,
    val isCustomImported: Boolean = false,
    val installedAtMs: Long = System.currentTimeMillis()
)

data class ModelDownloadProgress(
    val modelId: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val statusText: String
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class DeviceRamRecommendation(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val freeStorageMb: Long,
    val isLowRamDevice: Boolean,
    val recommendedSttId: String,
    val recommendedLlmId: String?,
    val tierLabelAr: String,
    val adviceAr: String
)

data class VoiceScreenContext(
    val section: ErpSection = ErpSection.DASHBOARD,
    val screenTitleAr: String = section.title,
    val activeSubTabLabel: String = "",
    val currentSearchQuery: String = "",
    val activeCategory: String = "",
    val quickVoiceExamples: List<String> = emptyList()
)

data class VoiceChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val engineBadge: String = "محلي",
    val actionTag: String? = null,
    val isError: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ParsedOrderLine(
    val productQuery: String,
    val matchedProductId: Long? = null,
    val matchedProductName: String = productQuery,
    val quantity: Double = 1.0,
    val unitName: String = MeasureUnit.PIECE,
    val unitPrice: Double? = null
)

sealed interface VoiceCommandAction {
    data class NavigateToSection(
        val section: ErpSection,
        val subTabIndex: Int = 0,
        val openCreator: Boolean = false,
        val spokenFeedback: String = "تم فتح ${section.title}"
    ) : VoiceCommandAction

    data class SearchAndFilterScreen(
        val targetSection: ErpSection?,
        val searchQuery: String,
        val categoryFilter: String? = null,
        val lowStockOnly: Boolean = false,
        val staleOnly: Boolean = false,
        val spokenFeedback: String
    ) : VoiceCommandAction

    data class FillScreenFields(
        val targetSection: ErpSection,
        val searchQuery: String? = null,
        val productName: String? = null,
        val category: String? = null,
        val quantity: Double? = null,
        val unitPrice: Double? = null,
        val costPrice: Double? = null,
        val amount: Double? = null,
        val partyName: String? = null,
        val phone: String? = null,
        val description: String? = null,
        val spokenFeedback: String
    ) : VoiceCommandAction

    data class QueryAccountingAnswer(
        val topic: String,
        val answerText: String,
        val spokenText: String = answerText
    ) : VoiceCommandAction

    data class CreateSaleInvoice(
        val customerName: String,
        val partyId: Long? = null,
        val items: List<ParsedOrderLine>,
        val paymentMethod: String = "CASH",
        val paidAmount: Double? = null,
        val notes: String = "مسجلة عبر المساعد الصوتي المحلي"
    ) : VoiceCommandAction

    data class CreatePurchaseInvoice(
        val supplierName: String,
        val partyId: Long? = null,
        val items: List<ParsedOrderLine>,
        val paymentMethod: String = "CASH",
        val paidAmount: Double? = null,
        val notes: String = "مسجلة عبر المساعد الصوتي المحلي"
    ) : VoiceCommandAction

    data class CreateOrUpdateProduct(
        val existingProductId: Long? = null,
        val name: String,
        val category: String = "خردوات عامة",
        val baseUnit: String = MeasureUnit.PIECE,
        val costPrice: Double,
        val sellingPrice: Double,
        val quantity: Double,
        val minStockLevel: Double = 5.0
    ) : VoiceCommandAction

    data class AdjustProductStock(
        val productId: Long,
        val productName: String,
        val newQuantity: Double,
        val reason: String = "تعديل مخزون عبر المساعد الصوتي"
    ) : VoiceCommandAction

    data class RecordExpense(
        val category: String,
        val amount: Double,
        val description: String,
        val paymentMethod: String = "CASH"
    ) : VoiceCommandAction

    data class RecordCashMovement(
        val txType: String,
        val amount: Double,
        val description: String
    ) : VoiceCommandAction

    data class RecordDebtPayment(
        val partyId: Long,
        val partyName: String,
        val amount: Double,
        val notes: String = "دفعة دين عبر المساعد الصوتي"
    ) : VoiceCommandAction

    data class CreateOrUpdateParty(
        val partyType: String = PartyType.CUSTOMER,
        val name: String,
        val phone: String = "",
        val address: String = ""
    ) : VoiceCommandAction

    data class CancelOrReturnInvoice(
        val invoiceId: Long,
        val invoiceNumber: String,
        val reason: String
    ) : VoiceCommandAction

    data class ToggleTheme(
        val darkMode: Boolean? = null
    ) : VoiceCommandAction

    data class ClarificationNeeded(
        val questionAr: String,
        val suggestions: List<String> = emptyList()
    ) : VoiceCommandAction

    data class PermissionDenied(
        val reasonAr: String
    ) : VoiceCommandAction
}

data class PendingVoiceConfirmation(
    val id: Long = System.nanoTime(),
    val action: VoiceCommandAction,
    val titleAr: String,
    val summaryLines: List<String>,
    val impactWarningAr: String? = null,
    val originalTranscript: String
)

data class VoiceScreenCommandEvent(
    val eventId: Long = System.nanoTime(),
    val targetSection: ErpSection,
    val searchQuery: String? = null,
    val categoryFilter: String? = null,
    val lowStockOnly: Boolean? = null,
    val staleOnly: Boolean? = null,
    val subTabIndex: Int? = null,
    val openCreator: Boolean = false,
    val productName: String? = null,
    val quantity: Double? = null,
    val unitPrice: Double? = null,
    val costPrice: Double? = null,
    val amount: Double? = null,
    val partyName: String? = null,
    val phone: String? = null,
    val description: String? = null
)

data class VoiceNavigationRequest(
    val eventId: Long = System.nanoTime(),
    val targetSection: ErpSection,
    val subTabIndex: Int? = null,
    val openCreator: Boolean = false
)

data class VoiceSettingsState(
    val ttsEnabled: Boolean = true,
    val autoSpeakResponses: Boolean = true,
    val ttsSpeechRate: Float = 1.0f,
    val qualityPreset: VoiceQualityPreset = VoiceQualityPreset.BALANCED,
    val idleUnloadSeconds: Int = 180,
    val saveAudioConsent: Boolean = false,
    val activeSttModelId: String = "whisper-tiny-q5",
    val activeLlmModelId: String = "qwen2.5-0.5b-q4",
    val floatingMicXFraction: Float = 0.86f,
    val floatingMicYFraction: Float = 0.74f,
    val customModelPathsJson: String = "[]"
)

data class VoiceAssistantUiState(
    val phase: VoicePhase = VoicePhase.IDLE,
    val audioLevel: Float = 0f,
    val livePartialTranscript: String = "",
    val lastTranscript: String = "",
    val statusDetailAr: String = "المحلل العربي المحلي جاهز دائماً بدون إنترنت",
    val currentContext: VoiceScreenContext = VoiceScreenContext(),
    val messages: List<VoiceChatMessage> = emptyList(),
    val pendingConfirmation: PendingVoiceConfirmation? = null,
    val isQuickSheetOpen: Boolean = false,
    val isModelManagerOpen: Boolean = false,
    val installedModels: List<InstalledOfflineModel> = emptyList(),
    val loadedSttModelId: String? = null,
    val loadedLlmModelId: String? = null,
    val downloadProgress: ModelDownloadProgress? = null,
    val ramRecommendation: DeviceRamRecommendation? = null,
    val settings: VoiceSettingsState = VoiceSettingsState(),
    val hasRecordAudioPermission: Boolean = false,
    val isWhisperNativeReady: Boolean = false,
    val isLlamaNativeReady: Boolean = false,
    val isTtsReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val lastError: String? = null
)
