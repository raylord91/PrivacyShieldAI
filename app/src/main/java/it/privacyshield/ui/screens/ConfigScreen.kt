package it.privacyshield.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RestorePage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import it.privacyshield.R
import it.privacyshield.domain.model.AppPreferences
import it.privacyshield.domain.model.AuditLogEntry
import it.privacyshield.domain.model.FontScaleOption
import it.privacyshield.domain.model.ProtectionPreset
import it.privacyshield.domain.model.ThemeModeOption
import it.privacyshield.security.BiometricHelper
import it.privacyshield.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfigScreen(
    preferences: AppPreferences,
    auditLogs: List<AuditLogEntry>,
    viewModel: MainViewModel,
    onLockNow: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val biometricAvailable = remember { BiometricHelper.isBiometricAvailable(context) }
    var overlayPermissionGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    var showChangePinDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var isRestoreFlow by remember { mutableStateOf(false) }
    var backupPassphrase by remember { mutableStateOf("") }
    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }
    var showAuditDialog by remember { mutableStateOf(false) }
    var showWipeDialog by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayPermissionGranted = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && overlayPermissionGranted) {
            viewModel.setOverlayBubbleEnabled(true)
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            pendingBackupUri = uri
            isRestoreFlow = false
            backupPassphrase = ""
            showBackupDialog = true
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingBackupUri = uri
            isRestoreFlow = true
            backupPassphrase = ""
            showBackupDialog = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = stringResource(R.string.config_title),
            style = MaterialTheme.typography.headlineMedium
        )

        if (!feedbackMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = feedbackMessage!!,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Security Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    stringResource(R.string.config_section_access),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showChangePinDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("config_change_pin_button")
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null)
                        Spacer(Modifier.padding(3.dp))
                        Text(stringResource(R.string.config_change_pin_btn))
                    }
                    Button(
                        onClick = onLockNow,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("config_lock_now_button")
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null)
                        Spacer(Modifier.padding(3.dp))
                        Text(stringResource(R.string.config_lock_now_btn))
                    }
                }
                ConfigToggleRow(
                    title = stringResource(R.string.config_bio_title),
                    subtitle = stringResource(
                        if (biometricAvailable) R.string.config_bio_available else R.string.config_bio_unavailable
                    ),
                    checked = preferences.biometricEnabled,
                    enabled = biometricAvailable,
                    onCheckedChange = { viewModel.setBiometricEnabled(it) }
                )
                ConfigToggleRow(
                    title = stringResource(R.string.config_overlay_title),
                    subtitle = stringResource(
                        if (overlayPermissionGranted) R.string.config_overlay_granted else R.string.config_overlay_needed
                    ),
                    checked = preferences.overlayBubbleEnabled && overlayPermissionGranted,
                    enabled = true,
                    onCheckedChange = { enable ->
                        if (enable && !overlayPermissionGranted) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        } else if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.setOverlayBubbleEnabled(enable)
                        }
                    }
                )
            }
        }

        // Preferences Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    stringResource(R.string.config_section_prefs),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(stringResource(R.string.config_default_preset), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProtectionPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = preferences.defaultPreset == preset,
                            onClick = { viewModel.setDefaultPreset(preset) },
                            label = { Text(stringResource(preset.labelRes)) }
                        )
                    }
                }

                ConfigToggleRow(
                    title = stringResource(R.string.config_ctx_default_title),
                    subtitle = stringResource(R.string.config_ctx_default_desc),
                    checked = preferences.defaultIncludeCtxFooter,
                    onCheckedChange = { viewModel.setDefaultIncludeCtxFooter(it) }
                )

                Text(stringResource(R.string.config_autowipe_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60).forEach { sec ->
                        FilterChip(
                            selected = preferences.clipboardAutoWipeSeconds == sec,
                            onClick = { viewModel.setClipboardAutoWipeSeconds(sec) },
                            label = { Text(stringResource(R.string.config_seconds_fmt, sec)) }
                        )
                    }
                }

                Text(stringResource(R.string.config_ttl_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 15, 30).forEach { min ->
                        FilterChip(
                            selected = preferences.ephemeralTtlMinutes == min,
                            onClick = { viewModel.setEphemeralTtlMinutes(min) },
                            label = { Text(stringResource(R.string.config_minutes_fmt, min)) }
                        )
                    }
                }
            }
        }

        // Accessibility Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(R.string.config_section_accessibility),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(stringResource(R.string.config_font_scale_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FontScaleOption.entries.forEach { opt ->
                        FilterChip(
                            selected = preferences.fontScale == opt,
                            onClick = { viewModel.setFontScale(opt) },
                            label = { Text(stringResource(opt.labelRes)) }
                        )
                    }
                }

                Text(stringResource(R.string.config_theme_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeModeOption.entries.forEach { mode ->
                        FilterChip(
                            selected = preferences.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(stringResource(mode.labelRes)) }
                        )
                    }
                }

                ConfigToggleRow(
                    title = stringResource(R.string.config_high_contrast_title),
                    subtitle = stringResource(R.string.config_high_contrast_desc),
                    checked = preferences.highContrast,
                    onCheckedChange = { viewModel.setHighContrast(it) }
                )
                ConfigToggleRow(
                    title = stringResource(R.string.config_extended_badges_title),
                    subtitle = stringResource(R.string.config_extended_badges_desc),
                    checked = preferences.extendedBadgeLabels,
                    onCheckedChange = { viewModel.setExtendedBadgeLabels(it) }
                )
                ConfigToggleRow(
                    title = stringResource(R.string.config_reduce_anim_title),
                    subtitle = stringResource(R.string.config_reduce_anim_desc),
                    checked = preferences.reduceAnimations,
                    onCheckedChange = { viewModel.setReduceAnimations(it) }
                )
            }
        }

        // Offline Encrypted Backup & Audit Log & Total Wipe
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    stringResource(R.string.config_section_backup),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.config_backup_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { backupExportLauncher.launch("privacyshield_backup.enc") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("config_export_backup_button")
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null)
                        Spacer(Modifier.padding(3.dp))
                        Text(stringResource(R.string.config_export_enc_btn))
                    }
                    OutlinedButton(
                        onClick = { backupImportLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("config_restore_backup_button")
                    ) {
                        Icon(Icons.Default.RestorePage, contentDescription = null)
                        Spacer(Modifier.padding(3.dp))
                        Text(stringResource(R.string.config_restore_enc_btn))
                    }
                }

                OutlinedButton(
                    onClick = { showAuditDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("config_audit_log_button")
                ) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null)
                    Spacer(Modifier.padding(3.dp))
                    Text(stringResource(R.string.config_audit_log_btn, auditLogs.size))
                }

                HorizontalDivider()

                Button(
                    onClick = { showWipeDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("config_total_wipe_button")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text(stringResource(R.string.config_total_wipe_btn))
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("config_about_license_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.config_section_about),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = stringResource(R.string.config_about_license_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.config_about_disclaimer_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showChangePinDialog) {
        var oldPin by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text(stringResource(R.string.config_change_pin_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = oldPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) oldPin = it },
                        label = { Text(stringResource(R.string.config_pin_current)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) newPin = it },
                        label = { Text(stringResource(R.string.config_pin_new)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                        label = { Text(stringResource(R.string.config_pin_confirm)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    if (error != null) {
                        Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            newPin.length != 6 -> error = context.getString(R.string.config_pin_err_length)
                            newPin != confirmPin -> error = context.getString(R.string.config_pin_err_mismatch)
                            !viewModel.changePin(oldPin, newPin) -> error = context.getString(R.string.config_pin_err_wrong)
                            else -> {
                                showChangePinDialog = false
                                feedbackMessage = context.getString(R.string.config_pin_updated)
                            }
                        }
                    }
                ) { Text(stringResource(R.string.action_update)) }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showBackupDialog && pendingBackupUri != null) {
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            title = {
                Text(
                    stringResource(
                        if (isRestoreFlow) R.string.config_backup_restore_title else R.string.config_backup_export_title
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.config_backup_pass_desc),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = backupPassphrase,
                        onValueChange = { backupPassphrase = it },
                        label = { Text(stringResource(R.string.config_backup_pass_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = backupPassphrase.length >= 6,
                    onClick = {
                        val targetUri = pendingBackupUri!!
                        val pass = backupPassphrase
                        showBackupDialog = false
                        scope.launch {
                            if (isRestoreFlow) {
                                viewModel.restoreBackup(targetUri, pass)
                                    .onSuccess { (s, r) ->
                                        feedbackMessage = context.getString(R.string.config_backup_restored_fmt, s, r)
                                    }
                                    .onFailure { err ->
                                        feedbackMessage = context.getString(
                                            R.string.config_backup_restore_err,
                                            err.localizedMessage.orEmpty()
                                        )
                                    }
                            } else {
                                viewModel.exportBackup(targetUri, pass)
                                    .onSuccess { feedbackMessage = context.getString(R.string.config_backup_exported) }
                                    .onFailure { err ->
                                        feedbackMessage = context.getString(
                                            R.string.config_backup_export_err,
                                            err.localizedMessage.orEmpty()
                                        )
                                    }
                            }
                        }
                    }
                ) {
                    Text(stringResource(if (isRestoreFlow) R.string.action_restore else R.string.action_export))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showAuditDialog) {
        val fmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { showAuditDialog = false },
            title = { Text(stringResource(R.string.config_audit_title)) },
            text = {
                if (auditLogs.isEmpty()) {
                    Text(stringResource(R.string.config_audit_empty))
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        auditLogs.forEach { log ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "${fmt.format(Date(log.timestamp))} • ${log.actionType} (${log.sessionCode})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = log.summary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAuditDialog = false }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }

    if (showWipeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            title = { Text(stringResource(R.string.config_wipe_title)) },
            text = {
                Text(stringResource(R.string.config_wipe_msg))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWipeDialog = false
                        viewModel.wipeAllLocalData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.config_wipe_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun ConfigToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}
