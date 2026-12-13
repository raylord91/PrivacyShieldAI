package it.privacyshield.nativefeature

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ClipboardSecurityManager(private val context: Context) {

    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wipeJob: Job? = null

    private val _autoWipeRemainingSeconds = MutableStateFlow<Int?>(null)
    val autoWipeRemainingSeconds: StateFlow<Int?> = _autoWipeRemainingSeconds.asStateFlow()

    fun copySensitiveText(
        label: String,
        text: String,
        autoWipeSeconds: Int
    ) {
        val clip = ClipData.newPlainText(label, text).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
        }
        clipboard.setPrimaryClip(clip)
        startAutoWipeCountdown(autoWipeSeconds)
    }

    fun readClipboardText(): String? {
        val clip = clipboard.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        return clip.getItemAt(0).coerceToText(context)?.toString()
    }

    fun startAutoWipeCountdown(seconds: Int) {
        wipeJob?.cancel()
        if (seconds <= 0) {
            _autoWipeRemainingSeconds.value = null
            return
        }
        wipeJob = scope.launch {
            var remaining = seconds
            while (remaining > 0) {
                _autoWipeRemainingSeconds.value = remaining
                delay(1_000L)
                remaining--
            }
            wipeClipboardNow()
        }
    }

    fun wipeClipboardNow() {
        wipeJob?.cancel()
        wipeJob = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboard.clearPrimaryClip()
            } else {
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
        _autoWipeRemainingSeconds.value = null
    }
}
