package it.privacyshield.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY lastUsedAt DESC")
    fun observeSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY lastUsedAt DESC")
    suspend fun getAllSessionsOnce(): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: String): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: SessionEntity)

    @Query("UPDATE sessions SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameSession(id: String, title: String, updatedAt: Long)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: String)

    @Query("DELETE FROM sessions")
    suspend fun deleteAllSessions()

    @Query("SELECT * FROM dictionary_entries WHERE sessionId = :sessionId ORDER BY tag ASC")
    fun observeDictionaryForSession(sessionId: String): Flow<List<DictionaryEntryEntity>>

    @Query("SELECT * FROM dictionary_entries")
    fun observeAllDictionaryEntries(): Flow<List<DictionaryEntryEntity>>

    @Query("SELECT * FROM dictionary_entries WHERE sessionId = :sessionId")
    suspend fun getDictionaryForSession(sessionId: String): List<DictionaryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDictionaryEntries(entries: List<DictionaryEntryEntity>)

    @Query("DELETE FROM dictionary_entries WHERE id = :entryId")
    suspend fun deleteDictionaryEntry(entryId: String)

    @Query("DELETE FROM dictionary_entries WHERE sessionId = :sessionId")
    suspend fun clearSessionDictionary(sessionId: String)

    @Transaction
    suspend fun saveSessionWithDictionary(
        session: SessionEntity,
        entries: List<DictionaryEntryEntity>
    ) {
        upsertSession(session)
        clearSessionDictionary(session.id)
        if (entries.isNotEmpty()) {
            upsertDictionaryEntries(entries)
        }
    }
}

@Dao
interface GlobalRuleDao {
    @Query("SELECT * FROM global_rules ORDER BY createdAt DESC")
    fun observeRules(): Flow<List<GlobalRuleEntity>>

    @Query("SELECT * FROM global_rules ORDER BY createdAt DESC")
    suspend fun getRulesOnce(): List<GlobalRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: GlobalRuleEntity)

    @Query("DELETE FROM global_rules WHERE id = :id")
    suspend fun deleteRule(id: String)

    @Query("DELETE FROM global_rules")
    suspend fun deleteAllRules()
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT 500")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: AuditLogEntity)

    @Query("DELETE FROM audit_logs")
    suspend fun deleteAllLogs()
}
