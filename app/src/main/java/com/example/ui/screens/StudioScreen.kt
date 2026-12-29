package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.OutputMode
import com.example.data.StudioPhase
import com.example.data.VoiceNote
import com.example.data.WritingTone
import com.example.data.formatDuration
import com.example.ui.DivulgeViewModel
import com.example.ui.components.ActionItemsList
import com.example.ui.components.DivulgeLogoMark
import com.example.ui.components.FloatingBubbleCard
import com.example.ui.components.IntentBadge
import com.example.ui.components.LiveWaveformCanvas
import com.example.ui.components.ModePillRow
import com.example.ui.components.TonePillRow

@Composable
fun StudioScreen(
    viewModel: DivulgeViewModel,
    onCopyText: (String) -> Unit,
    onShareNote: (VoiceNote) -> Unit,
    onOpenNote: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val studioPhase by viewModel.studioPhase.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val selectedTone by viewModel.selectedTone.collectAsStateWithLifecycle()
    val customInstruction by viewModel.customInstruction.collectAsStateWithLifecycle()
    val typedInput by viewModel.typedInput.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val elapsedSeconds by viewModel.elapsedSeconds.collectAsStateWithLifecycle()
    val waveform by viewModel.waveform.collectAsStateWithLifecycle()

    var showTypeComposer by remember { mutableStateOf(false) }
    var showTuneOptions by remember { mutableStateOf(false) }
    var permissionDeniedBanner by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedBanner = false
            viewModel.startVoiceRecording()
        } else {
            permissionDeniedBanner = true
            showTypeComposer = true
        }
    }

    val startRecordingSafely = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            permissionDeniedBanner = false
            viewModel.startVoiceRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp)
        ) {
            // Minimal Editorial Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DivulgeLogoMark(modifier = Modifier.size(width = 26.dp, height = 20.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                IconButton(
                    onClick = { showTuneOptions = !showTuneOptions },
                    modifier = Modifier.testTag("toggle_tune_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Tone and instruction options",
                        tint = if (showTuneOptions || customInstruction.isNotBlank()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            // Intent Mode Carousel
            ModePillRow(
                selectedMode = selectedMode,
                onSelect = viewModel::selectMode
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = selectedMode.hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            // Expandable Tone & Custom Instruction Drawer
            AnimatedVisibility(visible = showTuneOptions) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "TONE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    TonePillRow(
                        selectedTone = selectedTone,
                        onSelect = viewModel::selectTone
                    )
                    OutlinedTextField(
                        value = customInstruction,
                        onValueChange = viewModel::updateCustomInstruction,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.custom_instruction_hint),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        singleLine = false,
                        maxLines = 2,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .testTag("custom_instruction_input")
                    )
                }
            }

            // Permission rationale card
            AnimatedVisibility(visible = permissionDeniedBanner) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.mic_permission_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.mic_permission_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        TextButton(
                            onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            modifier = Modifier.testTag("retry_mic_permission_button")
                        ) {
                            Text(stringResource(R.string.grant_permission))
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Main Interactive Stage Card
            AnimatedContent(
                targetState = studioPhase,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = spring())) togetherWith
                        (fadeOut(tween(150)) + scaleOut(targetScale = 0.97f))
                },
                label = "studio_phase",
                modifier = Modifier.padding(horizontal = 20.dp)
            ) { phase ->
                when (phase) {
                    is StudioPhase.DraftReady -> {
                        DraftResultCard(
                            note = phase.note,
                            currentMode = selectedMode,
                            currentTone = selectedTone,
                            onCopy = { onCopyText(phase.note.formattedContent) },
                            onShare = { onShareNote(phase.note) },
                            onOpenFull = { onOpenNote(phase.note.id) },
                            onRefine = { mode, tone, prompt ->
                                viewModel.refineDraft(mode, tone, prompt)
                            },
                            onNewRecording = {
                                viewModel.resetStudio()
                            }
                        )
                    }

                    else -> {
                        RecordingHeroCard(
                            phase = phase,
                            isRecording = isRecording,
                            elapsedSeconds = elapsedSeconds,
                            waveform = waveform,
                            selectedMode = selectedMode,
                            selectedTone = selectedTone,
                            onStartRecord = startRecordingSafely,
                            onStopAndDivulge = viewModel::stopAndTranscribe,
                            onCancelRecord = viewModel::cancelVoiceRecording,
                            onDismissError = viewModel::resetStudio
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Quick Floating Bubble Toggle (use Divulge over any app)
            FloatingBubbleCard(
                compact = true,
                onBeforeStart = { viewModel.syncOverlayPreferences(context) },
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Spacer(Modifier.height(12.dp))

            // Quick Type / Paste Rough Text Composer (Wispr-style universal text cleaner)
            if (studioPhase !is StudioPhase.Recording && studioPhase !is StudioPhase.Processing) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTypeComposer = !showTypeComposer }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("toggle_type_composer"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.type_instead_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                imageVector = if (showTypeComposer) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showTypeComposer) "Collapse text input" else "Expand text input",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = showTypeComposer) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = typedInput,
                                    onValueChange = viewModel::updateTypedInput,
                                    placeholder = {
                                        Text(
                                            text = "e.g., \"hey tell sam i can't make thursday's sync, maybe friday 10am works, also remind me to send the pitch deck\"",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    minLines = 3,
                                    maxLines = 7,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("typed_rough_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${selectedMode.shortLabel} · ${selectedTone.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = viewModel::transformTypedText,
                                        enabled = typedInput.isNotBlank(),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("transform_text_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.transform_text_cta))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingHeroCard(
    phase: StudioPhase,
    isRecording: Boolean,
    elapsedSeconds: Int,
    waveform: List<Float>,
    selectedMode: OutputMode,
    selectedTone: WritingTone,
    onStartRecord: () -> Unit,
    onStopAndDivulge: () -> Unit,
    onCancelRecord: () -> Unit,
    onDismissError: () -> Unit
) {
    val isProcessing = phase is StudioPhase.Processing
    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isRecording) 1.5.dp else 1.dp,
            color = if (isRecording) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            if (isRecording) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else if (isProcessing) {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
                            },
                            MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Status Pill
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = when {
                            isRecording -> "LIVE · ${formatDuration(elapsedSeconds.toLong())}"
                            isProcessing -> "PROCESSING"
                            phase is StudioPhase.Error -> "ATTENTION"
                            else -> "${selectedMode.shortLabel.uppercase()} · ${selectedTone.label.uppercase()}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            isRecording -> MaterialTheme.colorScheme.primary
                            isProcessing -> MaterialTheme.colorScheme.secondary
                            phase is StudioPhase.Error -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = when {
                        isRecording -> stringResource(R.string.listening_now)
                        isProcessing -> (phase as StudioPhase.Processing).label
                        phase is StudioPhase.Error -> "Something interrupted"
                        else -> "What's on your mind?"
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = when {
                        isRecording -> "Ramble freely — Divulge cleans fillers and understands your intent."
                        isProcessing -> "Applying ${selectedMode.label} formatting with ${selectedTone.label.lowercase()} tone."
                        phase is StudioPhase.Error -> (phase as StudioPhase.Error).message
                        else -> "Tap the mic and talk naturally. Get a clean note, email, task list, or reply in seconds."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (phase is StudioPhase.Error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(26.dp))

                // Acoustic Waveform
                LiveWaveformCanvas(
                    waveform = waveform,
                    isRecording = isRecording,
                    isProcessing = isProcessing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                )

                Spacer(Modifier.height(28.dp))

                // Primary Mic / Stop Action
                if (isProcessing) {
                    Box(
                        modifier = Modifier.size(84.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(56.dp),
                            color = MaterialTheme.colorScheme.secondary,
                            strokeWidth = 3.5.dp
                        )
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(110.dp)
                    ) {
                        if (isRecording) {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .scale(pulseScale)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                        CircleShape
                                    )
                            )
                        }
                        Surface(
                            onClick = {
                                if (isRecording) onStopAndDivulge() else onStartRecord()
                            },
                            shape = CircleShape,
                            color = if (isRecording) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .size(82.dp)
                                .testTag(if (isRecording) "stop_recording_button" else "start_recording_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = if (isRecording) {
                                        stringResource(R.string.stop_and_divulge)
                                    } else {
                                        stringResource(R.string.tap_to_record)
                                    },
                                    tint = if (isRecording) {
                                        MaterialTheme.colorScheme.onError
                                    } else {
                                        MaterialTheme.colorScheme.onPrimary
                                    },
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (isRecording) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onCancelRecord,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("discard_recording_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.cancel_recording))
                        }
                        Button(
                            onClick = onStopAndDivulge,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("finish_and_divulge_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.stop_and_divulge))
                        }
                    }
                } else if (phase is StudioPhase.Error) {
                    TextButton(
                        onClick = onDismissError,
                        modifier = Modifier.testTag("dismiss_studio_error_button")
                    ) {
                        Text("Try again")
                    }
                } else if (!isProcessing) {
                    Text(
                        text = stringResource(R.string.tap_to_record),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DraftResultCard(
    note: VoiceNote,
    currentMode: OutputMode,
    currentTone: WritingTone,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpenFull: () -> Unit,
    onRefine: (OutputMode, WritingTone, String) -> Unit,
    onNewRecording: () -> Unit
) {
    var showRaw by remember(note.id) { mutableStateOf(false) }
    var checkedActions by remember(note.id) { mutableStateOf(setOf<Int>()) }
    var showQuickRefine by remember(note.id) { mutableStateOf(false) }
    var refineInput by remember(note.id) { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("draft_result_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IntentBadge(label = note.detectedIntent)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.saved_indicator),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Text(
                text = note.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = note.formattedContent,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                )
            }

            if (note.actionItems.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.action_items_label).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ActionItemsList(
                        items = note.actionItems,
                        checkedIndices = checkedActions,
                        onToggle = { idx ->
                            checkedActions = if (idx in checkedActions) checkedActions - idx else checkedActions + idx
                        }
                    )
                }
            }

            if (note.rawTranscript.isNotBlank() && note.rawTranscript != note.formattedContent) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRaw = !showRaw }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.raw_transcript_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (showRaw) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle raw transcript",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AnimatedVisibility(visible = showRaw) {
                        Text(
                            text = note.rawTranscript,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        )
                    }
                }
            }

            // Primary Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCopy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("copy_draft_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.copy_action))
                }
                FilledTonalButton(
                    onClick = onShare,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("share_draft_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.share_action), modifier = Modifier.size(18.dp))
                }
                FilledTonalButton(
                    onClick = { showQuickRefine = !showQuickRefine },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("refine_draft_toggle")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refine output", modifier = Modifier.size(18.dp))
                }
            }

            AnimatedVisibility(visible = showQuickRefine) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = refineInput,
                        onValueChange = { refineInput = it.take(500) },
                        placeholder = {
                            Text("e.g., make it shorter, friendlier, or turn into an email")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("refine_draft_input")
                    )
                    Button(
                        onClick = {
                            onRefine(currentMode, currentTone, refineInput.trim())
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("apply_refine_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Regenerate as ${currentMode.shortLabel}")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onOpenFull,
                    modifier = Modifier.testTag("open_draft_detail_button")
                ) {
                    Text("Open editor")
                }
                TextButton(
                    onClick = onNewRecording,
                    modifier = Modifier.testTag("new_recording_button")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Record another")
                }
            }
        }
    }
}
