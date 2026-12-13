package it.privacyshield.engine

import it.privacyshield.R
import it.privacyshield.domain.model.AnonymizationResult
import it.privacyshield.domain.model.DetectedSpan
import it.privacyshield.domain.model.DetectionSource
import it.privacyshield.domain.model.DictionaryEntry
import it.privacyshield.domain.model.EntityCategory
import it.privacyshield.domain.model.GlobalRule
import it.privacyshield.domain.model.GlobalRuleType
import it.privacyshield.domain.model.PrivacyScoreLevel
import it.privacyshield.domain.model.PrivacyScoreResult
import it.privacyshield.domain.model.PrivacyWarning
import it.privacyshield.domain.model.ProtectionPreset
import it.privacyshield.domain.model.RehydrationResult
import it.privacyshield.domain.model.RehydrationSegment
import it.privacyshield.domain.model.SessionRecord
import java.util.Locale
import java.util.UUID

data class ManualOverride(
    val term: String,
    val category: EntityCategory,
    val restoreToPlain: Boolean = false
)

class PrivacyEngine(
    private val localSlmEngine: LocalSlmEngine? = null
) {

    fun activeCategoriesForPreset(
        preset: ProtectionPreset,
        customCategories: Set<EntityCategory>
    ): Set<EntityCategory> = when (preset) {
        ProtectionPreset.LEGGERO -> setOf(
            EntityCategory.CODICE_FISCALE,
            EntityCategory.PARTITA_IVA,
            EntityCategory.IBAN,
            EntityCategory.EMAIL,
            EntityCategory.TELEFONO,
            EntityCategory.IPV4,
            EntityCategory.API_KEY_TOKEN
        )
        ProtectionPreset.STANDARD -> setOf(
            EntityCategory.CODICE_FISCALE,
            EntityCategory.PARTITA_IVA,
            EntityCategory.IBAN,
            EntityCategory.EMAIL,
            EntityCategory.TELEFONO,
            EntityCategory.IPV4,
            EntityCategory.API_KEY_TOKEN,
            EntityCategory.PERSONA,
            EntityCategory.NOME,
            EntityCategory.COGNOME,
            EntityCategory.AZIENDA,
            EntityCategory.RUOLO
        )
        ProtectionPreset.MASSIMO_GDPR -> EntityCategory.entries.toSet()
        ProtectionPreset.CUSTOM -> customCategories
    }

    suspend fun anonymize(
        inputText: String,
        session: SessionRecord,
        preset: ProtectionPreset,
        customCategories: Set<EntityCategory>,
        globalRules: List<GlobalRule>,
        dateShiftingEnabled: Boolean,
        dateShiftDays: Int,
        manualOverrides: List<ManualOverride> = emptyList(),
        useSlmIfAvailable: Boolean = true
    ): AnonymizationResult {
        if (inputText.isEmpty()) {
            return AnonymizationResult(
                anonymizedText = "",
                spans = emptyList(),
                updatedDictionary = session.dictionary,
                privacyScore = PrivacyScoreResult(100, PrivacyScoreLevel.ELEVATO, emptyList()),
                usedSlm = false
            )
        }

        val allowedCategories = activeCategoriesForPreset(preset, customCategories)
        val whitelistTerms = globalRules
            .filter { it.type == GlobalRuleType.WHITELIST }
            .map { it.term.lowercase(Locale.ROOT) }
            .toSet()

        val candidates = mutableListOf<RawCandidate>()

        // 1. Existing dictionary terms from this session (keeps multi-turn consistency)
        session.dictionary.forEach { entry ->
            if (entry.realValue.length >= 2) {
                findExactOccurrences(inputText, entry.realValue, ignoreCase = entry.category in setOf(EntityCategory.NOME, EntityCategory.COGNOME, EntityCategory.PERSONA, EntityCategory.CUSTOM))
                    .forEach { (s, e) ->
                        candidates += RawCandidate(
                            start = s,
                            end = e,
                            text = inputText.substring(s, e),
                            category = entry.category,
                            source = if (entry.source == DetectionSource.MANUAL) DetectionSource.MANUAL else DetectionSource.DETERMINISTIC
                        )
                    }
            }
        }

        // 2. Manual user overrides (highest priority = 4)
        val restoredTerms = manualOverrides.filter { it.restoreToPlain }.map { it.term.lowercase(Locale.ROOT) }.toSet()
        manualOverrides.filter { !it.restoreToPlain && it.term.isNotBlank() }.forEach { ov ->
            findExactOccurrences(inputText, ov.term, ignoreCase = true).forEach { (s, e) ->
                candidates += RawCandidate(
                    start = s,
                    end = e,
                    text = inputText.substring(s, e),
                    category = ov.category,
                    source = DetectionSource.MANUAL
                )
            }
        }

        // 3. Global Blacklist rules (priority = 3)
        globalRules.filter { it.type == GlobalRuleType.BLACKLIST && it.term.isNotBlank() }.forEach { rule ->
            findExactOccurrences(inputText, rule.term, ignoreCase = true).forEach { (s, e) ->
                candidates += RawCandidate(
                    start = s,
                    end = e,
                    text = inputText.substring(s, e),
                    category = rule.category,
                    source = DetectionSource.BLACKLIST
                )
            }
        }

        // 4. Level 1 Deterministic (priority = 2)
        val level1 = DeterministicValidators.detectAll(inputText)
        candidates += level1.filter { it.category in allowedCategories }

        // 5. Level 2 SLM + Italian Heuristic NER (priority = 1)
        var usedSlm = false
        val nerCandidates = mutableListOf<RawCandidate>()
        if (useSlmIfAvailable && localSlmEngine != null) {
            val (slmRan, slmEntities) = localSlmEngine.detectEntitiesWithSlm(inputText)
            usedSlm = slmRan
            nerCandidates += slmEntities
        }
        nerCandidates += ItalianNerEngine.detectAll(inputText)
        candidates += nerCandidates.filter { it.category in allowedCategories }

        // Filter out Whitelist & user-restored terms unless overridden as MANUAL
        val filtered = candidates.filter { cand ->
            val lower = cand.text.lowercase(Locale.ROOT)
            if (cand.source == DetectionSource.MANUAL) true
            else lower !in whitelistTerms && lower !in restoredTerms
        }

        // Resolve overlaps by Priority DESC -> Length DESC -> Start ASC
        val resolvedRaw = resolveOverlaps(filtered)

        // Coreference & Tag Assignment
        val mutableDict = session.dictionary.toMutableList()
        val categoryCounters = mutableMapOf<EntityCategory, Int>()
        EntityCategory.entries.forEach { cat ->
            val maxIdx = mutableDict
                .filter { it.category == cat }
                .mapNotNull { Regex("""_(\d+)$""").find(it.normalizedTag)?.groupValues?.get(1)?.toIntOrNull() }
                .maxOrNull() ?: 0
            categoryCounters[cat] = maxIdx
        }

        // Track linked Nome/Cognome pairs so "Mario Rossi" -> [NOME_1] [COGNOME_1] and later "sig. Rossi" -> sig. [COGNOME_1]
        val surnameToTag = mutableMapOf<String, DictionaryEntry>()
        val firstNameToTag = mutableMapOf<String, DictionaryEntry>()
        mutableDict.forEach { entry ->
            if (entry.category == EntityCategory.COGNOME) {
                surnameToTag[entry.realValue.lowercase(Locale.ITALIAN)] = entry
            } else if (entry.category == EntityCategory.NOME) {
                firstNameToTag[entry.realValue.lowercase(Locale.ITALIAN)] = entry
            }
        }

        val finalSpans = mutableListOf<DetectedSpan>()
        val occurrenceDeltas = mutableMapOf<String, Int>()

        for (raw in resolvedRaw) {
            // Check if PERSONA has 2+ tokens and should decompose into NOME_k + COGNOME_k for coreference
            val tokens = raw.text.trim().split(Regex("\\s+"))
            if (raw.category == EntityCategory.PERSONA && tokens.size == 2 &&
                EntityCategory.NOME in allowedCategories && EntityCategory.COGNOME in allowedCategories
            ) {
                val firstToken = tokens[0]
                val secondToken = tokens[1]
                val firstEntry = getOrCreateEntry(
                    realValue = firstToken,
                    category = EntityCategory.NOME,
                    source = raw.source,
                    sessionId = session.id,
                    dict = mutableDict,
                    counters = categoryCounters,
                    shiftedValue = null
                )
                firstNameToTag[firstToken.lowercase(Locale.ITALIAN)] = firstEntry

                val secondEntry = getOrCreateEntry(
                    realValue = secondToken,
                    category = EntityCategory.COGNOME,
                    source = raw.source,
                    sessionId = session.id,
                    dict = mutableDict,
                    counters = categoryCounters,
                    shiftedValue = null
                )
                surnameToTag[secondToken.lowercase(Locale.ITALIAN)] = secondEntry

                val firstEnd = raw.start + firstToken.length
                val secondStart = raw.text.indexOf(secondToken, startIndex = firstToken.length).let { idx ->
                    if (idx >= 0) raw.start + idx else raw.end - secondToken.length
                }

                val corefGroup = "COREF_${firstEntry.normalizedTag}_${secondEntry.normalizedTag}"
                finalSpans += DetectedSpan(
                    id = UUID.randomUUID().toString(),
                    start = raw.start,
                    end = firstEnd,
                    originalText = firstToken,
                    category = EntityCategory.NOME,
                    tag = firstEntry.tag,
                    source = raw.source,
                    corefGroupId = corefGroup
                )
                finalSpans += DetectedSpan(
                    id = UUID.randomUUID().toString(),
                    start = secondStart,
                    end = secondStart + secondToken.length,
                    originalText = secondToken,
                    category = EntityCategory.COGNOME,
                    tag = secondEntry.tag,
                    source = raw.source,
                    corefGroupId = corefGroup
                )
                occurrenceDeltas[firstEntry.id] = (occurrenceDeltas[firstEntry.id] ?: 0) + 1
                occurrenceDeltas[secondEntry.id] = (occurrenceDeltas[secondEntry.id] ?: 0) + 1
                continue
            }

            // Single token coreference lookup (e.g., "sig. Rossi" or "Mario")
            val lower = raw.text.trim().lowercase(Locale.ITALIAN)
            val resolvedCategory: EntityCategory
            val matchedCorefEntry: DictionaryEntry? = when {
                (raw.category == EntityCategory.COGNOME || raw.category == EntityCategory.PERSONA) && surnameToTag.containsKey(lower) -> {
                    resolvedCategory = EntityCategory.COGNOME
                    surnameToTag[lower]
                }
                (raw.category == EntityCategory.NOME || raw.category == EntityCategory.PERSONA) && firstNameToTag.containsKey(lower) -> {
                    resolvedCategory = EntityCategory.NOME
                    firstNameToTag[lower]
                }
                else -> {
                    resolvedCategory = raw.category
                    null
                }
            }

            val shiftedDateStr = if (resolvedCategory == EntityCategory.DATA && dateShiftingEnabled && raw.parsedDate != null) {
                DeterministicValidators.formatShiftedDate(raw.parsedDate, dateShiftDays, raw.dateFormatterPattern)
            } else null

            val entry = matchedCorefEntry ?: getOrCreateEntry(
                realValue = raw.text,
                category = resolvedCategory,
                source = raw.source,
                sessionId = session.id,
                dict = mutableDict,
                counters = categoryCounters,
                shiftedValue = shiftedDateStr
            )

            if (resolvedCategory == EntityCategory.COGNOME) surnameToTag[lower] = entry
            if (resolvedCategory == EntityCategory.NOME) firstNameToTag[lower] = entry

            occurrenceDeltas[entry.id] = (occurrenceDeltas[entry.id] ?: 0) + 1
            finalSpans += DetectedSpan(
                id = UUID.randomUUID().toString(),
                start = raw.start,
                end = raw.end,
                originalText = raw.text,
                category = resolvedCategory,
                tag = entry.tag,
                source = raw.source,
                shiftedText = shiftedDateStr
            )
        }

        // Second pass coreference: catch standalone mentions of discovered first names or surnames
        // (e.g. "Mario" after "Mario Rossi" -> [NOME_1])
        val coveredIntervals = finalSpans.map { it.start until it.end }.toMutableList()
        fun isUncovered(s: Int, e: Int): Boolean = coveredIntervals.none { r -> s <= r.last && e > r.first }

        val corefEntries = (firstNameToTag.values + surnameToTag.values).distinctBy { it.id }
        for (entry in corefEntries) {
            if (entry.category !in allowedCategories) continue
            if (entry.realValue.lowercase(Locale.ROOT) in whitelistTerms || entry.realValue.lowercase(Locale.ROOT) in restoredTerms) continue
            findExactOccurrences(inputText, entry.realValue, ignoreCase = false).forEach { (s, e) ->
                if (isUncovered(s, e)) {
                    coveredIntervals += s until e
                    occurrenceDeltas[entry.id] = (occurrenceDeltas[entry.id] ?: 0) + 1
                    finalSpans += DetectedSpan(
                        id = UUID.randomUUID().toString(),
                        start = s,
                        end = e,
                        originalText = inputText.substring(s, e),
                        category = entry.category,
                        tag = entry.tag,
                        source = DetectionSource.SLM_NER
                    )
                }
            }
        }

        // Rebuild anonymized text
        val sortedSpans = finalSpans.sortedBy { it.start }
        val builder = StringBuilder()
        var cursor = 0
        for (span in sortedSpans) {
            if (span.start < cursor) continue
            builder.append(inputText, cursor, span.start)
            val replacement = span.shiftedText ?: span.tag
            builder.append(replacement)
            cursor = span.end
        }
        builder.append(inputText, cursor, inputText.length)

        // Update dictionary occurrence counts
        val updatedDict = mutableDict.map { entry ->
            val delta = occurrenceDeltas[entry.id] ?: 0
            if (delta > 0) {
                val baseCount = if (session.dictionary.any { it.id == entry.id }) entry.occurrenceCount else 0
                entry.copy(occurrenceCount = maxOf(baseCount, delta))
            } else entry
        }

        val scoreResult = computePrivacyScore(
            originalText = inputText,
            maskedSpans = sortedSpans,
            allLevel1Candidates = level1,
            allNerCandidates = nerCandidates,
            allowedCategories = allowedCategories,
            dateShiftingEnabled = dateShiftingEnabled
        )

        return AnonymizationResult(
            anonymizedText = builder.toString(),
            spans = sortedSpans,
            updatedDictionary = updatedDict,
            privacyScore = scoreResult,
            usedSlm = usedSlm
        )
    }

    fun computePrivacyScore(
        originalText: String,
        maskedSpans: List<DetectedSpan>,
        allLevel1Candidates: List<RawCandidate>,
        allNerCandidates: List<RawCandidate>,
        allowedCategories: Set<EntityCategory>,
        dateShiftingEnabled: Boolean
    ): PrivacyScoreResult {
        if (originalText.isBlank()) {
            return PrivacyScoreResult(100, PrivacyScoreLevel.ELEVATO, emptyList())
        }
        val warnings = mutableListOf<PrivacyWarning>()
        var penalty = 0

        val maskedRanges = maskedSpans.map { it.start until it.end }
        fun isMasked(c: RawCandidate): Boolean = maskedRanges.any { r -> c.start < r.last + 1 && c.end > r.first }

        val unmaskedTech = allLevel1Candidates.filter {
            it.category.isTechnicalOrFinancial && !isMasked(it)
        }
        if (unmaskedTech.isNotEmpty()) {
            penalty += minOf(45, unmaskedTech.size * 15)
            warnings += PrivacyWarning(R.string.warning_unmasked_tech, unmaskedTech.size)
        }

        val unmaskedPersons = allNerCandidates.filter {
            it.category in setOf(EntityCategory.PERSONA, EntityCategory.NOME, EntityCategory.COGNOME) && !isMasked(it)
        }
        if (unmaskedPersons.isNotEmpty()) {
            penalty += minOf(30, unmaskedPersons.size * 12)
            warnings += PrivacyWarning(R.string.warning_unmasked_persons, unmaskedPersons.size)
        }

        val unmaskedAddresses = allNerCandidates.filter { it.category == EntityCategory.INDIRIZZO && !isMasked(it) }
        if (unmaskedAddresses.isNotEmpty()) {
            penalty += 15
            warnings += PrivacyWarning(R.string.warning_unmasked_address)
        }

        val unmaskedDates = allLevel1Candidates.filter { it.category == EntityCategory.DATA && !isMasked(it) }
        val unmaskedAmounts = allLevel1Candidates.filter { it.category == EntityCategory.IMPORTO && !isMasked(it) }
        val unmaskedOrgs = allNerCandidates.filter { it.category == EntityCategory.AZIENDA && !isMasked(it) }
        val unmaskedRoles = allNerCandidates.filter { it.category == EntityCategory.RUOLO && !isMasked(it) }

        // Quasi-identifier risk checks
        if ((unmaskedOrgs.isNotEmpty() || maskedSpans.any { it.category == EntityCategory.AZIENDA }) && unmaskedRoles.isNotEmpty()) {
            penalty += 12
            warnings += PrivacyWarning(R.string.warning_quasi_org_role)
        }
        if (unmaskedDates.isNotEmpty() && (unmaskedAmounts.isNotEmpty() || unmaskedRoles.isNotEmpty())) {
            penalty += 12
            warnings += PrivacyWarning(R.string.warning_quasi_date_amount)
        } else if (unmaskedDates.isNotEmpty() && EntityCategory.DATA !in allowedCategories && !dateShiftingEnabled) {
            penalty += 8
            warnings += PrivacyWarning(R.string.warning_unmasked_dates)
        }
        if (unmaskedAmounts.isNotEmpty()) {
            penalty += 6
            warnings += PrivacyWarning(R.string.warning_unmasked_amounts)
        }

        val finalScore = (100 - penalty).coerceIn(0, 100)
        val level = when {
            finalScore >= 80 -> PrivacyScoreLevel.ELEVATO
            finalScore >= 50 -> PrivacyScoreLevel.MODERATO
            else -> PrivacyScoreLevel.BASSO
        }
        return PrivacyScoreResult(finalScore, level, warnings)
    }

    fun rehydrate(
        llmResponseText: String,
        candidateSessions: List<SessionRecord>,
        preferredSession: SessionRecord? = null
    ): RehydrationResult {
        if (llmResponseText.isBlank()) {
            return RehydrationResult("", emptyList(), preferredSession?.id, preferredSession?.shortCode, 0, 0)
        }

        val selectedSession = detectMatchingSession(llmResponseText, candidateSessions, preferredSession)
        val dict = selectedSession?.dictionary.orEmpty()

        // Strip optional #CTX:XXXX footer from display output if desired, or keep clean
        val tagLookup = mutableMapOf<String, DictionaryEntry>()
        val shiftedDateLookup = mutableMapOf<String, DictionaryEntry>()
        dict.forEach { entry ->
            tagLookup[entry.normalizedTag.uppercase(Locale.ROOT)] = entry
            if (!entry.shiftedDateValue.isNullOrBlank()) {
                shiftedDateLookup[entry.shiftedDateValue] = entry
            }
        }

        // Tolerant tag regex: matches [TAG_1], [[TAG_1]], **TAG_1**, {TAG_1}, <TAG_1>, or bare TAG_1,
        // including merged [NOME_1 COGNOME_1]
        val categoriesPattern = EntityCategory.entries.joinToString("|") { it.tagPrefix }
        val tolerantTagRegex = Regex(
            """(?:\[\[|\[|\*\*|\{|<)?\b((?:$categoriesPattern)_\d+(?:\s+(?:$categoriesPattern)_\d+)?)\b(?:\]\]|\]|\*\*|\}|>)?""",
            RegexOption.IGNORE_CASE
        )

        val matches = mutableListOf<Triple<IntRange, String, DictionaryEntry?>>()

        tolerantTagRegex.findAll(llmResponseText).forEach { m ->
            val rawInner = m.groupValues[1].trim().uppercase(Locale.ROOT)
            val subTags = rawInner.split(Regex("\\s+"))
            if (subTags.size == 2) {
                val e1 = tagLookup[subTags[0]]
                val e2 = tagLookup[subTags[1]]
                if (e1 != null && e2 != null) {
                    val combined = e1.copy(realValue = "${e1.realValue} ${e2.realValue}")
                    matches += Triple(m.range, rawInner, combined)
                } else {
                    matches += Triple(m.range, rawInner, null)
                }
            } else {
                matches += Triple(m.range, rawInner, tagLookup[rawInner])
            }
        }

        // Also match shifted dates back to original dates
        shiftedDateLookup.forEach { (shiftedStr, entry) ->
            var idx = llmResponseText.indexOf(shiftedStr)
            while (idx >= 0) {
                val range = idx until (idx + shiftedStr.length)
                if (matches.none { it.first.first <= range.last && it.first.last >= range.first }) {
                    matches += Triple(range, entry.normalizedTag, entry)
                }
                idx = llmResponseText.indexOf(shiftedStr, idx + shiftedStr.length)
            }
        }

        val sortedMatches = matches.sortedBy { it.first.first }
        val segments = mutableListOf<RehydrationSegment>()
        val outputBuilder = StringBuilder()
        var cursor = 0
        var restoredCount = 0
        var unmappedCount = 0

        for ((range, normalized, entry) in sortedMatches) {
            if (range.first < cursor) continue
            if (range.first > cursor) {
                val plain = llmResponseText.substring(cursor, range.first)
                segments += RehydrationSegment(plain, RehydrationSegment.SegmentStatus.PLAIN)
                outputBuilder.append(plain)
            }
            if (entry != null) {
                val restoredValue = entry.shiftedDateOriginal ?: entry.realValue
                segments += RehydrationSegment(
                    text = restoredValue,
                    status = RehydrationSegment.SegmentStatus.RESTORED,
                    tag = normalized,
                    category = entry.category
                )
                outputBuilder.append(restoredValue)
                restoredCount++
            } else {
                val rawTag = llmResponseText.substring(range.first, range.last + 1)
                segments += RehydrationSegment(
                    text = rawTag,
                    status = RehydrationSegment.SegmentStatus.UNMAPPED_TAG,
                    tag = normalized
                )
                outputBuilder.append(rawTag)
                unmappedCount++
            }
            cursor = range.last + 1
        }
        if (cursor < llmResponseText.length) {
            val tail = llmResponseText.substring(cursor)
            segments += RehydrationSegment(tail, RehydrationSegment.SegmentStatus.PLAIN)
            outputBuilder.append(tail)
        }

        return RehydrationResult(
            restoredText = outputBuilder.toString(),
            segments = segments,
            matchedSessionId = selectedSession?.id,
            matchedSessionShortCode = selectedSession?.shortCode,
            restoredCount = restoredCount,
            unmappedCount = unmappedCount
        )
    }

    fun detectMatchingSession(
        text: String,
        sessions: List<SessionRecord>,
        preferredSession: SessionRecord?
    ): SessionRecord? {
        if (sessions.isEmpty()) return preferredSession
        val ctxMatch = Regex("""#CTX:([A-Z0-9]{4})""", RegexOption.IGNORE_CASE).find(text)
        if (ctxMatch != null) {
            val code = "#CTX:${ctxMatch.groupValues[1].uppercase(Locale.ROOT)}"
            sessions.firstOrNull { it.shortCode.equals(code, ignoreCase = true) }?.let { return it }
        }
        val upperText = text.uppercase(Locale.ROOT)
        var bestSession: SessionRecord? = null
        var bestScore = 0
        for (s in sessions) {
            var hits = 0
            for (entry in s.dictionary) {
                if (upperText.contains(entry.normalizedTag.uppercase(Locale.ROOT))) hits++
                if (!entry.shiftedDateValue.isNullOrBlank() && text.contains(entry.shiftedDateValue)) hits++
            }
            if (hits > bestScore) {
                bestScore = hits
                bestSession = s
            }
        }
        return bestSession ?: preferredSession
    }

    private fun getOrCreateEntry(
        realValue: String,
        category: EntityCategory,
        source: DetectionSource,
        sessionId: String,
        dict: MutableList<DictionaryEntry>,
        counters: MutableMap<EntityCategory, Int>,
        shiftedValue: String?
    ): DictionaryEntry {
        val normalizedReal = realValue.trim()
        val existing = dict.firstOrNull {
            it.category == category && it.realValue.equals(normalizedReal, ignoreCase = category in setOf(EntityCategory.NOME, EntityCategory.COGNOME, EntityCategory.PERSONA, EntityCategory.CUSTOM))
        }
        if (existing != null) return existing

        val nextNum = (counters[category] ?: 0) + 1
        counters[category] = nextNum
        val normalizedTag = "${category.tagPrefix}_$nextNum"
        val tag = "[$normalizedTag]"
        val entry = DictionaryEntry(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            tag = tag,
            normalizedTag = normalizedTag,
            realValue = normalizedReal,
            category = category,
            occurrenceCount = 0,
            source = source,
            shiftedDateOriginal = if (shiftedValue != null) normalizedReal else null,
            shiftedDateValue = shiftedValue
        )
        dict += entry
        return entry
    }

    private fun resolveOverlaps(candidates: List<RawCandidate>): List<RawCandidate> {
        val sorted = candidates.sortedWith(
            compareByDescending<RawCandidate> { it.source.priority }
                .thenByDescending { it.end - it.start }
                .thenBy { it.start }
        )
        val accepted = mutableListOf<RawCandidate>()
        for (cand in sorted) {
            val overlaps = accepted.any { existing ->
                cand.start < existing.end && cand.end > existing.start
            }
            if (!overlaps && cand.start < cand.end) {
                accepted += cand
            }
        }
        return accepted.sortedBy { it.start }
    }

    private fun findExactOccurrences(text: String, term: String, ignoreCase: Boolean): List<Pair<Int, Int>> {
        val results = mutableListOf<Pair<Int, Int>>()
        var index = text.indexOf(term, ignoreCase = ignoreCase)
        while (index >= 0) {
            val end = index + term.length
            val beforeOk = index == 0 || !text[index - 1].isLetterOrDigit()
            val afterOk = end == text.length || !text[end].isLetterOrDigit()
            if (beforeOk && afterOk) {
                results += index to end
            }
            index = text.indexOf(term, startIndex = index + term.length, ignoreCase = ignoreCase)
        }
        return results
    }
}
