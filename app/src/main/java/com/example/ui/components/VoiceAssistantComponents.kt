package com.example.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMamoColors
import com.example.voice.PendingVoiceConfirmation
import com.example.voice.VoiceAssistantUiState
import com.example.voice.VoicePhase
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun VoiceOrb3dButton(
    phase: VoicePhase,
    audioLevel: Float,
    size: Dp = 74.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mamoColors = LocalMamoColors.current
    val isListening = phase == VoicePhase.LISTENING
    val isBusy = phase == VoicePhase.PROCESSING_AUDIO || phase == VoicePhase.THINKING

    val infiniteTransition = rememberInfiniteTransition(label = "voice_orb")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isListening) 1.18f else if (isBusy) 1.08f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening) 650 else 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val reactiveScale by animateFloatAsState(
        targetValue = if (isListening) 1f + (audioLevel * 0.22f) else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "audio_scale"
    )

    val ringColor = when (phase) {
        VoicePhase.LISTENING -> mamoColors.profit
        VoicePhase.PROCESSING_AUDIO, VoicePhase.THINKING -> mamoColors.warning
        VoicePhase.SPEAKING -> MaterialTheme.colorScheme.primary
        VoicePhase.ERROR -> mamoColors.loss
        else -> mamoColors.gold
    }

    val coreBrush = Brush.linearGradient(
        colors = listOf(
            mamoColors.bevelTopHighlight,
            if (isListening) mamoColors.profit else mamoColors.accentBrushStart,
            if (isListening) mamoColors.accentBrushStart else mamoColors.accentBrushEnd
        )
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size + 26.dp)
            .drawBehind {
                val baseRadius = this.size.minDimension / 2f
                if (isListening || isBusy || phase == VoicePhase.SPEAKING) {
                    drawCircle(
                        color = ringColor.copy(alpha = 0.16f + audioLevel * 0.2f),
                        radius = baseRadius * pulse * (1f + audioLevel * 0.12f)
                    )
                    drawCircle(
                        color = ringColor.copy(alpha = 0.30f),
                        radius = baseRadius * 0.86f
                    )
                } else {
                    drawCircle(
                        color = ringColor.copy(alpha = 0.12f),
                        radius = baseRadius * 0.90f
                    )
                }
            }
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(
                width = 2.dp,
                brush = Brush.verticalGradient(
                    listOf(mamoColors.bevelTopHighlight, ringColor)
                )
            ),
            modifier = Modifier
                .size(size)
                .scale(reactiveScale)
                .shadow(elevation = if (isListening) 16.dp else 10.dp, shape = CircleShape)
                .minimumInteractiveComponentSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(coreBrush),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isListening -> Icons.Default.Stop
                        isBusy -> Icons.Default.GraphicEq
                        else -> Icons.Default.Mic
                    },
                    contentDescription = if (isListening) "إيقاف التسجيل" else "بدء التحدث بالعربية",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.44f)
                )
            }
        }
    }
}

@Composable
fun LiveAudioWaveformCanvas(
    phase: VoicePhase,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val mamoColors = LocalMamoColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "waveform")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val barColor = when (phase) {
        VoicePhase.LISTENING -> mamoColors.profit
        VoicePhase.SPEAKING -> MaterialTheme.colorScheme.primary
        VoicePhase.THINKING, VoicePhase.PROCESSING_AUDIO -> mamoColors.warning
        else -> mamoColors.gold.copy(alpha = 0.55f)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
    ) {
        val barCount = 28
        val spacing = size.width / (barCount * 1.6f)
        val barWidth = (size.width - spacing * (barCount - 1)) / barCount
        val centerY = size.height / 2f
        val activeAmp = when (phase) {
            VoicePhase.LISTENING -> (0.28f + audioLevel * 0.72f).coerceIn(0.25f, 1f)
            VoicePhase.SPEAKING -> 0.68f
            VoicePhase.THINKING, VoicePhase.PROCESSING_AUDIO -> 0.42f
            else -> 0.14f
        }

        for (i in 0 until barCount) {
            val normPos = i.toFloat() / barCount
            val envelope = sin(normPos * Math.PI).toFloat().coerceAtLeast(0.2f)
            val ripple = ((sin(wavePhase + i * 0.55f) + 1f) * 0.5f)
            val h = (size.height * 0.86f * activeAmp * envelope * (0.4f + ripple * 0.6f))
                .coerceAtLeast(4.dp.toPx())
            val x = i * (barWidth + spacing)
            drawRoundRect(
                color = barColor.copy(alpha = 0.45f + 0.55f * envelope),
                topLeft = Offset(x, centerY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun DraggableFloatingVoiceMic(
    voiceState: VoiceAssistantUiState,
    onOpenQuickAssistant: () -> Unit,
    onPersistPosition: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val mamoColors = LocalMamoColors.current
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val buttonSize = 60.dp
        val buttonSizePx = with(density) { buttonSize.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }

        var offsetX by remember(voiceState.settings.floatingMicXFraction, containerWidthPx) {
            mutableFloatStateOf(
                (voiceState.settings.floatingMicXFraction * (containerWidthPx - buttonSizePx - marginPx * 2) + marginPx)
                    .coerceIn(marginPx, (containerWidthPx - buttonSizePx - marginPx).coerceAtLeast(marginPx))
            )
        }
        var offsetY by remember(voiceState.settings.floatingMicYFraction, containerHeightPx) {
            mutableFloatStateOf(
                (voiceState.settings.floatingMicYFraction * (containerHeightPx - buttonSizePx - marginPx * 2) + marginPx)
                    .coerceIn(marginPx, (containerHeightPx - buttonSizePx - marginPx).coerceAtLeast(marginPx))
            )
        }

        val activeTint = when (voiceState.phase) {
            VoicePhase.LISTENING -> mamoColors.profit
            VoicePhase.THINKING, VoicePhase.PROCESSING_AUDIO -> mamoColors.warning
            VoicePhase.SPEAKING -> MaterialTheme.colorScheme.primary
            else -> mamoColors.gold
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .pointerInput(containerWidthPx, containerHeightPx) {
                    detectDragGestures(
                        onDragEnd = {
                            val availW = (containerWidthPx - buttonSizePx - marginPx * 2).coerceAtLeast(1f)
                            val availH = (containerHeightPx - buttonSizePx - marginPx * 2).coerceAtLeast(1f)
                            val snappedX = if (offsetX + buttonSizePx / 2f < containerWidthPx / 2f) {
                                marginPx
                            } else {
                                containerWidthPx - buttonSizePx - marginPx
                            }
                            offsetX = snappedX
                            val xFrac = ((snappedX - marginPx) / availW).coerceIn(0.05f, 0.92f)
                            val yFrac = ((offsetY - marginPx) / availH).coerceIn(0.10f, 0.88f)
                            onPersistPosition(xFrac, yFrac)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            offsetX = (offsetX + dragAmount.x)
                                .coerceIn(marginPx, (containerWidthPx - buttonSizePx - marginPx).coerceAtLeast(marginPx))
                            offsetY = (offsetY + dragAmount.y)
                                .coerceIn(marginPx, (containerHeightPx - buttonSizePx - marginPx).coerceAtLeast(marginPx))
                        }
                    )
                }
        ) {
            Surface(
                onClick = onOpenQuickAssistant,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.8.dp, activeTint),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .size(buttonSize)
                    .minimumInteractiveComponentSize()
                    .testTag("floating_contextual_voice_mic")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    activeTint.copy(alpha = 0.30f),
                                    MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (voiceState.phase == VoicePhase.LISTENING) Icons.Default.GraphicEq else Icons.Default.Mic,
                        contentDescription = "المساعد الصوتي السياقي لشاشة ${voiceState.currentContext.screenTitleAr}",
                        tint = activeTint,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceConfirmationCard(
    confirmation: PendingVoiceConfirmation,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mamoColors = LocalMamoColors.current
    GlassCard(
        highlightGold = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_confirmation_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = mamoColors.gold,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = confirmation.titleAr,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            confirmation.summaryLines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (!confirmation.impactWarningAr.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = mamoColors.warningContainer
                ) {
                    Text(
                        text = confirmation.impactWarningAr,
                        style = MaterialTheme.typography.labelMedium,
                        color = mamoColors.warning,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = mamoColors.profit),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("voice_confirm_execute_btn")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تأكيد وتنفيذ")
                }
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("voice_confirm_cancel_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("إلغاء")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceQuickOverlaySheet(
    voiceState: VoiceAssistantUiState,
    onDismiss: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onCancelListening: () -> Unit,
    onSubmitText: (String) -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onRetryLast: () -> Unit,
    onClearChat: () -> Unit,
    onSpeakText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onOpenModelManager: () -> Unit,
    onOpenFullAssistantScreen: () -> Unit,
    onPermissionGranted: () -> Unit
) {
    val mamoColors = LocalMamoColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var typedCommand by remember { mutableStateOf("") }
    var permissionDeniedNote by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedNote = null
            onPermissionGranted()
            onStartListening()
        } else {
            permissionDeniedNote = "تم رفض إذن الميكروفون. يمكنك التفعيل من إعدادات التطبيق أو كتابة الأمر أدناه."
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "المساعد الصوتي المحلي (بدون إنترنت)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "سياق الشاشة: ${voiceState.currentContext.screenTitleAr}" +
                            if (voiceState.currentContext.activeSubTabLabel.isNotBlank()) " • ${voiceState.currentContext.activeSubTabLabel}" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = mamoColors.gold
                    )
                }
                IconButton(onClick = onOpenModelManager, modifier = Modifier.testTag("quick_sheet_models_btn")) {
                    Icon(Icons.Default.Memory, contentDescription = "إدارة النماذج")
                }
                IconButton(onClick = onOpenFullAssistantScreen, modifier = Modifier.testTag("quick_sheet_expand_btn")) {
                    Icon(Icons.Default.OpenInFull, contentDescription = "فتح الشاشة الكاملة")
                }
            }

            // Status & Phase Bar
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = voiceState.phase.arabicLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (voiceState.phase == VoicePhase.LISTENING) mamoColors.profit else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = voiceState.statusDetailAr,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                }
            }

            if (!permissionDeniedNote.isNullOrBlank()) {
                Text(
                    text = permissionDeniedNote!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = mamoColors.loss
                )
            }
            if (!voiceState.lastError.isNullOrBlank()) {
                Text(
                    text = voiceState.lastError,
                    style = MaterialTheme.typography.bodySmall,
                    color = mamoColors.warning
                )
            }

            // 3D Mic Orb + Waveform + Controls
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VoiceOrb3dButton(
                    phase = voiceState.phase,
                    audioLevel = voiceState.audioLevel,
                    size = 76.dp,
                    onClick = {
                        when (voiceState.phase) {
                            VoicePhase.LISTENING -> onStopListening()
                            VoicePhase.SPEAKING -> onStopSpeaking()
                            else -> {
                                if (voiceState.hasRecordAudioPermission) {
                                    onStartListening()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("quick_sheet_3d_mic_orb")
                )

                LiveAudioWaveformCanvas(
                    phase = voiceState.phase,
                    audioLevel = voiceState.audioLevel
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (voiceState.phase == VoicePhase.LISTENING) {
                        FilledTonalButton(onClick = onStopListening) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إنهاء وإرسال")
                        }
                        OutlinedButton(onClick = onCancelListening) {
                            Icon(Icons.Default.MicOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إلغاء التسجيل")
                        }
                    } else {
                        TextButton(onClick = onRetryLast) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إعادة")
                        }
                        if (voiceState.messages.isNotEmpty()) {
                            TextButton(onClick = onClearChat) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("مسح")
                            }
                        }
                    }
                }
            }

            // Live partial transcript
            AnimatedVisibility(visible = voiceState.livePartialTranscript.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "الكلام الملتقط: ${voiceState.livePartialTranscript}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Pending confirmation gate card
            voiceState.pendingConfirmation?.let { pending ->
                VoiceConfirmationCard(
                    confirmation = pending,
                    onConfirm = onConfirmAction,
                    onCancel = onCancelAction
                )
            }

            // Latest assistant response with Speak button
            val latestBot = voiceState.messages.lastOrNull { !it.isUser }
            if (latestBot != null && voiceState.pendingConfirmation == null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = latestBot.engineBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = mamoColors.gold
                            )
                            IconButton(
                                onClick = {
                                    if (voiceState.isSpeaking) onStopSpeaking() else onSpeakText(latestBot.text)
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (voiceState.isSpeaking) Icons.Default.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "الاستماع للرد"
                                )
                            }
                        }
                        Text(text = latestBot.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Context quick suggestions
            if (voiceState.currentContext.quickVoiceExamples.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    voiceState.currentContext.quickVoiceExamples.forEach { sample ->
                        SuggestionChip(
                            onClick = { onSubmitText(sample) },
                            label = { Text(sample, maxLines = 1) }
                        )
                    }
                }
            }

            // Fallback text command box
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = typedCommand,
                    onValueChange = { typedCommand = it },
                    placeholder = { Text("اكتب أمرك أو سؤالك لتنفيذه محلياً...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("quick_sheet_command_input"),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (typedCommand.isNotBlank()) {
                                val cmd = typedCommand
                                typedCommand = ""
                                onSubmitText(cmd)
                            }
                        }
                    )
                )
                IconButton(
                    onClick = {
                        if (typedCommand.isNotBlank()) {
                            val cmd = typedCommand
                            typedCommand = ""
                            onSubmitText(cmd)
                        }
                    },
                    enabled = typedCommand.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("quick_sheet_send_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "إرسال",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
