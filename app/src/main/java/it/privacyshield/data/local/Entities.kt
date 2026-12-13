package it.privacyshield.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import it.privacyshield.domain.model.AuditLogEntry
import it.privacyshield.domain.model.DetectionSource
import it.privacyshield.domain.model.DictionaryEntry
import it.privacyshield.domain.model.EntityCategory
import it.privacyshield.domain.model.GlobalRule
import it.privacyshield.domain.model.GlobalRuleType
import it.privacyshield.domain.model.ProtectionPreset
import it.privacyshield.domain.model.SessionRecord

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val id: String,
    val shortCode: String,
    val title: String,
    val presetName: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastUsedAt: Long,
    val lastPrivacyScore: Int
)

@Entity(
    tableName = "dictionary_entries",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class DictionaryEntryEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val tag: String,
    val normalizedTag: String,
    val realValue: String,
    val categoryName: String,
    val occurrenceCount: Int,
    val sourceName: String,
    val shiftedDateOriginal: String? = null,
    val shiftedDateValue: String? = null
)

@Entity(tableName = "global_rules")
data class GlobalRuleEntity(
    @PrimaryKey val id: String,
    val term: String,
    val typeName: String,
    val categoryName: String,
    val createdAt: Long
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val actionType: String,
    val sessionCode: String,
    val summary: String
)

fun SessionEntity.toDomain(entries: List<DictionaryEntry>): SessionRecord = SessionRecord(
    id = id,
    shortCode = shortCode,
    title = title,
    preset = runCatching { ProtectionPreset.valueOf(presetName) }.getOrDefault(ProtectionPreset.STANDARD),
    createdAt = createdAt,
    updatedAt = updatedAt,
    lastUsedAt = lastUsedAt,
    lastPrivacyScore = lastPrivacyScore,
    isEphemeral = false,
    expiresAt = null,
    dictionary = entries
)

fun DictionaryEntryEntity.toDomain(): DictionaryEntry = DictionaryEntry(
    id = id,
    sessionId = sessionId,
    tag = tag,
    normalizedTag = normalizedTag,
    realValue = realValue,
    category = runCatching { EntityCategory.valueOf(categoryName) }.getOrDefault(EntityCategory.CUSTOM),
    occurrenceCount = occurrenceCount,
    source = runCatching { DetectionSource.valueOf(sourceName) }.getOrDefault(DetectionSource.DETERMINISTIC),
    shiftedDateOriginal = shiftedDateOriginal,
    shiftedDateValue = shiftedDateValue
)

fun DictionaryEntry.toEntity(): DictionaryEntryEntity = DictionaryEntryEntity(
    id = id,
    sessionId = sessionId,
    tag = tag,
    normalizedTag = normalizedTag,
    realValue = realValue,
    categoryName = category.name,
    occurrenceCount = occurrenceCount,
    sourceName = source.name,
    shiftedDateOriginal = shiftedDateOriginal,
    shiftedDateValue = shiftedDateValue
)

fun GlobalRuleEntity.toDomain(): GlobalRule = GlobalRule(
    id = id,
    term = term,
    type = runCatching { GlobalRuleType.valueOf(typeName) }.getOrDefault(GlobalRuleType.BLACKLIST),
    category = runCatching { EntityCategory.valueOf(categoryName) }.getOrDefault(EntityCategory.CUSTOM),
    createdAt = createdAt
)

fun AuditLogEntity.toDomain(): AuditLogEntry = AuditLogEntry(
    id = id,
    timestamp = timestamp,
    actionType = actionType,
    sessionCode = sessionCode,
    summary = summary
)
