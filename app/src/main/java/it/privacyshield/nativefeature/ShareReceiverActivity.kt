package it.privacyshield.nativefeature

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.privacyshield.MainActivity
import it.privacyshield.PrivacyShieldApp
import it.privacyshield.R
import it.privacyshield.domain.model.AnonymizationResult
import it.privacyshield.domain.model.ProtectionPreset
import it.privacyshield.domain.model.SessionRecord
import it.privacyshield.ui.theme.PrivacyShieldTheme

class ShareReceiverActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isProcessText = intent?.action == Intent.ACTION_PROCESS_TEXT
        val isReadOnly = intent?.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true) ?: true
        val incomingText = when (intent?.action) {
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            else -> ""
        }

        val app = applicationContext as PrivacyShieldApp

        setContent {
            val prefs by app.securityPreferences.preferences.collectAsStateWithLifecycle()
            var result by remember { mutableStateOf<AnonymizationResult?>(null) }
            var session by remember { mutableStateOf<SessionRecord?>(null) }
            var copiedFeedback by remember { mutableStateOf(false) }

            LaunchedEffect(incomingText) {
                if (incomingText.isNotBlank()) {
                    val created = app.repository.createSession(
                        title = getString(R.string.share_session_title),
                        preset = prefs.defaultPreset,
                        isEphemeral = true,
                        ttlMinutes = prefs.ephemeralTtlMinutes
                    )
                    val rules = runCatching { app.repository.getGlobalRulesOnce() }.getOrDefault(emptyList())
                    val anon = app.privacyEngine.anonymize(
                        inputText = incomingText,
                        session = created,
                        preset = prefs.defaultPreset,
                        customCategories = prefs.customCategories,
                        globalRules = rules,
                        dateShiftingEnabled = prefs.dateShiftingEnabled || prefs.defaultPreset == ProtectionPreset.MASSIMO_GDPR,
                        dateShiftDays = prefs.dateShiftDays
                    )
                    app.repository.saveSessionDictionary(created, anon.updatedDictionary, anon.privacyScore.score)
                    session = created
                    result = anon
                }
            }

            PrivacyShieldTheme(preferences = prefs) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = stringResource(R.string.app_name),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.share_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(
                                        R.string.share_score_fmt,
                                        session?.shortCode ?: "",
                                        result?.privacyScore?.score ?: 100
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val finalOutput = remember(result, session, prefs.defaultIncludeCtxFooter) {
                            val base = result?.anonymizedText.orEmpty()
                            val code = session?.shortCode
                            if (prefs.defaultIncludeCtxFooter && !code.isNullOrBlank() && base.isNotBlank()) {
                                "$base\n\n$code"
                            } else base
                        }

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = if (incomingText.isBlank()) stringResource(R.string.share_empty_text) else finalOutput,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        if (copiedFeedback) {
                            Text(
                                text = stringResource(R.string.share_copied_feedback, prefs.clipboardAutoWipeSeconds),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    app.clipboardSecurityManager.copySensitiveText(
                                        getString(R.string.clip_label_share),
                                        finalOutput,
                                        prefs.clipboardAutoWipeSeconds
                                    )
                                    copiedFeedback = true
                                },
                                enabled = finalOutput.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_copy_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null)
                                Spacer(Modifier.padding(3.dp))
                                Text(stringResource(R.string.action_copy))
                            }

                            OutlinedButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, finalOutput)
                                    }
                                    startActivity(Intent.createChooser(shareIntent, getString(R.string.share_chooser_title)))
                                },
                                enabled = finalOutput.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_send_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.padding(3.dp))
                                Text(stringResource(R.string.action_send))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isProcessText && !isReadOnly) {
                                TextButton(
                                    onClick = {
                                        val outIntent = Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, finalOutput)
                                        setResult(Activity.RESULT_OK, outIntent)
                                        finish()
                                    },
                                    enabled = finalOutput.isNotBlank(),
                                    modifier = Modifier.testTag("share_replace_button")
                                ) {
                                    Text(stringResource(R.string.share_replace_btn))
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        app.submitSharedText(incomingText)
                                        startActivity(
                                            Intent(this@ShareReceiverActivity, MainActivity::class.java)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                        )
                                        finish()
                                    },
                                    enabled = incomingText.isNotBlank(),
                                    modifier = Modifier.testTag("share_open_workspace_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                                    Spacer(Modifier.padding(2.dp))
                                    Text(stringResource(R.string.tab_workspace))
                                }
                            }

                            TextButton(
                                onClick = { finish() },
                                modifier = Modifier.testTag("share_close_button")
                            ) {
                                Text(stringResource(R.string.action_close))
                            }
                        }
                    }
                }
            }
        }
    }
}
