package com.example.voice

import android.content.Context
import android.net.Uri
import com.example.data.local.StaffUserEntity
import com.example.data.remote.MamoAiTools
import com.example.data.repository.AccountingRepository
import com.example.data.repository.InvoiceLineDraft
import com.example.data.repository.UserPreferencesRepository
import com.example.ui.MamoMainUiState
import com.example.ui.screens.ErpSection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class VoiceSessionCoordinator(
    private val context: Context?,
    private val repo: AccountingRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val scope: CoroutineScope
) {
    val modelManager = OfflineModelManager(context)
    private val audioCapture = context?.let { WavAudioCaptureManager(it) }
    private val whisperEngine = OfflineWhisperSttEngine(context)
    private val llamaEngine = OfflineLlamaLlmEngine()
    private val ttsSpeaker = ArabicTtsSpeaker(context)

    private val _voiceState = MutableStateFlow(
        VoiceAssistantUiState(
            hasRecordAudioPermission = audioCapture?.hasRecordPermission() == true,
            isWhisperNativeReady = NativeAbiGuard.isArm64Device(),
            isLlamaNativeReady = NativeAbiGuard.isArm64Device()
        )
    )
    val voiceState: StateFlow<VoiceAssistantUiState> = _voiceState.asStateFlow()

    private val _navigationRequests = MutableSharedFlow<VoiceNavigationRequest>(extraBufferCapacity = 8)
    val navigationRequests: SharedFlow<VoiceNavigationRequest> = _navigationRequests.asSharedFlow()

    private val _screenCommandEvents = MutableSharedFlow<VoiceScreenCommandEvent>(extraBufferCapacity = 16)
    val screenCommandEvents: SharedFlow<VoiceScreenCommandEvent> = _screenCommandEvents.asSharedFlow()

    private val _themeToggleRequests = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)
    val themeToggleRequests: SharedFlow<Boolean> = _themeToggleRequests.asSharedFlow()

    private var idleUnloadJob: Job? = null
    private var lastSubmittedText: String = ""
    private var chunkTranscriptAccumulator = StringBuilder()

    init {
        scope.launch {
            prefsRepo.voiceSettingsState.collect { settings ->
                ttsSpeaker.setSpeechRate(settings.ttsSpeechRate)
                _voiceState.update { st ->
                    st.copy(settings = settings)
                }
                refreshHardwareAndModels(settings.customModelPathsJson)
            }
        }
        scope.launch {
            modelManager.downloadProgress.collect { progress ->
                _voiceState.update { it.copy(downloadProgress = progress) }
            }
        }
        scope.launch {
            ttsSpeaker.isReady.collect { ready ->
                _voiceState.update { it.copy(isTtsReady = ready) }
            }
        }
        scope.launch {
            ttsSpeaker.isSpeaking.collect { speaking ->
                _voiceState.update { st ->
                    val nextPhase = when {
                        speaking && st.phase == VoicePhase.IDLE -> VoicePhase.SPEAKING
                        !speaking && st.phase == VoicePhase.SPEAKING -> VoicePhase.IDLE
                        else -> st.phase
                    }
                    st.copy(isSpeaking = speaking, phase = nextPhase)
                }
            }
        }
    }

    fun refreshPermissionAndModels() {
        val granted = audioCapture?.hasRecordPermission() == true
        _voiceState.update { it.copy(hasRecordAudioPermission = granted) }
        refreshHardwareAndModels(_voiceState.value.settings.customModelPathsJson)
    }

    private fun refreshHardwareAndModels(customJson: String) {
        scope.launch(Dispatchers.IO) {
            val rec = modelManager.getDeviceRamRecommendation()
            val installed = modelManager.listInstalledModels(customJson)
            _voiceState.update { st ->
                st.copy(
                    ramRecommendation = rec,
                    installedModels = installed,
                    loadedSttModelId = whisperEngine.currentLoadedSpecId(),
                    loadedLlmModelId = llamaEngine.currentLoadedSpecId()
                )
            }
        }
    }

    fun updateScreenContext(
        section: ErpSection,
        subTabLabel: String = "",
        searchQuery: String = "",
        activeCategory: String = ""
    ) {
        val ctx = VoiceScreenContext(
            section = section,
            screenTitleAr = section.title,
            activeSubTabLabel = subTabLabel,
            currentSearchQuery = searchQuery,
            activeCategory = activeCategory,
            quickVoiceExamples = LocalArabicCommandParser.defaultSuggestionsFor(section)
        )
        _voiceState.update { it.copy(currentContext = ctx) }
    }

    fun openQuickSheet() {
        refreshPermissionAndModels()
        _voiceState.update { it.copy(isQuickSheetOpen = true, lastError = null) }
    }

    fun closeQuickSheet() {
        _voiceState.update { it.copy(isQuickSheetOpen = false) }
    }

    fun openModelManager() {
        refreshPermissionAndModels()
        _voiceState.update { it.copy(isModelManagerOpen = true) }
    }

    fun closeModelManager() {
        _voiceState.update { it.copy(isModelManagerOpen = false) }
    }

    fun saveFloatingMicPosition(xFraction: Float, yFraction: Float) {
        scope.launch {
            prefsRepo.updateVoiceSettings {
                it.copy(
                    floatingMicXFraction = xFraction.coerceIn(0.05f, 0.92f),
                    floatingMicYFraction = yFraction.coerceIn(0.10f, 0.88f)
                )
            }
        }
    }

    fun startVoiceListening(
        onAutoStoppedTranscriptReady: (String) -> Unit
    ) {
        ttsSpeaker.stop()
        val capture = audioCapture ?: run {
            _voiceState.update { it.copy(phase = VoicePhase.ERROR, lastError = "مكونات الصوت غير متوفرة") }
            return
        }
        if (!capture.hasRecordPermission()) {
            _voiceState.update {
                it.copy(
                    hasRecordAudioPermission = false,
                    phase = VoicePhase.ERROR,
                    lastError = "يرجى السماح بإذن الميكروفون للتحدث مع المساعد."
                )
            }
            return
        }

        chunkTranscriptAccumulator.clear()
        val activeStt = resolveSelectedInstalledModel(OfflineAiModelType.STT_WHISPER)

        scope.launch {
            if (activeStt != null && !whisperEngine.isModelLoaded()) {
                _voiceState.update {
                    it.copy(
                        phase = VoicePhase.PROCESSING_AUDIO,
                        statusDetailAr = "جاري تجهيز محرك الصوت المحلي..."
                    )
                }
                whisperEngine.ensureModelLoaded(activeStt)
                _voiceState.update { it.copy(loadedSttModelId = whisperEngine.currentLoadedSpecId()) }
            }

            _voiceState.update {
                it.copy(
                    hasRecordAudioPermission = true,
                    phase = VoicePhase.LISTENING,
                    audioLevel = 0.08f,
                    livePartialTranscript = "",
                    lastError = null,
                    statusDetailAr = if (whisperEngine.isModelLoaded()) {
                        "يستمع عبر Whisper المحلي بدون إنترنت..."
                    } else {
                        "يستمع لصوتك (قم بتحميل نموذج Whisper لتفعيل التفريغ العربي الكامل دون إنترنت)..."
                    }
                )
            }

            capture.startCapture(
                scope = scope,
                onAudioLevel = { lvl ->
                    _voiceState.update { it.copy(audioLevel = lvl) }
                },
                onChunkReady = { chunkWav ->
                    if (whisperEngine.isModelLoaded()) {
                        val partial = whisperEngine.transcribeWav(chunkWav, _voiceState.value.settings.qualityPreset)
                            .getOrNull()
                            .orEmpty()
                        runCatching { chunkWav.delete() }
                        if (partial.isNotBlank()) {
                            chunkTranscriptAccumulator.append(" ").append(partial)
                            _voiceState.update {
                                it.copy(livePartialTranscript = chunkTranscriptAccumulator.toString().trim())
                            }
                        }
                    } else {
                        runCatching { chunkWav.delete() }
                    }
                },
                onSilenceAutoStop = {
                    scope.launch {
                        finishListeningInternal(onAutoStoppedTranscriptReady)
                    }
                },
                onCaptureError = { msg ->
                    _voiceState.update {
                        it.copy(phase = VoicePhase.ERROR, audioLevel = 0f, lastError = msg, statusDetailAr = msg)
                    }
                }
            )
            resetIdleUnloadTimer()
        }
    }

    fun stopListeningAndProcess(onTranscriptReady: (String) -> Unit) {
        scope.launch {
            finishListeningInternal(onTranscriptReady)
        }
    }

    fun cancelListening() {
        audioCapture?.discardAndCleanTempFiles()
        chunkTranscriptAccumulator.clear()
        _voiceState.update {
            it.copy(
                phase = VoicePhase.IDLE,
                audioLevel = 0f,
                livePartialTranscript = "",
                statusDetailAr = "تم إيقاف التسجيل"
            )
        }
    }

    private suspend fun finishListeningInternal(onTranscriptReady: (String) -> Unit) {
        val capture = audioCapture ?: return
        _voiceState.update {
            it.copy(
                phase = VoicePhase.PROCESSING_AUDIO,
                audioLevel = 0f,
                statusDetailAr = "جاري تحويل الصوت إلى نص عربي محلي..."
            )
        }

        val wavFile = withContext(Dispatchers.IO) {
            capture.finishCaptureAndWriteWav(keepCopyInConsentDir = _voiceState.value.settings.saveAudioConsent)
        }
        if (wavFile == null) {
            _voiceState.update {
                it.copy(
                    phase = VoicePhase.IDLE,
                    statusDetailAr = "لم يتم التقاط صوت كافٍ — حاول التحدث لفترة أطول قليلاً."
                )
            }
            return
        }

        val activeStt = resolveSelectedInstalledModel(OfflineAiModelType.STT_WHISPER)
        if (activeStt == null) {
            runCatching { wavFile.delete() }
            val fallbackLive = chunkTranscriptAccumulator.toString().trim()
            if (fallbackLive.isNotBlank()) {
                onTranscriptReady(fallbackLive)
            } else {
                _voiceState.update {
                    it.copy(
                        phase = VoicePhase.ERROR,
                        lastError = "يرجى تحميل نموذج Whisper العربي (32 MB فقط) من مركز النماذج لتفعيل تحويل الصوت دون إنترنت، أو كتابة الأمر مباشرة.",
                        statusDetailAr = "يتطلب نموذج Whisper المحلي"
                    )
                }
            }
            return
        }

        if (!whisperEngine.isModelLoaded()) {
            val loaded = whisperEngine.ensureModelLoaded(activeStt)
            _voiceState.update { it.copy(loadedSttModelId = whisperEngine.currentLoadedSpecId()) }
            if (loaded.isFailure) {
                runCatching { wavFile.delete() }
                val errMsg = loaded.exceptionOrNull()?.localizedMessage ?: "تعذر تحميل نموذج الصوت"
                _voiceState.update {
                    it.copy(phase = VoicePhase.ERROR, lastError = errMsg, statusDetailAr = errMsg)
                }
                return
            }
        }

        val result = whisperEngine.transcribeWav(wavFile, _voiceState.value.settings.qualityPreset)
        runCatching { wavFile.delete() }
        resetIdleUnloadTimer()

        result.onSuccess { text ->
            val combined = text.ifBlank { chunkTranscriptAccumulator.toString().trim() }.trim()
            if (combined.isBlank()) {
                _voiceState.update {
                    it.copy(
                        phase = VoicePhase.IDLE,
                        statusDetailAr = "لم يلتقط المحرك كلاماً واضحاً — حاول الاقتراب من الميكروفون."
                    )
                }
            } else {
                _voiceState.update { it.copy(livePartialTranscript = combined, lastTranscript = combined) }
                onTranscriptReady(combined)
            }
        }.onFailure { err ->
            val msg = err.localizedMessage ?: "فشلت معالجة الصوت محلياً"
            _voiceState.update {
                it.copy(phase = VoicePhase.ERROR, lastError = msg, statusDetailAr = msg)
            }
        }
    }

    fun submitTextOrVoiceCommand(
        rawText: String,
        state: MamoMainUiState,
        staff: StaffUserEntity?,
        isAppLocked: Boolean,
        isVerifiedOwner: Boolean,
        customCategories: List<String>
    ) {
        val clean = rawText.trim()
        if (clean.isBlank()) return
        lastSubmittedText = clean

        val userMsg = VoiceChatMessage(
            isUser = true,
            text = clean,
            engineBadge = "المستخدم"
        )
        _voiceState.update { st ->
            st.copy(
                phase = VoicePhase.THINKING,
                lastTranscript = clean,
                livePartialTranscript = "",
                lastError = null,
                pendingConfirmation = null,
                messages = st.messages + userMsg,
                statusDetailAr = "جاري فهم الأمر وتحليل بيانات SQLite..."
            )
        }

        scope.launch {
            val canViewProfits = staff?.canViewProfits == true || staff?.role == com.example.data.local.StaffRole.OWNER || isVerifiedOwner
            val activeContext = _voiceState.value.currentContext

            var action = LocalArabicCommandParser.parseUserSpeech(
                rawTranscript = clean,
                screenContext = activeContext,
                state = state,
                canViewProfits = canViewProfits,
                customCategories = customCategories
            )
            var usedEngineLabel = "محلل الأوامر المحلي"

            // If deterministic parser asks for clarification AND user has an installed GGUF LLM, ask local llama.cpp!
            val activeLlm = resolveSelectedInstalledModel(OfflineAiModelType.LLM_GGUF)
            if (action is VoiceCommandAction.ClarificationNeeded && activeLlm != null && NativeAbiGuard.isArm64Device()) {
                _voiceState.update { it.copy(statusDetailAr = "يستشير نموذج الذكاء اللغوي المحلي (GGUF)...") }
                val loadRes = llamaEngine.ensureModelLoaded(activeLlm, _voiceState.value.settings.qualityPreset)
                _voiceState.update { it.copy(loadedLlmModelId = llamaEngine.currentLoadedSpecId()) }
                if (loadRes.isSuccess) {
                    val grounded = MamoAiTools.buildGroundedSystemPrompt(state, canViewProfits, emptyList())
                    val systemPrompt = buildString {
                        appendLine(grounded)
                        appendLine("الشاشة المفتوحة حالياً: ${activeContext.screenTitleAr}.")
                        appendLine("إذا طلب المستخدم إجراء عملية في التطبيق أعد JSON فقط بالشكل:")
                        appendLine("""{"tool":"navigate|query_answer|record_expense|create_sale|create_product|record_debt_payment|search_filter|toggle_theme","params":{...}}""")
                        appendLine("يُمنع توليد أي كود SQL أو أوامر نظام. إذا كان سؤالاً محاسبياً أجب بالعربية المختصرة استناداً إلى الأرقام أعلاه فقط.")
                    }
                    val llmReply = llamaEngine.completeWithContext(
                        systemPrompt = systemPrompt,
                        userPrompt = clean,
                        preset = _voiceState.value.settings.qualityPreset
                    )
                    resetIdleUnloadTimer()
                    llmReply.getOrNull()?.let { rawLlm ->
                        val parsedLlmAction = LocalArabicCommandParser.parseLlmJsonToolResponse(rawLlm, state, canViewProfits)
                        if (parsedLlmAction != null) {
                            action = parsedLlmAction
                            usedEngineLabel = activeLlm.titleAr
                        } else if (rawLlm.isNotBlank()) {
                            action = VoiceCommandAction.QueryAccountingAnswer(
                                topic = "تحليل الذكاء المحلي",
                                answerText = rawLlm
                            )
                            usedEngineLabel = activeLlm.titleAr
                        }
                    }
                }
            }

            val evaluation = SafeErpActionExecutor.evaluateAction(
                action = action,
                transcript = clean,
                state = state,
                staff = staff,
                isAppLocked = isAppLocked,
                isVerifiedOwner = isVerifiedOwner
            )

            when (evaluation) {
                is VoiceEvaluationResult.ImmediateFeedback -> {
                    val botMsg = VoiceChatMessage(
                        isUser = false,
                        text = evaluation.replyText,
                        engineBadge = usedEngineLabel,
                        actionTag = action.javaClass.simpleName
                    )
                    _voiceState.update { st ->
                        st.copy(
                            phase = VoicePhase.IDLE,
                            messages = st.messages + botMsg,
                            statusDetailAr = "تم التنفيذ محلياً بنجاح"
                        )
                    }
                    evaluation.navigationRequest?.let { _navigationRequests.emit(it) }
                    evaluation.screenCommandEvent?.let { _screenCommandEvents.emit(it) }
                    evaluation.toggleDarkMode?.let { _themeToggleRequests.emit(it) }
                    speakIfEnabled(evaluation.spokenText)
                }

                is VoiceEvaluationResult.NeedsConfirmation -> {
                    val botMsg = VoiceChatMessage(
                        isUser = false,
                        text = evaluation.replyText,
                        engineBadge = "$usedEngineLabel • بانتظار التأكيد",
                        actionTag = evaluation.confirmation.titleAr
                    )
                    _voiceState.update { st ->
                        st.copy(
                            phase = VoicePhase.AWAITING_CONFIRMATION,
                            pendingConfirmation = evaluation.confirmation,
                            messages = st.messages + botMsg,
                            statusDetailAr = "راجع التفاصيل ثم اضغط تأكيد للتنفيذ"
                        )
                    }
                    speakIfEnabled(evaluation.spokenText)
                }

                is VoiceEvaluationResult.DeniedOrClarify -> {
                    val fullText = if (evaluation.suggestions.isNotEmpty()) {
                        "${evaluation.replyText}\nاقتراحات: ${evaluation.suggestions.joinToString(" • ")}"
                    } else evaluation.replyText
                    val botMsg = VoiceChatMessage(
                        isUser = false,
                        text = fullText,
                        engineBadge = usedEngineLabel,
                        isError = evaluation.isPermissionError
                    )
                    _voiceState.update { st ->
                        st.copy(
                            phase = VoicePhase.IDLE,
                            messages = st.messages + botMsg,
                            statusDetailAr = if (evaluation.isPermissionError) "مقيد بالصلاحية" else "يرجى التوضيح"
                        )
                    }
                    speakIfEnabled(evaluation.spokenText)
                }
            }
        }
    }

    fun confirmPendingExecution(
        state: MamoMainUiState,
        staff: StaffUserEntity?,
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
        ) -> Unit,
        onCompletedNotice: (String) -> Unit
    ) {
        val pending = _voiceState.value.pendingConfirmation ?: return
        val activeStaff = staff ?: run {
            _voiceState.update { it.copy(pendingConfirmation = null, phase = VoicePhase.IDLE) }
            return
        }

        scope.launch {
            _voiceState.update { it.copy(phase = VoicePhase.THINKING, statusDetailAr = "جاري حفظ العملية في SQLite...") }
            val result = SafeErpActionExecutor.executeConfirmedAction(
                confirmation = pending,
                state = state,
                staff = activeStaff,
                repo = repo,
                onPostSale = onPostSale,
                onPostPurchase = onPostPurchase
            )
            result.onSuccess { msg ->
                val doneMsg = VoiceChatMessage(
                    isUser = false,
                    text = msg,
                    engineBadge = "تم التنفيذ والحفظ",
                    actionTag = pending.titleAr
                )
                _voiceState.update { st ->
                    st.copy(
                        phase = VoicePhase.IDLE,
                        pendingConfirmation = null,
                        messages = st.messages + doneMsg,
                        statusDetailAr = msg
                    )
                }
                speakIfEnabled(msg)
                onCompletedNotice(msg)
            }.onFailure { err ->
                val errText = err.localizedMessage ?: "تعذر تنفيذ العملية"
                val failMsg = VoiceChatMessage(
                    isUser = false,
                    text = "تنبيه: $errText",
                    engineBadge = "خطأ تنفيذ",
                    isError = true
                )
                _voiceState.update { st ->
                    st.copy(
                        phase = VoicePhase.IDLE,
                        pendingConfirmation = null,
                        messages = st.messages + failMsg,
                        lastError = errText
                    )
                }
                speakIfEnabled(errText)
            }
        }
    }

    fun cancelPendingExecution() {
        val pending = _voiceState.value.pendingConfirmation ?: return
        _voiceState.update { st ->
            st.copy(
                phase = VoicePhase.IDLE,
                pendingConfirmation = null,
                messages = st.messages + VoiceChatMessage(
                    isUser = false,
                    text = "تم إلغاء «${pending.titleAr}» بناءً على طلبك دون أي تعديل على البيانات.",
                    engineBadge = "ملغى"
                ),
                statusDetailAr = "تم الإلغاء بأمان"
            )
        }
    }

    fun retryLastCommand(
        state: MamoMainUiState,
        staff: StaffUserEntity?,
        isAppLocked: Boolean,
        isVerifiedOwner: Boolean,
        customCategories: List<String>
    ) {
        if (lastSubmittedText.isNotBlank()) {
            submitTextOrVoiceCommand(lastSubmittedText, state, staff, isAppLocked, isVerifiedOwner, customCategories)
        }
    }

    fun clearConversation() {
        ttsSpeaker.stop()
        _voiceState.update {
            it.copy(
                phase = VoicePhase.IDLE,
                messages = emptyList(),
                pendingConfirmation = null,
                livePartialTranscript = "",
                lastError = null,
                statusDetailAr = "تم مسح المحادثة"
            )
        }
    }

    fun speakText(text: String) {
        if (_voiceState.value.settings.ttsEnabled) {
            ttsSpeaker.speak(text)
        }
    }

    fun stopSpeaking() {
        ttsSpeaker.stop()
    }

    private fun speakIfEnabled(text: String) {
        val s = _voiceState.value.settings
        if (s.ttsEnabled && s.autoSpeakResponses) {
            ttsSpeaker.speak(text)
        }
    }

    fun downloadCatalogModel(spec: OfflineModelSpec, onToast: (String) -> Unit) {
        scope.launch {
            val result = modelManager.downloadModel(spec)
            result.onSuccess { installed ->
                prefsRepo.updateVoiceSettings { cur ->
                    if (spec.type == OfflineAiModelType.STT_WHISPER) {
                        cur.copy(activeSttModelId = installed.specId)
                    } else {
                        cur.copy(activeLlmModelId = installed.specId)
                    }
                }
                refreshHardwareAndModels(_voiceState.value.settings.customModelPathsJson)
                onToast("تم تنزيل ${spec.titleAr} بنجاح — يعمل الآن 100% بدون إنترنت.")
            }.onFailure { err ->
                onToast(err.localizedMessage ?: "تعذر تنزيل النموذج")
            }
        }
    }

    fun cancelDownload() {
        modelManager.cancelActiveDownload()
    }

    fun importLocalModel(uri: Uri, displayName: String, type: OfflineAiModelType, onToast: (String) -> Unit) {
        scope.launch {
            val existingJson = _voiceState.value.settings.customModelPathsJson
            val res = modelManager.importLocalModelUri(uri, displayName, type, existingJson)
            res.onSuccess { (installed, updatedJson) ->
                prefsRepo.updateVoiceSettings { cur ->
                    val base = cur.copy(customModelPathsJson = updatedJson)
                    if (type == OfflineAiModelType.STT_WHISPER) base.copy(activeSttModelId = installed.specId)
                    else base.copy(activeLlmModelId = installed.specId)
                }
                refreshHardwareAndModels(updatedJson)
                onToast("تم استيراد ${installed.titleAr} وحفظه محلياً.")
            }.onFailure { err ->
                onToast(err.localizedMessage ?: "فشل استيراد الملف")
            }
        }
    }

    fun deleteModel(model: InstalledOfflineModel, onToast: (String) -> Unit) {
        scope.launch {
            if (whisperEngine.currentLoadedSpecId() == model.specId) whisperEngine.release()
            if (llamaEngine.currentLoadedSpecId() == model.specId) llamaEngine.release()
            val updatedJson = withContext(Dispatchers.IO) {
                modelManager.deleteInstalledModel(model, _voiceState.value.settings.customModelPathsJson)
            }
            prefsRepo.updateVoiceSettings { it.copy(customModelPathsJson = updatedJson) }
            refreshHardwareAndModels(updatedJson)
            onToast("تم حذف ${model.titleAr} وتحرير المساحة.")
        }
    }

    fun setActiveModel(model: InstalledOfflineModel) {
        scope.launch {
            prefsRepo.updateVoiceSettings { cur ->
                if (model.type == OfflineAiModelType.STT_WHISPER) cur.copy(activeSttModelId = model.specId)
                else cur.copy(activeLlmModelId = model.specId)
            }
        }
    }

    fun unloadModelsFromRam(onToast: (String) -> Unit) {
        scope.launch {
            whisperEngine.release()
            llamaEngine.release()
            _voiceState.update {
                it.copy(
                    loadedSttModelId = null,
                    loadedLlmModelId = null,
                    statusDetailAr = "تم تفريغ النماذج من الذاكرة (RAM) لتوفير البطارية"
                )
            }
            onToast("تم تفريغ نماذج الصوت والذكاء من الذاكرة المؤقتة.")
        }
    }

    fun updateSettings(transform: (VoiceSettingsState) -> VoiceSettingsState) {
        scope.launch {
            prefsRepo.updateVoiceSettings(transform)
        }
    }

    private fun resolveSelectedInstalledModel(type: OfflineAiModelType): InstalledOfflineModel? {
        val st = _voiceState.value
        val preferredId = if (type == OfflineAiModelType.STT_WHISPER) st.settings.activeSttModelId else st.settings.activeLlmModelId
        val candidates = st.installedModels.filter { it.type == type }
        return candidates.firstOrNull { it.specId == preferredId } ?: candidates.firstOrNull()
    }

    private fun resetIdleUnloadTimer() {
        idleUnloadJob?.cancel()
        val timeoutSec = _voiceState.value.settings.idleUnloadSeconds.coerceAtLeast(30)
        idleUnloadJob = scope.launch {
            delay(timeoutSec * 1000L)
            whisperEngine.release()
            llamaEngine.release()
            _voiceState.update {
                it.copy(loadedSttModelId = null, loadedLlmModelId = null)
            }
        }
    }

    fun shutdown() {
        idleUnloadJob?.cancel()
        audioCapture?.discardAndCleanTempFiles()
        ttsSpeaker.shutdown()
        scope.launch {
            whisperEngine.release()
            llamaEngine.release()
        }
    }
}
