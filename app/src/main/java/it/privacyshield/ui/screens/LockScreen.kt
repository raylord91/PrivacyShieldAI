package it.privacyshield.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import it.privacyshield.R
import it.privacyshield.security.BiometricHelper
import it.privacyshield.ui.components.PinDotsIndicator
import it.privacyshield.ui.components.PinKeypad

@Composable
fun LockScreen(
    biometricEnabled: Boolean,
    errorMessage: String?,
    onVerifyPin: (String) -> Boolean,
    onBiometricSuccess: () -> Unit,
    onEmergencyWipe: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var pinInput by remember { mutableStateOf("") }
    var showEmergencyDialog by remember { mutableStateOf(false) }
    var confirmEmergencySecondStep by remember { mutableStateOf(false) }
    val canBiometric = remember(biometricEnabled) {
        biometricEnabled && BiometricHelper.isBiometricAvailable(context) && activity != null
    }

    LaunchedEffect(canBiometric) {
        if (canBiometric && activity != null) {
            BiometricHelper.authenticate(
                activity = activity,
                onSuccess = onBiometricSuccess,
                onError = {}
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = stringResource(R.string.lock_cd_vault),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.lock_title),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.lock_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))

            PinDotsIndicator(
                pinLength = pinInput.length,
                isError = errorMessage != null
            )

            if (errorMessage != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(24.dp))

            PinKeypad(
                tagPrefix = "lock_pin",
                onDigit = { ch ->
                    if (pinInput.length < 6) {
                        pinInput += ch
                        if (pinInput.length == 6) {
                            val ok = onVerifyPin(pinInput)
                            if (!ok) pinInput = ""
                        }
                    }
                },
                onBackspace = {
                    if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                },
                showBiometric = canBiometric,
                onBiometricClick = {
                    if (activity != null) {
                        BiometricHelper.authenticate(
                            activity = activity,
                            onSuccess = onBiometricSuccess,
                            onError = {}
                        )
                    }
                }
            )

            Spacer(Modifier.height(24.dp))

            OutlinedButton(
                onClick = {
                    confirmEmergencySecondStep = false
                    showEmergencyDialog = true
                },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lock_emergency_wipe_button")
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null)
                Spacer(Modifier.padding(4.dp))
                Text(stringResource(R.string.lock_emergency_wipe_btn), fontWeight = FontWeight.SemiBold)
            }
            }
        }
    }

    if (showEmergencyDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyDialog = false },
            title = {
                Text(
                    text = stringResource(
                        if (!confirmEmergencySecondStep) R.string.lock_emergency_dialog_title_1
                        else R.string.lock_emergency_dialog_title_2
                    )
                )
            },
            text = {
                Text(
                    text = stringResource(
                        if (!confirmEmergencySecondStep) R.string.lock_emergency_dialog_msg_1
                        else R.string.lock_emergency_dialog_msg_2
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!confirmEmergencySecondStep) {
                            confirmEmergencySecondStep = true
                        } else {
                            showEmergencyDialog = false
                            onEmergencyWipe()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("confirm_emergency_wipe_button")
                ) {
                    Text(
                        stringResource(
                            if (!confirmEmergencySecondStep) R.string.action_continue
                            else R.string.lock_emergency_confirm_btn
                        )
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
