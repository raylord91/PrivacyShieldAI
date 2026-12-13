package it.privacyshield.data.repository

import android.content.Context
import it.privacyshield.R
import it.privacyshield.data.ephemeral.EphemeralMemoryStore
import it.privacyshield.data.local.AuditLogEntity
import it.privacyshield.data.local.GlobalRuleEntity
import it.privacyshield.data.local.PrivacyShieldDatabase
import it.privacyshield.data.local.SessionEntity
import it.privacyshield.data.local.toDomain
import it.privacyshield.data.local.toEntity
import it.privacyshield.domain.model.AuditLogEntry
import it.privacyshield.domain.model.DictionaryEntry
import it.privacyshield.domain.model.EncryptedBackupPayload
import it.privacyshield.domain.model.EntityCategory
import it.privacyshield.domain.model.GlobalRule
import it.privacyshield.domain.model.GlobalRuleType
import it.privacyshield.domain.model.ProtectionPreset
import it.privacyshield.domain.model.SessionRecord
import it.privacyshield.security.KeystoreCryptoManager
import it.privacyshield.security.SecurityPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.SecureRandom
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

class PrivacyRepository(
    private val context: Context,
    private val securityPreferences: SecurityPreferences,
    private val cryptoManager: KeystoreCryptoManager,
    val ephemeralStore: EphemeralMemoryStore
) {
    private var dbInstance: PrivacyShieldDatabase? = null
    private val dbLock = Any()
    private val random = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    private fun database(): PrivacyShieldDatabase {
        dbInstance?.let { return it }
        synchronized(dbLock) {
            dbInstance?.let { return it }
            val passphrase = securityPreferences.getOrCreateDatabasePassphrase()
            val created = PrivacyShieldDatabase.create(context, passphrase)
            passphrase.fill(0)
            dbInstance = created
            return created
        }
    }

    fun observeSavedSessions(): Flow<List<SessionRecord>> {
        val dao = database().sessionDao()
        return combine(
            dao.observeSessions(),
            dao.observeAllDictionaryEntries()
        ) { sessions, entries ->
            val grouped = entries.groupBy { it.sessionId }
            sessions.map { entity ->
                val dict = grouped[entity.id].orEmpty().map { it.toDomain() }
                entity.toDomain(dict)
            }
        }
    }

    fun observeAllSessionsIncludingEphemeral(): Flow<List<SessionRecord>> {
        return combine(
            observeSavedSessions(),
            ephemeralStore.sessions
        ) { saved, ephMap ->
            ephemeralStore.purgeExpired()
            val activeEph = ephMap.values.sortedByDescending { it.lastUsedAt }
            activeEph + saved
        }
    }

    fun observeGlobalRules(): Flow<List<GlobalRule>> {
        return database().globalRuleDao().observeRules().map { list ->
            list.map { it.toDomain() }
        }
    }

    suspend fun getGlobalRulesOnce(): List<GlobalRule> {
        return database().globalRuleDao().getRulesOnce().map { it.toDomain() }
    }

    fun observeAuditLogs(): Flow<List<AuditLogEntry>> {
        return database().auditLogDao().observeAuditLogs().map { list ->
            list.map { it.toDomain() }
        }
    }

    suspend fun getAllSessionsOnce(): List<SessionRecord> {
        val dao = database().sessionDao()
        val sessions = dao.getAllSessionsOnce()
        val result = mutableListOf<SessionRecord>()
        result += ephemeralStore.getAllActive()
        for (entity in sessions) {
            val dict = dao.getDictionaryForSession(entity.id).map { it.toDomain() }
            result += entity.toDomain(dict)
        }
        return result
    }

    suspend fun createSession(
        title: String,
        preset: ProtectionPreset,
        isEphemeral: Boolean,
        ttlMinutes: Int
    ): SessionRecord {
        if (isEphemeral) {
            return ephemeralStore.createEphemeralSession(preset = preset, ttlMinutes = ttlMinutes, title = title)
        }
        val now = System.currentTimeMillis()
        val hex = generateShortHex()
        val techId = "CTX-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}-$hex"
        val session = SessionRecord(
            id = techId,
            shortCode = "#CTX:$hex",
            title = title,
            preset = preset,
            createdAt = now,
            updatedAt = now,
            lastUsedAt = now,
            lastPrivacyScore = 100,
            isEphemeral = false,
            dictionary = emptyList()
        )
        database().sessionDao().upsertSession(
            SessionEntity(
                id = session.id,
                shortCode = session.shortCode,
                title = session.title,
                presetName = session.preset.name,
                createdAt = session.createdAt,
                updatedAt = session.updatedAt,
                lastUsedAt = session.lastUsedAt,
                lastPrivacyScore = session.lastPrivacyScore
            )
        )
        logAudit(
            "SESSION_CREATE",
            session.shortCode,
            context.getString(R.string.audit_session_create_fmt, session.title, context.getString(preset.labelRes))
        )
        return session
    }

    suspend fun saveSessionDictionary(
        session: SessionRecord,
        dictionary: List<DictionaryEntry>,
        privacyScore: Int
    ) {
        if (session.isEphemeral) {
            ephemeralStore.updateDictionary(session.id, dictionary, privacyScore)
            return
        }
        val now = System.currentTimeMillis()
        val entity = SessionEntity(
            id = session.id,
            shortCode = session.shortCode,
            title = session.title,
            presetName = session.preset.name,
            createdAt = session.createdAt,
            updatedAt = now,
            lastUsedAt = now,
            lastPrivacyScore = privacyScore
        )
        database().sessionDao().saveSessionWithDictionary(
            session = entity,
            entries = dictionary.map { it.copy(sessionId = session.id).toEntity() }
        )
    }

    suspend fun renameSession(sessionId: String, newTitle: String) {
        val clean = newTitle.trim().ifEmpty { return }
        val eph = ephemeralStore.getSession(sessionId)
        if (eph != null) {
            ephemeralStore.upsertEphemeralSession(
                eph.copy(title = clean),
                securityPreferences.preferences.value.ephemeralTtlMinutes
            )
            return
        }
        database().sessionDao().renameSession(sessionId, clean, System.currentTimeMillis())
        val session = database().sessionDao().getSessionById(sessionId)
        logAudit(
            "SESSION_RENAME",
            session?.shortCode ?: "GLOBAL",
            context.getString(R.string.audit_session_rename_fmt, clean)
        )
    }

    suspend fun cloneSessionDictionary(source: SessionRecord, targetEphemeral: Boolean): SessionRecord {
        val newTitle = context.getString(R.string.session_followup_fmt, source.title)
        val ttl = securityPreferences.preferences.value.ephemeralTtlMinutes
        val cloned = createSession(
            title = newTitle,
            preset = source.preset,
            isEphemeral = targetEphemeral,
            ttlMinutes = ttl
        )
        val clonedEntries = source.dictionary.map { entry ->
            entry.copy(
                id = UUID.randomUUID().toString(),
                sessionId = cloned.id
            )
        }
        saveSessionDictionary(cloned, clonedEntries, source.lastPrivacyScore)
        if (!targetEphemeral) {
            logAudit(
                "SESSION_CLONE",
                cloned.shortCode,
                context.getString(R.string.audit_session_clone_fmt, source.shortCode, clonedEntries.size)
            )
        }
        return cloned.copy(dictionary = clonedEntries)
    }

    suspend fun updateDictionaryEntry(session: SessionRecord, updatedEntry: DictionaryEntry) {
        val newDict = session.dictionary.map { if (it.id == updatedEntry.id) updatedEntry else it }
        saveSessionDictionary(session, newDict, session.lastPrivacyScore)
        if (!session.isEphemeral) {
            logAudit(
                "DICT_EDIT",
                session.shortCode,
                context.getString(R.string.audit_dict_edit_fmt, context.getString(updatedEntry.category.shortBadgeRes))
            )
        }
    }

    suspend fun deleteDictionaryEntry(session: SessionRecord, entryId: String) {
        val newDict = session.dictionary.filterNot { it.id == entryId }
        saveSessionDictionary(session, newDict, session.lastPrivacyScore)
        if (!session.isEphemeral) {
            logAudit("DICT_DELETE", session.shortCode, context.getString(R.string.audit_dict_delete))
        }
    }

    suspend fun deleteSession(session: SessionRecord) {
        if (session.isEphemeral) {
            ephemeralStore.destroySession(session.id)
            return
        }
        database().sessionDao().deleteSession(session.id)
        logAudit("SESSION_DELETE", session.shortCode, context.getString(R.string.audit_session_delete_fmt, session.title))
    }

    suspend fun addGlobalRule(term: String, type: GlobalRuleType, category: EntityCategory) {
        val cleaned = term.trim()
        if (cleaned.isEmpty()) return
        val rule = GlobalRuleEntity(
            id = UUID.randomUUID().toString(),
            term = cleaned,
            typeName = type.name,
            categoryName = category.name,
            createdAt = System.currentTimeMillis()
        )
        database().globalRuleDao().upsertRule(rule)
        logAudit(
            "RULE_ADD",
            "GLOBAL",
            context.getString(R.string.audit_rule_add_fmt, type.name, context.getString(category.shortBadgeRes))
        )
    }

    suspend fun deleteGlobalRule(ruleId: String) {
        database().globalRuleDao().deleteRule(ruleId)
        logAudit("RULE_DELETE", "GLOBAL", context.getString(R.string.audit_rule_delete))
    }

    suspend fun logAudit(actionType: String, sessionCode: String, summary: String) {
        database().auditLogDao().insertLog(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                actionType = actionType,
                sessionCode = sessionCode,
                summary = summary
            )
        )
    }

    suspend fun exportEncryptedBackup(passphrase: String): ByteArray {
        val dao = database().sessionDao()
        val savedSessions = dao.getAllSessionsOnce().map { entity ->
            val dict = dao.getDictionaryForSession(entity.id).map { it.toDomain() }
            entity.toDomain(dict)
        }
        val rules = database().globalRuleDao().getRulesOnce().map { it.toDomain() }
        val payload = EncryptedBackupPayload(
            exportedAt = System.currentTimeMillis(),
            sessions = savedSessions,
            rules = rules
        )
        val jsonBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        logAudit(
            "BACKUP_EXPORT",
            "GLOBAL",
            context.getString(R.string.audit_backup_export_fmt, savedSessions.size, rules.size)
        )
        return cryptoManager.encryptBackup(jsonBytes, passphrase)
    }

    suspend fun restoreEncryptedBackup(encryptedBytes: ByteArray, passphrase: String): Pair<Int, Int> {
        val plainJson = cryptoManager.decryptBackup(encryptedBytes, passphrase).toString(Charsets.UTF_8)
        val payload = json.decodeFromString<EncryptedBackupPayload>(plainJson)
        val dao = database().sessionDao()
        val ruleDao = database().globalRuleDao()
        payload.sessions.forEach { session ->
            dao.saveSessionWithDictionary(
                SessionEntity(
                    id = session.id,
                    shortCode = session.shortCode,
                    title = session.title,
                    presetName = session.preset.name,
                    createdAt = session.createdAt,
                    updatedAt = session.updatedAt,
                    lastUsedAt = session.lastUsedAt,
                    lastPrivacyScore = session.lastPrivacyScore
                ),
                session.dictionary.map { it.copy(sessionId = session.id).toEntity() }
            )
        }
        payload.rules.forEach { rule ->
            ruleDao.upsertRule(
                GlobalRuleEntity(
                    id = rule.id,
                    term = rule.term,
                    typeName = rule.type.name,
                    categoryName = rule.category.name,
                    createdAt = rule.createdAt
                )
            )
        }
        logAudit(
            "BACKUP_RESTORE",
            "GLOBAL",
            context.getString(R.string.audit_backup_restore_fmt, payload.sessions.size, payload.rules.size)
        )
        return payload.sessions.size to payload.rules.size
    }

    suspend fun wipeAllLocalData() {
        ephemeralStore.destroyAll()
        runCatching {
            database().auditLogDao().deleteAllLogs()
            database().globalRuleDao().deleteAllRules()
            database().sessionDao().deleteAllSessions()
            dbInstance?.close()
            dbInstance = null
        }
        context.deleteDatabase(PrivacyShieldDatabase.DB_NAME)
        File(context.cacheDir, "exports").deleteRecursively()
        securityPreferences.wipeAllPreferences()
        cryptoManager.deleteKeystoreKey()
    }

    private fun generateShortHex(): String {
        val chars = "0123456789ABCDEF"
        return (1..4).map { chars[random.nextInt(chars.length)] }.joinToString("")
    }
}
