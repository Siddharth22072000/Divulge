package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.OutputMode
import com.example.data.UiState
import com.example.data.VoiceNote
import com.example.data.formatDuration
import com.example.ui.DivulgeViewModel
import com.example.ui.components.IntentBadge
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

private val LIBRARY_FILTERS = listOf(
    "ALL" to "All",
    "PINNED" to "Pinned",
    OutputMode.CLEAN_NOTE.name to "Notes",
    OutputMode.ACTION_ITEMS.name to "Tasks",
    OutputMode.EMAIL.name to "Emails",
    OutputMode.MESSAGE.name to "Messages",
    OutputMode.SUMMARY.name to "Summaries",
    OutputMode.JOURNAL.name to "Journal"
)

@Composable
fun LibraryScreen(
    viewModel: DivulgeViewModel,
    onStartFirstNote: () -> Unit,
    onCopyText: (String) -> Unit,
    onShareNote: (VoiceNote) -> Unit,
    modifier: Modifier = Modifier
) {
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeLibraryFilter.collectAsStateWithLifecycle()
    val activeNoteId by viewModel.activeNoteId.collectAsStateWithLifecycle()

    val notesList = (notesState as? UiState.Success)?.data.orEmpty()
    val filteredNotes by remember(notesList, searchQuery, activeFilter) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase()
            notesList
                .filter { note ->
                    val filterMatches = when (activeFilter) {
                        "ALL" -> true
                        "PINNED" -> note.pinned
                        else -> note.outputMode == activeFilter
                    }
                    val queryMatches = q.isEmpty() ||
                        note.title.lowercase().contains(q) ||
                        note.formattedContent.lowercase().contains(q) ||
                        note.detectedIntent.lowercase().contains(q) ||
                        note.tags.any { it.lowercase().contains(q) }
                    filterMatches && queryMatches
                }
                .sortedWith(
                    compareByDescending<VoiceNote> { it.pinned }
                        .thenByDescending { (it.createdAt ?: Timestamp(0, 0)).seconds }
                )
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        if (isExpanded) {
            Row(modifier = Modifier.fillMaxSize()) {
                LibraryListPane(
                    notesState = notesState,
                    filteredNotes = filteredNotes,
                    totalNotes = notesList.size,
                    searchQuery = searchQuery,
                    activeFilter = activeFilter,
                    selectedNoteId = activeNoteId,
                    onSearchChange = viewModel::updateSearchQuery,
                    onFilterChange = viewModel::selectLibraryFilter,
                    onSelectNote = viewModel::openNote,
                    onTogglePin = viewModel::togglePin,
                    onStartFirstNote = onStartFirstNote,
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight()
                )
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    val selected = notesList.firstOrNull { it.id == activeNoteId }
                    if (selected != null) {
                        NoteDetailScreen(
                            note = selected,
                            viewModel = viewModel,
                            onBack = viewModel::closeNote,
                            onCopyText = onCopyText,
                            onShareNote = onShareNote,
                            showBackButton = false
                        )
                    } else {
                        Text(
                            text = "Select a voice note to read, edit, or transform.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(32.dp)
                        )
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LibraryListPane(
                    notesState = notesState,
                    filteredNotes = filteredNotes,
                    totalNotes = notesList.size,
                    searchQuery = searchQuery,
                    activeFilter = activeFilter,
                    selectedNoteId = activeNoteId,
                    onSearchChange = viewModel::updateSearchQuery,
                    onFilterChange = viewModel::selectLibraryFilter,
                    onSelectNote = viewModel::openNote,
                    onTogglePin = viewModel::togglePin,
                    onStartFirstNote = onStartFirstNote,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp)
                )
            }
        }
    }
}

@Composable
private fun LibraryListPane(
    notesState: UiState<List<VoiceNote>>,
    filteredNotes: List<VoiceNote>,
    totalNotes: Int,
    searchQuery: String,
    activeFilter: String,
    selectedNoteId: String?,
    onSearchChange: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onSelectNote: (String) -> Unit,
    onTogglePin: (VoiceNote) -> Unit,
    onStartFirstNote: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = stringResource(R.string.nav_library),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (totalNotes > 0) {
                    Text(
                        text = "$totalNotes ${if (totalNotes == 1) "NOTE" else "NOTES"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_notes_hint),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(LIBRARY_FILTERS) { (key, label) ->
                val selected = activeFilter == key
                FilterChip(
                    selected = selected,
                    onClick = { onFilterChange(key) },
                    label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("library_filter_${key.lowercase()}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    )
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        when (notesState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = notesState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            is UiState.Success -> {
                if (totalNotes == 0) {
                    EmptyLibraryState(
                        onStartFirstNote = onStartFirstNote,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                } else if (filteredNotes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No notes match your search or filter.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(filteredNotes, key = { it.id }) { note ->
                            VoiceNoteCard(
                                note = note,
                                isSelected = note.id == selectedNoteId,
                                onClick = { onSelectNote(note.id) },
                                onTogglePin = { onTogglePin(note) }
                            )
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
    onStartFirstNote: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_notes)
    } else {
        null
    }

    Column(
        modifier = modifier
            .padding(horizontal = 28.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 320.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_empty_notes,
                contentDescription = "Studio microphone beside clean note cards",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(24.dp))
            )
        }

        Spacer(Modifier.height(22.dp))

        Text(
            text = stringResource(R.string.empty_library_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.empty_library_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = onStartFirstNote,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .height(50.dp)
                .testTag("empty_state_record_button")
        ) {
            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.start_first_note))
        }
    }
}

@Composable
private fun VoiceNoteCard(
    note: VoiceNote,
    isSelected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    val timestamp = note.updatedAt ?: note.createdAt
    val dateLabel = remember(timestamp) {
        timestamp?.toDate()?.let {
            SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()).format(it)
        } ?: "Just now"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("note_card_${note.id}")
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IntentBadge(label = note.detectedIntent, emphasized = note.pinned)
                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.testTag("pin_note_${note.id}")
                ) {
                    Icon(
                        imageVector = if (note.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (note.pinned) "Unpin note" else "Pin note",
                        tint = if (note.pinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = note.formattedContent,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildString {
                            append(dateLabel)
                            if (note.durationSeconds > 0L) {
                                append(" · ")
                                append(formatDuration(note.durationSeconds))
                            }
                            append(" · ${note.wordCount}w")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (note.tags.isNotEmpty()) {
                        Text(
                            text = note.tags.take(2).joinToString(" ") { "#$it" },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
