package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.OutputMode
import com.example.data.VoiceNote
import com.example.data.WritingTone
import com.example.data.formatDuration
import com.example.ui.DivulgeViewModel
import com.example.ui.components.ActionItemsList
import com.example.ui.components.IntentBadge
import com.example.ui.components.ModePillRow
import com.example.ui.components.TonePillRow

@Composable
fun NoteDetailScreen(
    note: VoiceNote,
    viewModel: DivulgeViewModel,
    onBack: () -> Unit,
    onCopyText: (String) -> Unit,
    onShareNote: (VoiceNote) -> Unit,
    showBackButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = showBackButton) { onBack() }

    val isReformatting by viewModel.isReformattingNote.collectAsStateWithLifecycle()

    var showingRaw by remember(note.id) { mutableStateOf(false) }
    var isEditing by remember(note.id) { mutableStateOf(false) }
    var editedTitle by remember(note.id, note.title) { mutableStateOf(note.title) }
    var editedBody by remember(note.id, note.formattedContent) { mutableStateOf(note.formattedContent) }
    var showTransformPanel by remember(note.id) { mutableStateOf(false) }
    var transformMode by remember(note.id, note.outputMode) { mutableStateOf(note.resolvedMode) }
    var transformTone by remember(note.id, note.tone) { mutableStateOf(note.resolvedTone) }
    var transformPrompt by remember(note.id) { mutableStateOf("") }
    var checkedActions by remember(note.id) { mutableStateOf(setOf<Int>()) }
    var confirmDelete by remember(note.id) { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (showBackButton) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("note_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to library"
                        )
                    }
                } else {
                    Spacer(Modifier.width(12.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.togglePin(note) },
                        modifier = Modifier.testTag("detail_pin_button")
                    ) {
                        Icon(
                            imageVector = if (note.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (note.pinned) "Unpin" else "Pin",
                            tint = if (note.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            if (isEditing) {
                                viewModel.saveManualEdit(note, editedTitle, editedBody)
                                isEditing = false
                            } else {
                                isEditing = true
                                showingRaw = false
                            }
                        },
                        modifier = Modifier.testTag("detail_edit_button")
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Rounded.Check else Icons.Rounded.Edit,
                            contentDescription = if (isEditing) "Save edits" else "Edit note",
                            tint = if (isEditing) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.testTag("detail_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete note",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IntentBadge(label = note.detectedIntent)
                    Text(
                        text = buildString {
                            append(note.resolvedTone.label)
                            if (note.durationSeconds > 0L) {
                                append(" · ")
                                append(formatDuration(note.durationSeconds))
                            }
                            append(" · ${note.wordCount} words")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isEditing) {
                    OutlinedTextField(
                        value = editedTitle,
                        onValueChange = { editedTitle = it.take(160) },
                        label = { Text("Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_title_input")
                    )
                } else {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                // Formatted vs Raw Transcript Toggle
                if (!isEditing && note.rawTranscript.isNotBlank() && note.rawTranscript != note.formattedContent) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !showingRaw,
                            onClick = { showingRaw = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(stringResource(R.string.formatted_output_label))
                        }
                        SegmentedButton(
                            selected = showingRaw,
                            onClick = { showingRaw = true },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(stringResource(R.string.raw_transcript_label))
                        }
                    }
                }

                if (isEditing) {
                    OutlinedTextField(
                        value = editedBody,
                        onValueChange = { editedBody = it.take(30000) },
                        label = { Text("Note content") },
                        minLines = 6,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_body_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                editedTitle = note.title
                                editedBody = note.formattedContent
                                isEditing = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(stringResource(R.string.cancel_action))
                        }
                        Button(
                            onClick = {
                                viewModel.saveManualEdit(note, editedTitle, editedBody)
                                isEditing = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_note_edit_button")
                        ) {
                            Text("Save changes")
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = if (showingRaw) note.rawTranscript else note.formattedContent,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        )
                    }
                }

                // Quick Copy / Share / Transform Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onCopyText(if (showingRaw) note.rawTranscript else note.formattedContent)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_copy_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.copy_action))
                    }
                    FilledTonalButton(
                        onClick = { onShareNote(note) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("detail_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.share_action), modifier = Modifier.size(18.dp))
                    }
                    FilledTonalButton(
                        onClick = { showTransformPanel = !showTransformPanel },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("detail_transform_toggle")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "Transform with AI", modifier = Modifier.size(18.dp))
                    }
                }

                // AI Transform / Reformat Panel
                AnimatedVisibility(visible = showTransformPanel) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "TRANSFORM WITH AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            ModePillRow(
                                selectedMode = transformMode,
                                onSelect = { transformMode = it }
                            )
                            TonePillRow(
                                selectedTone = transformTone,
                                onSelect = { transformTone = it },
                                contentPadding = PaddingValues(horizontal = 16.dp)
                            )
                            OutlinedTextField(
                                value = transformPrompt,
                                onValueChange = { transformPrompt = it.take(500) },
                                placeholder = { Text("Custom tweak (e.g., condense to 2 sentences)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .testTag("detail_transform_input")
                            )
                            Button(
                                onClick = {
                                    viewModel.reformatExistingNote(
                                        note = note,
                                        mode = transformMode,
                                        tone = transformTone,
                                        instruction = transformPrompt.trim()
                                    )
                                },
                                enabled = !isReformatting,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .height(48.dp)
                                    .testTag("apply_detail_transform_button")
                            ) {
                                if (isReformatting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Regenerate note")
                                }
                            }
                        }
                    }
                }

                if (note.actionItems.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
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
                }

                if (note.tags.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        note.tags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_note_title)) },
            text = { Text(stringResource(R.string.delete_note_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.deleteNote(note.id)
                    },
                    modifier = Modifier.testTag("confirm_delete_note_button")
                ) {
                    Text(
                        stringResource(R.string.delete_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        )
    }
}
