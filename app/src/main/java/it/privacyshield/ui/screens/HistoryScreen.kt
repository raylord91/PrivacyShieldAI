package it.privacyshield.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.privacyshield.R
import it.privacyshield.domain.model.DictionaryEntry
import it.privacyshield.domain.model.EntityCategory
import it.privacyshield.domain.model.SessionRecord
import it.privacyshield.ui.theme.LocalAccessibilityExtras
import it.privacyshield.ui.theme.categoryColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    sessions: List<SessionRecord>,
    onOpenInWorkspace: (SessionRecord) -> Unit,
    onCloneSession: (SessionRecord) -> Unit,
    onRenameSession: (String, String) -> Unit,
    onDeleteSession: (SessionRecord) -> Unit,
    onUpdateDictionaryEntry: (SessionRecord, DictionaryEntry) -> Unit,
    onDeleteDictionaryEntry: (SessionRecord, String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<SessionRecord?>(null) }
    var dictTarget by remember { mutableStateOf<SessionRecord?>(null) }

    val filtered = remember(sessions, query) {
        val locale = Locale.getDefault()
        val q = query.trim().lowercase(locale)
        if (q.isEmpty()) sessions
        else sessions.filter { s ->
            s.title.lowercase(locale).contains(q) ||
                s.shortCode.lowercase(Locale.ROOT).contains(q) ||
                s.id.lowercase(Locale.ROOT).contains(q) ||
                s.dictionary.any {
                    it.realValue.lowercase(locale).contains(q) ||
                        it.tag.lowercase(Locale.ROOT).contains(q)
                }
        }
    }

    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.history_title),
            style = MaterialTheme.typography.headlineMedium
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            label = { Text(stringResource(R.string.history_search_label)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_field")
        )

        if (filtered.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = stringResource(
                            if (sessions.isEmpty()) R.string.history_empty_title else R.string.history_empty_search
                        ),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.history_empty_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { session ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("session_card_${session.shortCode}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (session.isEphemeral) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.errorContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Default.Bolt,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(12.dp),
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.history_ram_badge),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${session.shortCode} • ${session.id}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.history_meta_fmt,
                                            dateFormatter.format(Date(session.lastUsedAt)),
                                            stringResource(session.preset.labelRes),
                                            session.dictionary.size,
                                            session.lastPrivacyScore
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenInWorkspace(session) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.padding(2.dp))
                                    Text(stringResource(R.string.action_open))
                                }
                                OutlinedButton(
                                    onClick = { dictTarget = session },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.padding(2.dp))
                                    Text(stringResource(R.string.history_dict_btn))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(onClick = { renameTarget = session }) {
                                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.history_cd_rename))
                                }
                                IconButton(onClick = { onCloneSession(session) }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.history_cd_clone))
                                }
                                IconButton(onClick = { onDeleteSession(session) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.history_cd_delete),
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

    renameTarget?.let { session ->
        var newTitle by remember(session) { mutableStateOf(session.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.history_rename_title)) },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text(stringResource(R.string.history_rename_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameSession(session.id, newTitle)
                        renameTarget = null
                    },
                    enabled = newTitle.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Keep dictTarget synchronized with latest session state
    val currentDictSession = dictTarget?.let { target ->
        sessions.firstOrNull { it.id == target.id } ?: target
    }
    currentDictSession?.let { session ->
        DictionaryEditorDialog(
            session = session,
            onDismiss = { dictTarget = null },
            onUpdateEntry = { updated -> onUpdateDictionaryEntry(session, updated) },
            onDeleteEntry = { entryId -> onDeleteDictionaryEntry(session, entryId) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DictionaryEditorDialog(
    session: SessionRecord,
    onDismiss: () -> Unit,
    onUpdateEntry: (DictionaryEntry) -> Unit,
    onDeleteEntry: (String) -> Unit
) {
    val extras = LocalAccessibilityExtras.current
    var editingEntry by remember { mutableStateOf<DictionaryEntry?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_dict_title, session.shortCode)) },
        text = {
            if (session.dictionary.isEmpty()) {
                Text(stringResource(R.string.history_dict_empty))
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    session.dictionary.forEach { entry ->
                        val c = categoryColor(entry.category, extras.isDark, extras.highContrast)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val badgeLabel = stringResource(
                                        if (extras.extendedBadgeLabels) entry.category.extendedLabelRes
                                        else entry.category.shortBadgeRes
                                    )
                                    Text(
                                        text = "${entry.tag} • $badgeLabel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = entry.realValue,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (!entry.shiftedDateValue.isNullOrBlank()) {
                                        Text(
                                            text = stringResource(R.string.history_dict_shifted, entry.shiftedDateValue),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = { editingEntry = entry }) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.history_dict_cd_edit))
                                    }
                                    IconButton(onClick = { onDeleteEntry(entry.id) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.history_dict_cd_delete),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    )

    editingEntry?.let { entry ->
        var valueText by remember(entry) { mutableStateOf(entry.realValue) }
        var category by remember(entry) { mutableStateOf(entry.category) }

        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = { Text(stringResource(R.string.history_dict_edit_title, entry.tag)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { valueText = it },
                        label = { Text(stringResource(R.string.history_dict_edit_value_label)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider()
                    Text(stringResource(R.string.history_dict_edit_cat_label), style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EntityCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(stringResource(cat.shortBadgeRes)) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateEntry(entry.copy(realValue = valueText.trim(), category = category))
                        editingEntry = null
                    },
                    enabled = valueText.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingEntry = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}
