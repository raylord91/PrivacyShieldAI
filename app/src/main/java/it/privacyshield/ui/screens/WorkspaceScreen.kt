package it.privacyshield.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import it.privacyshield.R
import it.privacyshield.domain.model.AppPreferences
import it.privacyshield.domain.model.DetectedSpan
import it.privacyshield.domain.model.DictionaryEntry
import it.privacyshield.domain.model.EntityCategory
import it.privacyshield.domain.model.PrivacyScoreLevel
import it.privacyshield.domain.model.ProtectionPreset
import it.privacyshield.domain.model.RehydrationSegment
import it.privacyshield.ui.theme.LocalAccessibilityExtras
import it.privacyshield.ui.theme.MonoFontFamily
import it.privacyshield.ui.theme.categoryColor
import it.privacyshield.ui.viewmodel.MainViewModel
import it.privacyshield.ui.viewmodel.WorkspaceMode
import it.privacyshield.ui.viewmodel.WorkspacePane
import it.privacyshield.ui.viewmodel.WorkspaceUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceScreen(
    state: WorkspaceUiState,
    preferences: AppPreferences,
    autoWipeRemaining: Int?,
    viewModel: MainViewModel,
    onLockClick: () -> Unit
) {
    val extras = LocalAccessibilityExtras.current
    var selectedSpanForEdit by remember { mutableStateOf<DetectedSpan?>(null) }
    var showManualTagDialog by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    val exportAnonTxtName = stringResource(R.string.export_filename_anonymized_txt)
    val exportAnonDocxName = stringResource(R.string.export_filename_anonymized_docx)
    val exportAnonPdfName = stringResource(R.string.export_filename_anonymized_pdf)
    val exportRehydPdfName = stringResource(R.string.export_filename_rehydrated_pdf)

    val fileImporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importDocument(it) } }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.openOcrWithImage(it) } }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let { viewModel.exportWorkspaceOutput(it, "txt", state.mode == WorkspaceMode.REHYDRATE) } }

    val exportDocxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    ) { uri -> uri?.let { viewModel.exportWorkspaceOutput(it, "docx", state.mode == WorkspaceMode.REHYDRATE) } }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> uri?.let { viewModel.exportWorkspaceOutput(it, "pdf", state.mode == WorkspaceMode.REHYDRATE) } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header bar with active session badge + Lock button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = stringResource(R.string.app_name),
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = state.activeSession?.let { "${it.shortCode} • ${it.title}" }
                            ?: stringResource(R.string.workspace_no_active_session),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.activeSession != null) {
                    TextButton(
                        onClick = { viewModel.startFreshSession() },
                        modifier = Modifier.testTag("workspace_new_session_button")
                    ) {
                        Text(stringResource(R.string.workspace_new_session_btn))
                    }
                }
                IconButton(
                    onClick = onLockClick,
                    modifier = Modifier.testTag("workspace_lock_button")
                ) {
                    Icon(Icons.Default.Lock, contentDescription = stringResource(R.string.workspace_cd_lock))
                }
            }
        }

        // Auto-wipe visible clipboard timer banner
        if (autoWipeRemaining != null) {
            Surface(
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.workspace_autowipe_banner, autoWipeRemaining),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = { viewModel.clipboardManager.wipeClipboardNow() },
                        modifier = Modifier.testTag("workspace_wipe_clipboard_now")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.padding(2.dp))
                        Text(stringResource(R.string.workspace_wipe_now_btn))
                    }
                }
            }
        }

        // Compact Anonimizza / Re-idrata Switcher
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            WorkspaceMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.mode == mode,
                    onClick = { viewModel.setWorkspaceMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, WorkspaceMode.entries.size),
                    modifier = Modifier.testTag("mode_switch_${mode.name}")
                ) {
                    Text(stringResource(mode.labelRes))
                }
            }
        }

        if (state.mode == WorkspaceMode.ANONYMIZE) {
            // Ephemeral Mode Card ("Usa e getta")
            Surface(
                color = if (state.isEphemeral) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = if (state.isEphemeral) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.workspace_ephemeral_title),
                                style = MaterialTheme.typography.labelLarge
                            )
                            val ttlLabel = state.ephemeralRemainingSeconds?.let { sec ->
                                stringResource(R.string.workspace_ephemeral_countdown, sec / 60, sec % 60)
                            } ?: stringResource(R.string.workspace_ephemeral_ttl_info, preferences.ephemeralTtlMinutes)
                            Text(
                                text = ttlLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.activeSession?.isEphemeral == true) {
                            IconButton(
                                onClick = { viewModel.destroyActiveEphemeralSession() },
                                modifier = Modifier.testTag("ephemeral_destroy_now")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = stringResource(R.string.workspace_cd_destroy_ephemeral),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Switch(
                            checked = state.isEphemeral,
                            onCheckedChange = { viewModel.toggleEphemeralMode(it) },
                            modifier = Modifier.testTag("ephemeral_mode_switch")
                        )
                    }
                }
            }

            // Preset pills row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProtectionPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = state.activePreset == preset,
                        onClick = { viewModel.setPreset(preset) },
                        label = { Text(stringResource(preset.labelRes)) },
                        modifier = Modifier.testTag("preset_chip_${preset.name}")
                    )
                }
            }

            // Compact Input / Anteprima Switcher
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                WorkspacePane.entries.forEachIndexed { index, pane ->
                    SegmentedButton(
                        selected = state.pane == pane,
                        onClick = { viewModel.setWorkspacePane(pane) },
                        shape = SegmentedButtonDefaults.itemShape(index, WorkspacePane.entries.size),
                        modifier = Modifier.testTag("pane_switch_${pane.name}")
                    ) {
                        Text(stringResource(pane.labelRes))
                    }
                }
            }

            if (state.isProcessing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.pane == WorkspacePane.INPUT) {
                // Quick Input Action Bar (Paste, File, OCR, Voice)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = {
                            viewModel.clipboardManager.readClipboardText()?.let {
                                viewModel.updateInputText(it)
                            }
                        },
                        label = { Text(stringResource(R.string.workspace_chip_paste)) },
                        leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null) },
                        modifier = Modifier.testTag("workspace_paste_chip")
                    )
                    AssistChip(
                        onClick = {
                            fileImporter.launch(
                                arrayOf(
                                    "text/plain",
                                    "text/markdown",
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                )
                            )
                        },
                        label = { Text(stringResource(R.string.workspace_chip_import)) },
                        leadingIcon = { Icon(Icons.Default.FileOpen, contentDescription = null) },
                        modifier = Modifier.testTag("workspace_import_chip")
                    )
                    AssistChip(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        label = { Text(stringResource(R.string.workspace_chip_ocr)) },
                        leadingIcon = { Icon(Icons.Default.DocumentScanner, contentDescription = null) },
                        modifier = Modifier.testTag("workspace_ocr_chip")
                    )
                    AssistChip(
                        onClick = { viewModel.setVoiceDialogVisible(true) },
                        label = { Text(stringResource(R.string.workspace_chip_voice)) },
                        leadingIcon = { Icon(Icons.Default.Mic, contentDescription = null) },
                        modifier = Modifier.testTag("workspace_voice_chip")
                    )
                }

                OutlinedTextField(
                    value = state.inputText,
                    onValueChange = { viewModel.updateInputText(it) },
                    label = { Text(stringResource(R.string.workspace_input_label)) },
                    placeholder = { Text(stringResource(R.string.workspace_input_placeholder)) },
                    minLines = 7,
                    maxLines = 14,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workspace_input_field")
                )

                Button(
                    onClick = { viewModel.runAnonymization(switchToPreview = true) },
                    enabled = state.inputText.isNotBlank() && !state.isProcessing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("workspace_anonymize_button")
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text(stringResource(R.string.workspace_anonymize_btn))
                }
            } else {
                // Interactive Diff & Tag Editor Preview Pane
                val result = state.anonymizationResult
                if (result == null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.workspace_empty_preview_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.workspace_empty_preview_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    // Privacy Score Gauge Card + Quasi-identifier warnings
                    val scoreColor = when (result.privacyScore.level) {
                        PrivacyScoreLevel.ELEVATO -> Color(0xFF10B981)
                        PrivacyScoreLevel.MODERATO -> Color(0xFFF59E0B)
                        PrivacyScoreLevel.BASSO -> Color(0xFFEF4444)
                    }
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = scoreColor.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.workspace_privacy_score_fmt,
                                        result.privacyScore.score,
                                        stringResource(result.privacyScore.level.labelRes)
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scoreColor
                                )
                                Text(
                                    text = stringResource(
                                        if (result.usedSlm) R.string.workspace_engine_slm else R.string.workspace_engine_det
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { result.privacyScore.score / 100f },
                                color = scoreColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            result.privacyScore.warnings.forEach { warning ->
                                val warningText = warning.countArg?.let { count ->
                                    stringResource(warning.messageRes, count)
                                } ?: stringResource(warning.messageRes)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = warningText,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    // Inline colored AnnotatedString output
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            val annotated = remember(result, extras.isDark, extras.highContrast) {
                                buildAnnotatedAnonymizedString(
                                    originalText = state.inputText,
                                    spans = result.spans,
                                    isDark = extras.isDark,
                                    highContrast = extras.highContrast
                                )
                            }
                            Text(
                                text = annotated,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }

                    // Interactive Tag Chips + Manual Tagging button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.workspace_tags_header, result.spans.size),
                            style = MaterialTheme.typography.labelLarge
                        )
                        TextButton(
                            onClick = { showManualTagDialog = true },
                            modifier = Modifier.testTag("workspace_manual_tag_button")
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.padding(2.dp))
                            Text(stringResource(R.string.workspace_manual_tag_btn))
                        }
                    }

                    val uniqueSpans = remember(result.spans) {
                        result.spans.distinctBy { "${it.tag}_${it.originalText}" }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        uniqueSpans.forEach { span ->
                            val chipColor = categoryColor(span.category, extras.isDark, extras.highContrast)
                            val badgeName = stringResource(
                                if (extras.extendedBadgeLabels) span.category.extendedLabelRes else span.category.shortBadgeRes
                            )
                            AssistChip(
                                onClick = { selectedSpanForEdit = span },
                                label = {
                                    Text(
                                        text = "${span.shiftedText ?: span.tag} ($badgeName): ${span.originalText.take(18)}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = chipColor.copy(alpha = 0.14f),
                                    labelColor = chipColor
                                ),
                                modifier = Modifier.testTag("tag_chip_${span.tag}")
                            )
                        }
                    }

                    // Include #CTX footer toggle + Copy + Export
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(
                                R.string.workspace_ctx_footer_toggle,
                                state.activeSession?.shortCode ?: "#CTX"
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = state.includeCtxFooter,
                            onCheckedChange = { viewModel.setIncludeCtxFooter(it) },
                            modifier = Modifier.testTag("workspace_ctx_footer_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.copyAnonymizedText() },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("workspace_copy_anonymized_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(Modifier.padding(3.dp))
                            Text(stringResource(R.string.workspace_copy_secure_btn))
                        }
                        Box {
                            OutlinedButton(
                                onClick = { showExportMenu = true },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("workspace_export_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.padding(3.dp))
                                Text(stringResource(R.string.action_export))
                            }
                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.workspace_export_txt)) },
                                    onClick = {
                                        showExportMenu = false
                                        exportTxtLauncher.launch(exportAnonTxtName)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.workspace_export_docx)) },
                                    onClick = {
                                        showExportMenu = false
                                        exportDocxLauncher.launch(exportAnonDocxName)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.workspace_export_pdf)) },
                                    onClick = {
                                        showExportMenu = false
                                        exportPdfLauncher.launch(exportAnonPdfName)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // RE-IDRATA MODE
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = {
                        viewModel.clipboardManager.readClipboardText()?.let {
                            viewModel.updateRehydrationInput(it)
                        }
                    },
                    label = { Text(stringResource(R.string.workspace_rehydrate_paste_chip)) },
                    leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null) },
                    modifier = Modifier.testTag("rehydrate_paste_chip")
                )
            }

            OutlinedTextField(
                value = state.rehydrationInput,
                onValueChange = { viewModel.updateRehydrationInput(it) },
                label = { Text(stringResource(R.string.workspace_rehydrate_input_label)) },
                placeholder = { Text(stringResource(R.string.workspace_rehydrate_placeholder)) },
                minLines = 5,
                maxLines = 10,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rehydrate_input_field")
            )

            val rehyd = state.rehydrationResult
            if (rehyd != null && state.rehydrationInput.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(
                                    R.string.workspace_rehydrate_session_fmt,
                                    rehyd.matchedSessionShortCode ?: stringResource(R.string.workspace_rehydrate_none)
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(
                                    R.string.workspace_rehydrate_counts_fmt,
                                    rehyd.restoredCount,
                                    rehyd.unmappedCount
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        val annotatedRehyd = remember(rehyd) {
                            buildAnnotatedString {
                                rehyd.segments.forEach { seg ->
                                    when (seg.status) {
                                        RehydrationSegment.SegmentStatus.PLAIN -> append(seg.text)
                                        RehydrationSegment.SegmentStatus.RESTORED -> {
                                            withStyle(
                                                SpanStyle(
                                                    color = Color(0xFF065F46),
                                                    background = Color(0xFF10B981).copy(alpha = 0.22f),
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            ) {
                                                append(seg.text)
                                            }
                                        }
                                        RehydrationSegment.SegmentStatus.UNMAPPED_TAG -> {
                                            withStyle(
                                                SpanStyle(
                                                    color = Color(0xFFB91C1C),
                                                    background = Color(0xFFEF4444).copy(alpha = 0.22f),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            ) {
                                                append(seg.text)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Text(text = annotatedRehyd, style = MaterialTheme.typography.bodyLarge)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.copyRehydratedText() },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("rehydrate_copy_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                        Spacer(Modifier.padding(3.dp))
                        Text(stringResource(R.string.workspace_copy_rehydrated_btn))
                    }
                    OutlinedButton(
                        onClick = { exportPdfLauncher.launch(exportRehydPdfName) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("rehydrate_export_pdf_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.padding(3.dp))
                        Text(stringResource(R.string.workspace_pdf_short_btn))
                    }
                }

                val matchedSession = viewModel.sessions.value.firstOrNull { it.id == rehyd.matchedSessionId }
                    ?: state.activeSession
                if (matchedSession != null) {
                    OutlinedButton(
                        onClick = { viewModel.cloneSessionForFollowUp(matchedSession, openInWorkspace = true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rehydrate_clone_followup_button")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(Modifier.padding(4.dp))
                        Text(stringResource(R.string.workspace_clone_followup_btn))
                    }
                }
            }
        }

        if (!state.statusMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.clearStatusMessage() }
            ) {
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }

    // Tag Editor Dialog (Change category, merge two tags, restore false positive + Whitelist)
    selectedSpanForEdit?.let { span ->
        TagEditorDialog(
            span = span,
            dictionary = state.activeSession?.dictionary.orEmpty(),
            onDismiss = { selectedSpanForEdit = null },
            onChangeCategory = { newCat ->
                selectedSpanForEdit = null
                viewModel.changeSpanCategory(span, newCat)
            },
            onMergeWith = { sourceEntry, targetEntry ->
                selectedSpanForEdit = null
                viewModel.mergeTags(sourceEntry, targetEntry)
            },
            onRestoreFalsePositive = { alsoWhitelist ->
                selectedSpanForEdit = null
                viewModel.restoreFalsePositive(span, alsoWhitelist)
            }
        )
    }

    // Manual Term Tagging Dialog
    if (showManualTagDialog) {
        ManualTagDialog(
            onDismiss = { showManualTagDialog = false },
            onConfirm = { term, cat ->
                showManualTagDialog = false
                viewModel.addManualTag(term, cat)
            }
        )
    }

    // OCR & Redaction Dialog
    OcrRedactionDialog(
        state = state.ocrState,
        onDismiss = { viewModel.closeOcrDialog() },
        onToggleBox = { viewModel.toggleOcrBox(it) },
        onAddCustomBox = { viewModel.addCustomRedactionBox(it) },
        onApplyTextToWorkspace = { viewModel.applyOcrTextToWorkspace() },
        onExportPng = { viewModel.exportRedactedImage(it, asPdf = false) },
        onExportFlatPdf = { viewModel.exportRedactedImage(it, asPdf = true) }
    )

    // Voice Note Offline Dialog
    VoiceNoteDialog(
        visible = state.showVoiceDialog,
        onDismiss = { viewModel.setVoiceDialogVisible(false) },
        onAnonymizePreview = { viewModel.anonymizeVoicePreview(it) },
        onApplyToWorkspace = { viewModel.applyVoiceTranscriptToWorkspace(it) }
    )
}

private fun buildAnnotatedAnonymizedString(
    originalText: String,
    spans: List<DetectedSpan>,
    isDark: Boolean,
    highContrast: Boolean
) = buildAnnotatedString {
    val sorted = spans.sortedBy { it.start }
    var cursor = 0
    for (span in sorted) {
        if (span.start < cursor || span.start > originalText.length || span.end > originalText.length) continue
        append(originalText.substring(cursor, span.start))
        val c = categoryColor(span.category, isDark, highContrast)
        withStyle(
            SpanStyle(
                color = c,
                background = c.copy(alpha = 0.16f),
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.SemiBold
            )
        ) {
            append(span.shiftedText ?: span.tag)
        }
        cursor = span.end
    }
    if (cursor < originalText.length) {
        append(originalText.substring(cursor))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagEditorDialog(
    span: DetectedSpan,
    dictionary: List<DictionaryEntry>,
    onDismiss: () -> Unit,
    onChangeCategory: (EntityCategory) -> Unit,
    onMergeWith: (DictionaryEntry, DictionaryEntry) -> Unit,
    onRestoreFalsePositive: (alsoWhitelist: Boolean) -> Unit
) {
    var addWhitelist by remember { mutableStateOf(false) }
    var showMergeTargets by remember { mutableStateOf(false) }
    val currentEntry = dictionary.firstOrNull { it.tag == span.tag }
    val mergeCandidates = dictionary.filter { it.tag != span.tag }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workspace_tag_editor_title, span.tag)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.workspace_tag_editor_value, span.originalText),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(stringResource(R.string.workspace_tag_editor_change_cat), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EntityCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = cat == span.category,
                            onClick = { onChangeCategory(cat) },
                            label = { Text(stringResource(cat.shortBadgeRes)) }
                        )
                    }
                }

                if (currentEntry != null && mergeCandidates.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showMergeTargets = !showMergeTargets },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Merge, contentDescription = null)
                        Spacer(Modifier.padding(3.dp))
                        Text(stringResource(R.string.workspace_tag_editor_merge_btn))
                    }
                    if (showMergeTargets) {
                        mergeCandidates.forEach { target ->
                            TextButton(
                                onClick = { onMergeWith(currentEntry, target) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    stringResource(
                                        R.string.workspace_tag_editor_merge_into,
                                        target.tag,
                                        target.realValue.take(20)
                                    )
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = addWhitelist,
                        onCheckedChange = { addWhitelist = it }
                    )
                    Text(stringResource(R.string.workspace_tag_editor_whitelist_chk), style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(
                    onClick = { onRestoreFalsePositive(addWhitelist) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Undo, contentDescription = null)
                    Spacer(Modifier.padding(3.dp))
                    Text(stringResource(R.string.workspace_tag_editor_restore_fp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualTagDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, EntityCategory) -> Unit
) {
    var term by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(EntityCategory.CUSTOM) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workspace_manual_tag_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = term,
                    onValueChange = { term = it },
                    label = { Text(stringResource(R.string.workspace_manual_tag_term_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.workspace_manual_tag_cat_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EntityCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(stringResource(cat.shortBadgeRes)) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(term, selectedCategory) },
                enabled = term.isNotBlank()
            ) {
                Text(stringResource(R.string.workspace_manual_tag_apply_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
