package it.privacyshield

import android.app.Application
import it.privacyshield.data.ephemeral.EphemeralMemoryStore
import it.privacyshield.data.repository.PrivacyRepository
import it.privacyshield.engine.LocalSlmEngine
import it.privacyshield.engine.PrivacyEngine
import it.privacyshield.nativefeature.ClipboardSecurityManager
import it.privacyshield.nativefeature.DocumentProcessor
import it.privacyshield.nativefeature.OcrRedactionManager
import it.privacyshield.security.KeystoreCryptoManager
import it.privacyshield.security.SecurityPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class PrivacyShieldApp : Application() {

    val cryptoManager: KeystoreCryptoManager by lazy { KeystoreCryptoManager() }
    val securityPreferences: SecurityPreferences by lazy { SecurityPreferences(this, cryptoManager) }
    val ephemeralStore: EphemeralMemoryStore by lazy { EphemeralMemoryStore() }
    val repository: PrivacyRepository by lazy {
        PrivacyRepository(
            context = this,
            securityPreferences = securityPreferences,
            cryptoManager = cryptoManager,
            ephemeralStore = ephemeralStore
        )
    }
    val localSlmEngine: LocalSlmEngine by lazy { LocalSlmEngine(this) }
    val privacyEngine: PrivacyEngine by lazy { PrivacyEngine(localSlmEngine) }
    val documentProcessor: DocumentProcessor by lazy { DocumentProcessor(this) }
    val ocrRedactionManager: OcrRedactionManager by lazy { OcrRedactionManager(this, privacyEngine) }
    val clipboardSecurityManager: ClipboardSecurityManager by lazy { ClipboardSecurityManager(this) }

    private val _pendingSharedText = MutableStateFlow<String?>(null)
    val pendingSharedText = _pendingSharedText.asStateFlow()

    override fun onCreate() {
        super.onCreate()
    }

    fun submitSharedText(text: String) {
        _pendingSharedText.value = text
    }

    fun consumeSharedText(): String? {
        val current = _pendingSharedText.value
        _pendingSharedText.value = null
        return current
    }

    override fun onTerminate() {
        ephemeralStore.destroyAll()
        super.onTerminate()
    }
}
