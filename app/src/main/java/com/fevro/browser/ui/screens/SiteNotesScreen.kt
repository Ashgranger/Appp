package com.fevro.browser.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fevro.browser.data.PageHighlightClip
import com.fevro.browser.data.SiteNoteItem
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.WarningAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SiteNotesTab(val label: String) {
    CURRENT("This Site"),
    ALL("All Notes")
}

@Composable
fun SiteNotesScreen(
    initialHost: String,
    activePageHost: String?,
    isLivePage: Boolean,
    notes: List<SiteNoteItem>,
    onSaveBody: (host: String, body: String) -> Unit,
    onClipPageSelection: () -> Unit,
    onHighlightOnPage: (quote: String) -> Unit,
    onDeleteHighlight: (host: String, clipId: String) -> Unit,
    onDeleteNote: (host: String) -> Unit,
    onShareText: (String) -> Unit,
    onCopiedMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val clipboard = LocalClipboardManager.current
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    var selectedHost by remember(initialHost) { mutableStateOf(SiteNoteItem.normalizeHostKey(initialHost)) }
    var activeTab by remember { mutableStateOf(SiteNotesTab.CURRENT) }

    val activeNote = remember(notes, selectedHost) {
        notes.firstOrNull { it.host == selectedHost }
    }
    var draftBody by remember(selectedHost) { mutableStateOf(activeNote?.body.orEmpty()) }

    LaunchedEffect(activeNote?.body, selectedHost) {
        val latest = activeNote?.body.orEmpty()
        if (draftBody.isEmpty() && latest.isNotEmpty()) {
            draftBody = latest
        }
    }

    val isCurrentSiteSelected = isLivePage &&
        activePageHost != null &&
        SiteNoteItem.normalizeHostKey(activePageHost) == selectedHost

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (draftBody != activeNote?.body.orEmpty()) {
                                    onSaveBody(selectedHost, draftBody)
                                }
                                onClose()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("site_notes_close")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Site Notes")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Site Notes",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                            Text(
                                text = if (selectedHost == SiteNoteItem.GLOBAL_HOST) "Global Scratchpad" else selectedHost,
                                style = MonoCodeStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (activeNote != null && !activeNote.isEmpty) {
                            IconButton(
                                onClick = {
                                    val sharePayload = buildString {
                                        append(if (selectedHost == SiteNoteItem.GLOBAL_HOST) "Notes" else selectedHost)
                                        if (draftBody.isNotBlank()) {
                                            append("\n\n")
                                            append(draftBody.trim())
                                        }
                                        if (activeNote.highlights.isNotEmpty()) {
                                            append("\n\nHighlights:")
                                            activeNote.highlights.forEach { clip ->
                                                append("\n• “${clip.quote}”")
                                            }
                                        }
                                    }
                                    onShareText(sharePayload)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Share note")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = activeTab == SiteNotesTab.CURRENT,
                            onClick = { activeTab = SiteNotesTab.CURRENT },
                            label = {
                                Text(
                                    if (selectedHost == SiteNoteItem.GLOBAL_HOST) "Global" else selectedHost,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("site_notes_tab_current")
                        )
                        FilterChip(
                            selected = activeTab == SiteNotesTab.ALL,
                            onClick = {
                                if (draftBody != activeNote?.body.orEmpty()) {
                                    onSaveBody(selectedHost, draftBody)
                                }
                                activeTab = SiteNotesTab.ALL
                            },
                            label = { Text("All (${notes.size})") },
                            leadingIcon = {
                                Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("site_notes_tab_all")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            when (activeTab) {
                SiteNotesTab.CURRENT -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 680.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = draftBody,
                                onValueChange = { draftBody = it },
                                placeholder = { Text("Write notes for this site…") },
                                minLines = 5,
                                maxLines = 12,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("site_notes_editor")
                            )
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onSaveBody(selectedHost, draftBody) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("site_notes_save_button")
                                ) {
                                    Text("Save")
                                }
                                if (isLivePage) {
                                    FilledTonalButton(
                                        onClick = {
                                            if (draftBody != activeNote?.body.orEmpty()) {
                                                onSaveBody(selectedHost, draftBody)
                                            }
                                            onClipPageSelection()
                                        },
                                        modifier = Modifier.testTag("site_notes_clip_selection")
                                    ) {
                                        Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Clip Selection")
                                    }
                                }
                            }
                        }

                        val highlights = activeNote?.highlights.orEmpty()
                        if (highlights.isNotEmpty()) {
                            item {
                                Text(
                                    text = "CLIPPED QUOTES (${highlights.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            items(highlights, key = { it.id }) { clip ->
                                HighlightClipCard(
                                    clip = clip,
                                    timestampLabel = dateFmt.format(Date(clip.createdAt)),
                                    canHighlightOnPage = isCurrentSiteSelected,
                                    onHighlight = { onHighlightOnPage(clip.quote) },
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(clip.quote))
                                        onCopiedMessage("Quote copied")
                                    },
                                    onDelete = { onDeleteHighlight(selectedHost, clip.id) }
                                )
                            }
                        }
                    }
                }

                SiteNotesTab.ALL -> {
                    if (notes.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EditNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "No saved notes yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 680.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(notes, key = { it.host }) { note ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedHost = note.host
                                            draftBody = note.body
                                            activeTab = SiteNotesTab.CURRENT
                                        }
                                        .testTag("site_note_card_${note.host}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = if (note.host == SiteNoteItem.GLOBAL_HOST) "Global" else note.host,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (note.highlights.isNotEmpty()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = WarningAmber.copy(alpha = 0.16f)
                                                    ) {
                                                        Text(
                                                            text = "${note.highlights.size} clips",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = WarningAmber,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (note.previewLine.isNotBlank()) {
                                                Text(
                                                    text = note.previewLine,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = dateFmt.format(Date(note.updatedAt)),
                                                style = MonoCodeStyle.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteNote(note.host) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete note",
                                                tint = MaterialTheme.colorScheme.error
                                            )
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
}

@Composable
private fun HighlightClipCard(
    clip: PageHighlightClip,
    timestampLabel: String,
    canHighlightOnPage: Boolean,
    onHighlight: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(4.dp, 28.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(WarningAmber)
                )
                Text(
                    text = "“${clip.quote}”",
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = timestampLabel,
                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (canHighlightOnPage) {
                    OutlinedButton(
                        onClick = onHighlight,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Filled.Highlight, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Find", style = MaterialTheme.typography.labelSmall)
                    }
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy quote", modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Delete quote",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
