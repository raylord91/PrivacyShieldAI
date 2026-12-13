package it.privacyshield.data.ephemeral

import it.privacyshield.domain.model.DictionaryEntry
import it.privacyshield.domain.model.ProtectionPreset
import it.privacyshield.domain.model.SessionRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.SecureRandom
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class EphemeralMemoryStore {
    private val random = SecureRandom()
    private val _sessions = MutableStateFlow<Map<String, SessionRecord>>(emptyMap())
    val sessions: StateFlow<Map<String, SessionRecord>> = _sessions.asStateFlow()

    fun createEphemeralSession(
        preset: ProtectionPreset,
        ttlMinutes: Int,
        title: String
    ): SessionRecord {
        purgeExpired()
        val now = System.currentTimeMillis()
        val shortHex = generateShortHex()
        val techId = "CTX-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}-$shortHex"
        val session = SessionRecord(
            id = techId,
            shortCode = "#CTX:$shortHex",
            title = title,
            preset = preset,
            createdAt = now,
            updatedAt = now,
            lastUsedAt = now,
            lastPrivacyScore = 100,
            isEphemeral = true,
            expiresAt = now + ttlMinutes * 60_000L,
            dictionary = emptyList()
        )
        _sessions.update { it + (session.id to session) }
        return session
    }

    fun upsertEphemeralSession(session: SessionRecord, ttlMinutes: Int): SessionRecord {
        val now = System.currentTimeMillis()
        val updated = session.copy(
            isEphemeral = true,
            updatedAt = now,
            lastUsedAt = now,
            expiresAt = session.expiresAt ?: (now + ttlMinutes * 60_000L)
        )
        _sessions.update { it + (updated.id to updated) }
        return updated
    }

    fun updateDictionary(sessionId: String, dictionary: List<DictionaryEntry>, privacyScore: Int) {
        val now = System.currentTimeMillis()
        _sessions.update { current ->
            val existing = current[sessionId] ?: return@update current
            current + (sessionId to existing.copy(
                dictionary = dictionary,
                lastPrivacyScore = privacyScore,
                updatedAt = now,
                lastUsedAt = now
            ))
        }
    }

    fun getSession(sessionId: String): SessionRecord? {
        purgeExpired()
        return _sessions.value[sessionId]
    }

    fun getAllActive(): List<SessionRecord> {
        purgeExpired()
        return _sessions.value.values.sortedByDescending { it.lastUsedAt }
    }

    fun destroySession(sessionId: String) {
        _sessions.update { it - sessionId }
    }

    fun purgeExpired() {
        val now = System.currentTimeMillis()
        _sessions.update { map ->
            map.filterValues { session ->
                val exp = session.expiresAt
                exp == null || exp > now
            }
        }
    }

    fun destroyAll() {
        _sessions.value = emptyMap()
    }

    private fun generateShortHex(): String {
        val chars = "0123456789ABCDEF"
        return (1..4).map { chars[random.nextInt(chars.length)] }.joinToString("")
    }
}
