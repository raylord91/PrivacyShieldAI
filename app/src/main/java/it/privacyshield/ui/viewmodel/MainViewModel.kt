package it.privacyshield.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.privacyshield.PrivacyShieldApp
import it.privacyshield.R
import it.privacyshield.domain.model.AnonymizationResult
import it.privacyshield.domain.model.AppPreferences
import it.privacyshield.domain.model.AuditLogEntry
import it.privacyshield.domain.model.DetectedSpan
import it.privacyshield.domain.model.DictionaryEntry
import it.privacyshield.domain.model.EntityCategory
import it.privacyshield.domain.model.FontScaleOption
import it.privacyshield.domain.model.GlobalRule
import it.privacyshield.domain.model.GlobalRuleType
import it.privacyshield.domain.model.ProtectionPreset
import it.privacyshield.domain.model.RehydrationResult
import it.privacyshield.domain.model.SessionRecord
import it.privacyshield.domain.model.ThemeModeOption
import it.privacyshield.engine.LocalSlmStatus
import it.privacyshield.engine.ManualOverride
import it.privacyshield.nativefeature.DocxBlock
import it.privacyshield.nativefeature.FloatingOverlayService
import it.privacyshield.nativefeature.OcrAnalysisResult
import it.privacyshield.nativefeature.OcrRedactionBox
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class AuthGateState {
    ONBOARDING,
    LOCKED,
    UNLOCKED
}

enum class WorkspaceMode(@StringRes val labelRes: Int) {
    ANONYMIZE(R.string.mode_anonymize),
    REHYDRATE(R.string.mode_rehydrate)
}

enum class WorkspacePane(@StringRes val labelRes: Int) {
    INPUT(R.string.pane_input),
    PREVIEW(R.string.pane_preview)
}

data class WorkspaceUiState(
    val mode: WorkspaceMode = WorkspaceMode.ANONYMIZE,
    val pane: WorkspacePane = WorkspacePane.INPUT,
    val inputText: String = "",
    val activePreset: ProtectionPreset = ProtectionPreset.STANDARD,
    val isEphemeral: Boolean = false,
    val includeCtxFooter: Boolean = true,
    val activeSession: SessionRecord? = null,
    val anonymizationResult: AnonymizationResult? = null,
    val manualOverrides: List<ManualOverride> = emptyList(),
    val importedDocxBlocks: List<DocxBlock>? = null,
    val importedFileName: String? = null,
    val rehydrationInput: String = "",
    val rehydrationResult: RehydrationResult? = null,
    val isProcessing: Boolean = false,
    val ephemeralRemainingSeconds: Int? = null,
    val statusMessage: String? = null,
    val ocrState: OcrUiState = OcrUiState(),
    val showVoiceDialog: Boolean = false
)

data class OcrUiState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val analysis: OcrAnalysisResult? = null,
    val boxes: List<OcrRedactionBox> = emptyList(),
    val pendingExportBitmap: Bitmap? = null,
    val statusMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PrivacyShieldApp
    private val repository = app.repository
    private val securityPrefs = app.securityPreferences
    private val privacyEngine = app.privacyEngine
    private val documentProcessor = app.documentProcessor
    private val ocrManager = app.ocrRedactionManager
    val clipboardManager = app.clipboardSecurityManager

    val preferences: StateFlow<AppPreferences> = securityPrefs.preferences
    val autoWipeRemainingSeconds: StateFlow<Int?> = clipboardManager.autoWipeRemainingSeconds

    val sessions: StateFlow<List<SessionRecord>> = repository.observeAllSessionsIncludingEphemeral()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val globalRules: StateFlow<List<GlobalRule>> = repository.observeGlobalRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntry>> = repository.observeAuditLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _authState = MutableStateFlow(
        when {
            !preferences.value.onboardingCompleted || !preferences.value.hasPin -> AuthGateState.ONBOARDING
            else -> AuthGateState.LOCKED
        }
    )
    val authState: StateFlow<AuthGateState> = _authState.asStateFlow()

    private val _lockError = MutableStateFlow<String?>(null)
    val lockError: StateFlow<String?> = _lockError.asStateFlow()

    private val _workspace = MutableStateFlow(
        WorkspaceUiState(
            activePreset = preferences.value.defaultPreset,
            includeCtxFooter = preferences.value.defaultIncludeCtxFooter
        )
    )
    val workspace: StateFlow<WorkspaceUiState> = _workspace.asStateFlow()

    private val _slmStatus = MutableStateFlow(app.localSlmEngine.getStatus())
    val slmStatus: StateFlow<LocalSlmStatus> = _slmStatus.asStateFlow()

    init {
        // Periodic ticker for ephemeral TTL countdown & automatic RAM purge
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                repository.ephemeralStore.purgeExpired()
                val active = _workspace.value.activeSession
                if (active != null && active.isEphemeral) {
                    val refreshed = repository.ephemeralStore.getSession(active.id)
                    if (refreshed == null) {
                        _workspace.update {
                            it.copy(
                                activeSession = null,
                                ephemeralRemainingSeconds = null,
                                anonymizationResult = null,
                                inputText = "",
                                statusMessage = app.getString(R.string.vm_ephemeral_expired_msg)
                            )
                        }
                    } else {
                        val rem = (((refreshed.expiresAt ?: 0L) - System.currentTimeMillis()) / 1000L)
                            .toInt().coerceAtLeast(0)
                        _workspace.update { it.copy(activeSession = refreshed, ephemeralRemainingSeconds = rem) }
                    }
                } else {
                    if (_workspace.value.ephemeralRemainingSeconds != null) {
                        _workspace.update { it.copy(ephemeralRemainingSeconds = null) }
                    }
                }
            }
        }

        // Observe pending text forwarded from ShareReceiverActivity
        viewModelScope.launch {
            app.pendingSharedText.collect { pending ->
                if (!pending.isNullOrBlank() && _authState.value == AuthGateState.UNLOCKED) {
                    app.consumeSharedText()
                    updateInputText(pending)
                    runAnonymization(switchToPreview = true)
                }
            }
        }
    }

    fun consumePendingShareIfUnlocked() {
        if (_authState.value == AuthGateState.UNLOCKED) {
            app.consumeSharedText()?.let { text ->
                updateInputText(text)
                runAnonymization(switchToPreview = true)
            }
        }
    }

    // --- Auth & Onboarding ---

    fun saveInitialPin(pin: String) {
        securityPrefs.setPin(pin)
    }

    fun completeOnboarding(enableBiometric: Boolean, enableOverlay: Boolean) {
        securityPrefs.setBiometricEnabled(enableBiometric)
        securityPrefs.setOverlayBubbleEnabled(enableOverlay)
        securityPrefs.completeOnboarding()
        if (enableOverlay) {
            FloatingOverlayService.start(app)
        }
        _authState.value = AuthGateState.UNLOCKED
    }

    fun unlockWithPin(pin: String): Boolean {
        return if (securityPrefs.verifyPin(pin)) {
            _lockError.value = null
            _authState.value = AuthGateState.UNLOCKED
            consumePendingShareIfUnlocked()
            true
        } else {
            _lockError.value = app.getString(R.string.lock_pin_error)
            false
        }
    }

    fun unlockWithBiometricSuccess() {
        _lockError.value = null
        _authState.value = AuthGateState.UNLOCKED
        consumePendingShareIfUnlocked()
    }

    fun lockNow() {
        if (preferences.value.onboardingCompleted) {
            _lockError.value = null
            _authState.value = AuthGateState.LOCKED
        }
    }

    fun changePin(oldPin: String, newPin: String): Boolean {
        if (!securityPrefs.verifyPin(oldPin)) return false
        securityPrefs.setPin(newPin)
        viewModelScope.launch {
            repository.logAudit("PIN_CHANGE", "GLOBAL", app.getString(R.string.audit_pin_changed))
        }
        return true
    }

    // --- Workspace Actions ---

    fun setWorkspaceMode(mode: WorkspaceMode) {
        _workspace.update { it.copy(mode = mode) }
    }

    fun setWorkspacePane(pane: WorkspacePane) {
        _workspace.update { it.copy(pane = pane) }
    }

    fun updateInputText(text: String) {
        _workspace.update { it.copy(inputText = text) }
    }

    fun updateRehydrationInput(text: String) {
        _workspace.update { it.copy(rehydrationInput = text) }
        runRehydration()
    }

    fun setPreset(preset: ProtectionPreset) {
        _workspace.update { it.copy(activePreset = preset) }
        if (_workspace.value.inputText.isNotBlank()) {
            runAnonymization(switchToPreview = false)
        }
    }

    fun setIncludeCtxFooter(include: Boolean) {
        _workspace.update { it.copy(includeCtxFooter = include) }
    }

    fun toggleEphemeralMode(enabled: Boolean) {
        _workspace.update {
            it.copy(
                isEphemeral = enabled,
                activeSession = null,
                anonymizationResult = null,
                manualOverrides = emptyList(),
                ephemeralRemainingSeconds = null
            )
        }
    }

    fun destroyActiveEphemeralSession() {
        val active = _workspace.value.activeSession ?: return
        if (active.isEphemeral) {
            repository.ephemeralStore.destroySession(active.id)
            _workspace.update {
                it.copy(
                    activeSession = null,
                    anonymizationResult = null,
                    inputText = "",
                    rehydrationInput = "",
                    rehydrationResult = null,
                    manualOverrides = emptyList(),
                    ephemeralRemainingSeconds = null,
                    statusMessage = app.getString(R.string.vm_ephemeral_destroyed_msg)
                )
            }
        }
    }

    fun startFreshSession() {
        _workspace.update {
            it.copy(
                activeSession = null,
                anonymizationResult = null,
                manualOverrides = emptyList(),
                inputText = "",
                importedDocxBlocks = null,
                importedFileName = null,
                pane = WorkspacePane.INPUT,
                statusMessage = app.getString(R.string.vm_new_session_ready)
            )
        }
    }

    fun openSessionInWorkspace(session: SessionRecord) {
        _workspace.update {
            it.copy(
                activeSession = session,
                activePreset = session.preset,
                isEphemeral = session.isEphemeral,
                manualOverrides = emptyList(),
                anonymizationResult = null,
                mode = WorkspaceMode.ANONYMIZE,
                pane = WorkspacePane.INPUT,
                statusMessage = app.getString(R.string.vm_session_loaded, session.shortCode)
            )
        }
    }

    fun runAnonymization(switchToPreview: Boolean = true) {
        val current = _workspace.value
        val text = current.inputText
        if (text.isBlank()) {
            _workspace.update { it.copy(statusMessage = app.getString(R.string.vm_enter_text_hint)) }
            return
        }

        viewModelScope.launch {
            _workspace.update { it.copy(isProcessing = true, statusMessage = null) }
            val prefs = preferences.value
            val session = current.activeSession ?: repository.createSession(
                title = deriveSessionTitle(text, current.importedFileName),
                preset = current.activePreset,
                isEphemeral = current.isEphemeral,
                ttlMinutes = prefs.ephemeralTtlMinutes
            )
            val rules = globalRules.value
            val dateShift = prefs.dateShiftingEnabled || current.activePreset == ProtectionPreset.MASSIMO_GDPR
            val res = privacyEngine.anonymize(
                inputText = text,
                session = session,
                preset = current.activePreset,
                customCategories = prefs.customCategories,
                globalRules = rules,
                dateShiftingEnabled = dateShift,
                dateShiftDays = prefs.dateShiftDays,
                manualOverrides = current.manualOverrides
            )
            repository.saveSessionDictionary(session, res.updatedDictionary, res.privacyScore.score)
            val updatedSession = session.copy(
                dictionary = res.updatedDictionary,
                lastPrivacyScore = res.privacyScore.score
            )
            if (!session.isEphemeral) {
                repository.logAudit(
                    "ANONYMIZE",
                    session.shortCode,
                    app.getString(
                        R.string.audit_anonymize_fmt,
                        res.spans.size,
                        res.privacyScore.score,
                        app.getString(current.activePreset.labelRes)
                    )
                )
            }
            _workspace.update {
                it.copy(
                    activeSession = updatedSession,
                    anonymizationResult = res,
                    isProcessing = false,
                    pane = if (switchToPreview) WorkspacePane.PREVIEW else it.pane
                )
            }
        }
    }

    fun addManualTag(term: String, category: EntityCategory) {
        val clean = term.trim()
        if (clean.isEmpty()) return
        val filtered = _workspace.value.manualOverrides.filterNot { it.term.equals(clean, ignoreCase = true) }
        _workspace.update {
            it.copy(manualOverrides = filtered + ManualOverride(clean, category, restoreToPlain = false))
        }
        runAnonymization(switchToPreview = true)
    }

    fun changeSpanCategory(span: DetectedSpan, newCategory: EntityCategory) {
        val filtered = _workspace.value.manualOverrides.filterNot { it.term.equals(span.originalText, ignoreCase = true) }
        val session = _workspace.value.activeSession?.let { s ->
            s.copy(dictionary = s.dictionary.filterNot { it.realValue.equals(span.originalText, ignoreCase = true) })
        }
        _workspace.update {
            it.copy(
                activeSession = session,
                manualOverrides = filtered + ManualOverride(span.originalText, newCategory, restoreToPlain = false)
            )
        }
        runAnonymization(switchToPreview = true)
    }

    fun mergeTags(sourceEntry: DictionaryEntry, targetEntry: DictionaryEntry) {
        val session = _workspace.value.activeSession ?: return
        if (sourceEntry.id == targetEntry.id) return
        viewModelScope.launch {
            val newDict = session.dictionary
                .filterNot { it.id == sourceEntry.id }
                .map {
                    if (it.id == targetEntry.id) {
                        it.copy(occurrenceCount = it.occurrenceCount + sourceEntry.occurrenceCount)
                    } else it
                }
            val updatedSession = session.copy(dictionary = newDict)
            repository.saveSessionDictionary(updatedSession, newDict, session.lastPrivacyScore)
            val currentText = _workspace.value.anonymizationResult?.anonymizedText.orEmpty()
            val mergedText = currentText.replace(sourceEntry.tag, targetEntry.tag)
            val updatedResult = _workspace.value.anonymizationResult?.copy(
                anonymizedText = mergedText,
                updatedDictionary = newDict,
                spans = _workspace.value.anonymizationResult?.spans.orEmpty().map { sp ->
                    if (sp.tag == sourceEntry.tag) sp.copy(tag = targetEntry.tag, category = targetEntry.category) else sp
                }
            )
            _workspace.update {
                it.copy(
                    activeSession = updatedSession,
                    anonymizationResult = updatedResult,
                    statusMessage = app.getString(R.string.vm_merged_tags, sourceEntry.tag, targetEntry.tag)
                )
            }
        }
    }

    fun restoreFalsePositive(span: DetectedSpan, alsoAddToWhitelist: Boolean) {
        val filtered = _workspace.value.manualOverrides.filterNot { it.term.equals(span.originalText, ignoreCase = true) }
        val session = _workspace.value.activeSession?.let { s ->
            s.copy(dictionary = s.dictionary.filterNot { it.realValue.equals(span.originalText, ignoreCase = true) })
        }
        _workspace.update {
            it.copy(
                activeSession = session,
                manualOverrides = filtered + ManualOverride(span.originalText, span.category, restoreToPlain = true)
            )
        }
        if (alsoAddToWhitelist) {
            addGlobalRule(span.originalText, GlobalRuleType.WHITELIST, span.category)
        }
        runAnonymization(switchToPreview = true)
    }

    fun buildCopyableAnonymizedText(): String {
        val current = _workspace.value
        val base = current.anonymizationResult?.anonymizedText.orEmpty()
        if (base.isBlank()) return ""
        val code = current.activeSession?.shortCode
        return if (current.includeCtxFooter && !code.isNullOrBlank()) {
            "$base\n\n$code"
        } else base
    }

    fun copyAnonymizedText() {
        val text = buildCopyableAnonymizedText()
        if (text.isBlank()) return
        clipboardManager.copySensitiveText(
            label = app.getString(R.string.clip_label_anonymized),
            text = text,
            autoWipeSeconds = preferences.value.clipboardAutoWipeSeconds
        )
        _workspace.update { it.copy(statusMessage = app.getString(R.string.vm_copied_anonymized)) }
    }

    fun copyRehydratedText() {
        val text = _workspace.value.rehydrationResult?.restoredText.orEmpty()
        if (text.isBlank()) return
        clipboardManager.copySensitiveText(
            label = app.getString(R.string.clip_label_rehydrated),
            text = text,
            autoWipeSeconds = preferences.value.clipboardAutoWipeSeconds
        )
        _workspace.update { it.copy(statusMessage = app.getString(R.string.vm_copied_rehydrated)) }
    }

    fun runRehydration() {
        val input = _workspace.value.rehydrationInput
        val allSessions = sessions.value
        val preferred = _workspace.value.activeSession
        val res = privacyEngine.rehydrate(input, allSessions, preferred)
        _workspace.update { it.copy(rehydrationResult = res) }
    }

    fun cloneSessionForFollowUp(session: SessionRecord, openInWorkspace: Boolean = true) {
        viewModelScope.launch {
            val cloned = repository.cloneSessionDictionary(session, targetEphemeral = _workspace.value.isEphemeral)
            if (openInWorkspace) {
                _workspace.update {
                    it.copy(
                        activeSession = cloned,
                        activePreset = cloned.preset,
                        mode = WorkspaceMode.ANONYMIZE,
                        pane = WorkspacePane.INPUT,
                        inputText = "",
                        anonymizationResult = null,
                        statusMessage = app.getString(R.string.vm_cloned_session, cloned.shortCode)
                    )
                }
            } else {
                _workspace.update {
                    it.copy(statusMessage = app.getString(R.string.vm_cloned_session_short, cloned.shortCode))
                }
            }
        }
    }

    // --- Document Import / Export ---

    fun importDocument(uri: Uri) {
        viewModelScope.launch {
            _workspace.update { it.copy(isProcessing = true, statusMessage = null) }
            runCatching { documentProcessor.importDocument(uri) }
                .onSuccess { doc ->
                    _workspace.update {
                        it.copy(
                            inputText = doc.plainText,
                            importedDocxBlocks = doc.docxBlocks,
                            importedFileName = doc.fileName,
                            isProcessing = false,
                            pane = WorkspacePane.INPUT,
                            statusMessage = app.getString(R.string.vm_imported_file, doc.fileName)
                        )
                    }
                }
                .onFailure { err ->
                    _workspace.update {
                        it.copy(
                            isProcessing = false,
                            statusMessage = app.getString(R.string.vm_import_error, err.localizedMessage.orEmpty())
                        )
                    }
                }
        }
    }

    fun exportWorkspaceOutput(uri: Uri, format: String, isRehydrated: Boolean) {
        viewModelScope.launch {
            val content = if (isRehydrated) {
                _workspace.value.rehydrationResult?.restoredText.orEmpty()
            } else {
                buildCopyableAnonymizedText()
            }
            if (content.isBlank()) return@launch
            val session = _workspace.value.activeSession
            val badge = session?.shortCode ?: "#CTX:LOCAL"
            val title = session?.title ?: app.getString(R.string.vm_default_doc_title)
            runCatching {
                when (format) {
                    "docx" -> {
                        val replacements = if (!isRehydrated) {
                            session?.dictionary?.map { it.realValue to (it.shiftedDateValue ?: it.tag) }.orEmpty()
                        } else {
                            session?.dictionary?.map { (it.shiftedDateValue ?: it.tag) to it.realValue }.orEmpty()
                        }
                        documentProcessor.exportDocx(uri, content, _workspace.value.importedDocxBlocks, replacements)
                    }
                    "pdf" -> documentProcessor.exportFormattedPdf(uri, title, badge, content)
                    else -> documentProcessor.exportTxt(uri, content)
                }
            }.onSuccess {
                _workspace.update {
                    it.copy(statusMessage = app.getString(R.string.vm_exported_format, format.uppercase()))
                }
            }.onFailure { err ->
                _workspace.update {
                    it.copy(statusMessage = app.getString(R.string.vm_export_error, err.localizedMessage.orEmpty()))
                }
            }
        }
    }

    // --- OCR & Visual Redaction ---

    fun openOcrWithImage(uri: Uri) {
        _workspace.update { it.copy(ocrState = OcrUiState(isOpen = true, isLoading = true)) }
        viewModelScope.launch {
            runCatching { ocrManager.loadAndAnalyzeImage(uri) }
                .onSuccess { res ->
                    _workspace.update {
                        it.copy(
                            ocrState = OcrUiState(
                                isOpen = true,
                                isLoading = false,
                                analysis = res,
                                boxes = res.boxes,
                                statusMessage = if (res.usedLuminanceFallback) {
                                    app.getString(R.string.vm_ocr_luminance_fallback)
                                } else {
                                    app.getString(R.string.vm_ocr_lines_detected, res.boxes.size)
                                }
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _workspace.update {
                        it.copy(
                            ocrState = OcrUiState(
                                isOpen = true,
                                isLoading = false,
                                statusMessage = app.getString(R.string.vm_ocr_error, err.localizedMessage.orEmpty())
                            )
                        )
                    }
                }
        }
    }

    fun closeOcrDialog() {
        _workspace.update { it.copy(ocrState = OcrUiState()) }
    }

    fun toggleOcrBox(boxId: String) {
        _workspace.update { state ->
            val updated = state.ocrState.boxes.map { b ->
                if (b.id == boxId) b.copy(isSelected = !b.isSelected) else b
            }
            state.copy(ocrState = state.ocrState.copy(boxes = updated))
        }
    }

    fun addCustomRedactionBox(normalizedRect: RectF) {
        val box = OcrRedactionBox(
            id = UUID.randomUUID().toString(),
            normalizedRect = normalizedRect,
            detectedText = app.getString(R.string.vm_ocr_manual_area_label),
            isSensitiveSuggestion = true,
            isSelected = true,
            isCustom = true
        )
        _workspace.update { state ->
            state.copy(ocrState = state.ocrState.copy(boxes = state.ocrState.boxes + box))
        }
    }

    fun applyOcrTextToWorkspace() {
        val text = _workspace.value.ocrState.analysis?.extractedText.orEmpty()
        if (text.isNotBlank()) {
            _workspace.update {
                it.copy(
                    inputText = text,
                    ocrState = OcrUiState(),
                    mode = WorkspaceMode.ANONYMIZE
                )
            }
            runAnonymization(switchToPreview = true)
        }
    }

    fun exportRedactedImage(uri: Uri, asPdf: Boolean) {
        val ocr = _workspace.value.ocrState
        val source = ocr.analysis?.bitmap ?: return
        viewModelScope.launch {
            val burned = ocrManager.burnRedactionToBitmap(source, ocr.boxes)
            runCatching {
                if (asPdf) ocrManager.exportFlatRasterizedPdf(burned, uri)
                else ocrManager.exportExifFreePng(burned, uri)
            }.onSuccess {
                _workspace.update {
                    it.copy(
                        ocrState = it.ocrState.copy(
                            statusMessage = app.getString(
                                if (asPdf) R.string.vm_ocr_exported_pdf else R.string.vm_ocr_exported_png
                            )
                        )
                    )
                }
            }.onFailure { err ->
                _workspace.update {
                    it.copy(
                        ocrState = it.ocrState.copy(
                            statusMessage = app.getString(R.string.vm_export_error, err.localizedMessage.orEmpty())
                        )
                    )
                }
            }
        }
    }

    // --- Voice Note ---

    fun setVoiceDialogVisible(visible: Boolean) {
        _workspace.update { it.copy(showVoiceDialog = visible) }
    }

    suspend fun anonymizeVoicePreview(transcript: String): AnonymizationResult {
        val prefs = preferences.value
        val tempSession = SessionRecord(
            id = "VOICE-PREVIEW",
            shortCode = app.getString(R.string.vm_voice_preview_code),
            title = app.getString(R.string.vm_voice_session_title),
            preset = _workspace.value.activePreset,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastUsedAt = System.currentTimeMillis(),
            lastPrivacyScore = 100,
            isEphemeral = true
        )
        return privacyEngine.anonymize(
            inputText = transcript,
            session = tempSession,
            preset = _workspace.value.activePreset,
            customCategories = prefs.customCategories,
            globalRules = globalRules.value,
            dateShiftingEnabled = prefs.dateShiftingEnabled,
            dateShiftDays = prefs.dateShiftDays
        )
    }

    fun applyVoiceTranscriptToWorkspace(transcript: String) {
        _workspace.update {
            it.copy(
                inputText = transcript,
                showVoiceDialog = false,
                mode = WorkspaceMode.ANONYMIZE
            )
        }
        runAnonymization(switchToPreview = true)
    }

    // --- History & Dictionary Management ---

    fun renameSession(sessionId: String, title: String) {
        viewModelScope.launch { repository.renameSession(sessionId, title) }
    }

    fun deleteSession(session: SessionRecord) {
        viewModelScope.launch {
            repository.deleteSession(session)
            if (_workspace.value.activeSession?.id == session.id) {
                _workspace.update { it.copy(activeSession = null, anonymizationResult = null) }
            }
        }
    }

    fun updateDictionaryEntry(session: SessionRecord, updatedEntry: DictionaryEntry) {
        viewModelScope.launch { repository.updateDictionaryEntry(session, updatedEntry) }
    }

    fun deleteDictionaryEntry(session: SessionRecord, entryId: String) {
        viewModelScope.launch { repository.deleteDictionaryEntry(session, entryId) }
    }

    // --- Global Rules ---

    fun addGlobalRule(term: String, type: GlobalRuleType, category: EntityCategory) {
        viewModelScope.launch { repository.addGlobalRule(term, type, category) }
    }

    fun deleteGlobalRule(ruleId: String) {
        viewModelScope.launch { repository.deleteGlobalRule(ruleId) }
    }

    // --- Preferences, Backup, Wipe ---

    fun setBiometricEnabled(enabled: Boolean) = securityPrefs.setBiometricEnabled(enabled)

    fun setOverlayBubbleEnabled(enabled: Boolean) {
        securityPrefs.setOverlayBubbleEnabled(enabled)
        if (enabled) FloatingOverlayService.start(app) else FloatingOverlayService.stop(app)
    }

    fun setDefaultPreset(preset: ProtectionPreset) {
        securityPrefs.setDefaultPreset(preset)
        _workspace.update { it.copy(activePreset = preset) }
    }

    fun setDefaultIncludeCtxFooter(include: Boolean) {
        securityPrefs.setDefaultIncludeCtxFooter(include)
        _workspace.update { it.copy(includeCtxFooter = include) }
    }

    fun setClipboardAutoWipeSeconds(seconds: Int) = securityPrefs.setClipboardAutoWipeSeconds(seconds)
    fun setEphemeralTtlMinutes(minutes: Int) = securityPrefs.setEphemeralTtlMinutes(minutes)
    fun setDateShifting(enabled: Boolean, days: Int) = securityPrefs.setDateShifting(enabled, days)
    fun setCustomCategories(cats: Set<EntityCategory>) = securityPrefs.setCustomCategories(cats)
    fun setFontScale(scale: FontScaleOption) = securityPrefs.setFontScale(scale)
    fun setHighContrast(enabled: Boolean) = securityPrefs.setHighContrast(enabled)
    fun setExtendedBadgeLabels(enabled: Boolean) = securityPrefs.setExtendedBadgeLabels(enabled)
    fun setReduceAnimations(enabled: Boolean) = securityPrefs.setReduceAnimations(enabled)
    fun setThemeMode(mode: ThemeModeOption) = securityPrefs.setThemeMode(mode)

    fun refreshSlmStatus() {
        _slmStatus.value = app.localSlmEngine.getStatus()
    }

    suspend fun exportBackup(uri: Uri, passphrase: String): Result<Unit> = runCatching {
        val bytes = repository.exportEncryptedBackup(passphrase)
        app.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            ?: error(app.getString(R.string.err_backup_dest))
    }

    suspend fun restoreBackup(uri: Uri, passphrase: String): Result<Pair<Int, Int>> = runCatching {
        val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error(app.getString(R.string.err_backup_read))
        repository.restoreEncryptedBackup(bytes, passphrase)
    }

    fun wipeAllLocalData() {
        viewModelScope.launch {
            FloatingOverlayService.stop(app)
            clipboardManager.wipeClipboardNow()
            repository.wipeAllLocalData()
            _workspace.value = WorkspaceUiState()
            _authState.value = AuthGateState.ONBOARDING
        }
    }

    fun clearStatusMessage() {
        _workspace.update { it.copy(statusMessage = null) }
    }

    private fun deriveSessionTitle(text: String, fileName: String?): String {
        if (!fileName.isNullOrBlank()) {
            return fileName.substringBeforeLast('.').take(36)
        }
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return if (firstLine.isEmpty()) app.getString(R.string.vm_default_session_title) else firstLine.take(36)
    }
}
