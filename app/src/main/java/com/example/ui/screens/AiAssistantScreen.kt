package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MamoMainUiState
import com.example.ui.MamoViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.LiveAudioWaveformCanvas
import com.example.ui.components.VoiceConfirmationCard
import com.example.ui.components.VoiceOrb3dButton
import com.example.ui.theme.LocalMamoColors
import com.example.utils.ArabicFormatters
import com.example.voice.OfflineAiModelType
import com.example.voice.VoiceChatMessage
import com.example.voice.VoicePhase

@Composable
fun AiAssistantScreen(
    state: MamoMainUiState,
    viewModel: MamoViewModel
) {
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val aiLogs by viewModel.aiLogs.collectAsStateWithLifecycle()
    val mamoColors = LocalMamoColors.current

    var inputText by remember { mutableStateOf("") }
    var voiceStatusNotice by remember { mutableStateOf<String?>(null) }
    var showLogsHistory by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceStatusNotice = null
            viewModel.refreshVoicePermissionsAndModels()
            viewModel.startOfflineVoiceListening()
        } else {
            voiceStatusNotice = "يرجى منح إذن الميكروفون للتحدث، أو استخدام الكتابة والأزرار السريعة أدناه."
        }
    }

    LaunchedEffect(voiceState.messages.size, voiceState.phase) {
        if (voiceState.messages.isNotEmpty()) {
            listState.animateScrollToItem(voiceState.messages.size - 1)
        }
    }

    val quickPrompts = remember {
        listOf(
            "ملخص مالي اليوم" to "أعطني ملخصاً مالياً شاملاً لوضع المتجر اليوم",
            "نواقص المخزون" to "ما هي المنتجات الناقصة في المخزون؟",
            "كم مبيعات اليوم" to "كم مبيعات اليوم؟",
            "رصيد الصندوق" to "كم رصيد الصندوق الحالي؟",
            "الديون المتأخرة" to "مين عليه ديون؟",
            "تحليل الأرباح" to "تحليل الأرباح ورأس المال"
        )
    }

    val hasWhisperModel = voiceState.installedModels.any { it.type == OfflineAiModelType.STT_WHISPER }
    val hasLlmModel = voiceState.installedModels.any { it.type == OfflineAiModelType.LLM_GGUF }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header Bar (100% Offline Branded)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "المساعد الصوتي والذكي المحلي",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "يعمل محلياً 100% بدون إنترنت • حماية كاملة للبيانات",
                    style = MaterialTheme.typography.labelSmall,
                    color = mamoColors.profit
                )
            }
            if (aiLogs.isNotEmpty()) {
                TextButton(
                    onClick = { showLogsHistory = !showLogsHistory },
                    modifier = Modifier.testTag("ai_logs_toggle_btn")
                ) {
                    Icon(Icons.Default.History, contentDescription = "سجل الاستشارات", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("السجل (${aiLogs.size})")
                    Icon(
                        imageVector = if (showLogsHistory) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (voiceState.messages.isNotEmpty()) {
                TextButton(
                    onClick = { viewModel.clearOfflineVoiceChat() },
                    modifier = Modifier.testTag("ai_clear_chat_btn")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "مسح المحادثة", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("مسح")
                }
            }
        }

        // Offline Model Status & Resource Manager Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = { viewModel.openVoiceModelManager() },
                label = { Text("النماذج والأداء") },
                leadingIcon = {
                    Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                modifier = Modifier.testTag("ai_open_model_manager_chip")
            )
            AssistChip(
                onClick = { viewModel.openVoiceModelManager() },
                label = {
                    Text(if (hasWhisperModel) "Whisper جاهز ✓" else "تحميل نموذج الصوت (32MB)")
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.OfflinePin,
                        contentDescription = null,
                        tint = if (hasWhisperModel) mamoColors.profit else mamoColors.warning,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
            AssistChip(
                onClick = { viewModel.openVoiceModelManager() },
                label = {
                    Text(if (hasLlmModel) "GGUF LLM جاهز ✓" else "GGUF اختياري (المحلل نشط)")
                }
            )
        }

        // 3D Voice Studio Stage (3D Mic Orb + Waveform + Status + Controls)
        GlassCard(highlightGold = voiceState.phase == VoicePhase.LISTENING, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = voiceState.phase.arabicLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (voiceState.phase == VoicePhase.LISTENING) mamoColors.profit else mamoColors.gold
                    )
                    Text(
                        text = voiceState.statusDetailAr,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    VoiceOrb3dButton(
                        phase = voiceState.phase,
                        audioLevel = voiceState.audioLevel,
                        size = 66.dp,
                        onClick = {
                            when (voiceState.phase) {
                                VoicePhase.LISTENING -> viewModel.stopOfflineVoiceListeningAndProcess()
                                VoicePhase.SPEAKING -> viewModel.stopVoiceSpeech()
                                else -> {
                                    if (voiceState.hasRecordAudioPermission) {
                                        viewModel.startOfflineVoiceListening()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("ai_voice_input_btn")
                    )

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LiveAudioWaveformCanvas(
                            phase = voiceState.phase,
                            audioLevel = voiceState.audioLevel
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (voiceState.phase == VoicePhase.LISTENING) {
                                OutlinedButton(
                                    onClick = { viewModel.cancelOfflineVoiceListening() },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.MicOff, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("إيقاف", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.stopOfflineVoiceListeningAndProcess() },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("معالجة الآن", style = MaterialTheme.typography.labelSmall)
                                }
                            } else {
                                TextButton(onClick = { viewModel.retryLastOfflineVoiceCommand() }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("إعادة المحاولة", style = MaterialTheme.typography.labelSmall)
                                }
                                if (voiceState.isSpeaking) {
                                    TextButton(onClick = { viewModel.stopVoiceSpeech() }) {
                                        Icon(Icons.Default.VolumeOff, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("إيقاف الصوت", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = voiceState.livePartialTranscript.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "النص المباشر: ${voiceState.livePartialTranscript}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        }

        if (!voiceStatusNotice.isNullOrBlank()) {
            Text(
                text = voiceStatusNotice!!,
                style = MaterialTheme.typography.bodySmall,
                color = mamoColors.warning
            )
        }

        if (showLogsHistory && aiLogs.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("آخر الاستفسارات والأوامر المحلية", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                aiLogs.take(5).forEachIndexed { idx, log ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                inputText = log.prompt
                                showLogsHistory = false
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = log.prompt,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "محلي",
                                style = MaterialTheme.typography.labelSmall,
                                color = mamoColors.profit
                            )
                        }
                        Text(
                            text = "${log.staffName} • ${ArabicFormatters.formatDateTime(log.createdAtMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (idx < minOf(4, aiLogs.lastIndex)) HorizontalDivider()
                }
            }
        }

        // Quick accounting & hardware store voice prompts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickPrompts.forEachIndexed { idx, (label, prompt) ->
                SuggestionChip(
                    onClick = { viewModel.submitOfflineVoiceCommand(prompt) },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("ai_quick_prompt_$idx")
                )
            }
        }

        // Pending Write Confirmation Card (Required before any Add/Edit/Delete)
        voiceState.pendingConfirmation?.let { pending ->
            VoiceConfirmationCard(
                confirmation = pending,
                onConfirm = { viewModel.confirmPendingVoiceExecution() },
                onCancel = { viewModel.cancelPendingVoiceExecution() }
            )
        }

        // Chat feed
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (voiceState.messages.isEmpty()) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = null,
                            tint = mamoColors.gold,
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = "المساعد الصوتي لمتجر ${state.settings.storeName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "تحدث بالعربية أو بالعامية: «بيع 5 لمبات للزبون أحمد»، «سجل مصروف كهرباء 25 ألف»، «كم مبيعات اليوم»، أو «اعرض النواقص فقط».",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(voiceState.messages, key = { it.id }) { msg ->
                        OfflineVoiceMessageBubble(
                            message = msg,
                            isSpeaking = voiceState.isSpeaking,
                            onSpeak = { viewModel.speakVoiceText(msg.text) },
                            onStopSpeak = { viewModel.stopVoiceSpeech() }
                        )
                    }
                    if (voiceState.phase == VoicePhase.THINKING || voiceState.phase == VoicePhase.PROCESSING_AUDIO) {
                        item(key = "loading_indicator") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(
                                    text = voiceState.statusDetailAr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Composer bar with Text Command + Send
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("اكتب أو انطق أمرك المحاسبي هنا...") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_prompt_input"),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (inputText.isNotBlank()) {
                            val q = inputText
                            inputText = ""
                            viewModel.submitOfflineVoiceCommand(q)
                        }
                    }
                )
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (inputText.isNotBlank()) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            val q = inputText
                            inputText = ""
                            viewModel.submitOfflineVoiceCommand(q)
                        }
                    },
                    enabled = inputText.isNotBlank(),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("ai_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "إرسال",
                        tint = if (inputText.isNotBlank()) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineVoiceMessageBubble(
    message: VoiceChatMessage,
    isSpeaking: Boolean,
    onSpeak: () -> Unit,
    onStopSpeak: () -> Unit
) {
    val mamoColors = LocalMamoColors.current
    val alignment = if (message.isUser) Alignment.End else Alignment.Start
    val containerColor = when {
        message.isError -> mamoColors.loss.copy(alpha = 0.12f)
        message.isUser -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
    }
    val contentColor = when {
        message.isError -> mamoColors.loss
        message.isUser -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = if (message.isError) BorderStroke(1.dp, mamoColors.loss.copy(alpha = 0.45f)) else null

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            color = containerColor,
            contentColor = contentColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isUser) 16.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 16.dp
            ),
            border = border,
            modifier = Modifier.widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!message.isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (message.isError) Icons.Default.ErrorOutline else Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = message.engineBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { if (isSpeaking) onStopSpeak() else onSpeak() },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Default.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "الاستماع للرد صوتياً",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = ArabicFormatters.formatDateTime(message.timestampMs, "HH:mm"),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}
