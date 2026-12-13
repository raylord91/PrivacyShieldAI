package it.privacyshield.engine

import it.privacyshield.domain.model.DetectionSource
import it.privacyshield.domain.model.EntityCategory
import java.util.Locale

object ItalianNerEngine {

    private val ITALIAN_FIRST_NAMES = setOf(
        "mario", "luigi", "giuseppe", "marco", "andrea", "matteo", "luca", "giovanni",
        "francesco", "alessandro", "lorenzo", "davide", "paolo", "stefano", "roberto",
        "carlo", "antonio", "vincenzo", "pietro", "michele", "maria", "anna", "giulia",
        "chiara", "sara", "laura", "francesca", "elena", "silvia", "alessia", "federica",
        "valentina", "martina", "paola", "lucia", "rosa", "claudia", "beatrice", "sofia",
        "giorgio", "filippo", "gabriele", "simone", "emanuele", "riccardo", "tommaso",
        "edoardo", "alberto", "fabio", "massimo", "claudio", "maurizio", "enrico",
        "daniele", "nicola", "salvatore", "domenico", "sergio", "franco", "bruno",
        "gianni", "cesare", "umberto", "ettore", "dario", "federico", "giacomo",
        "samuele", "cristian", "alessio", "vittoria", "camilla", "elisa", "marta",
        "giorgia", "alice", "greta", "noemi", "rebecca", "arianna", "nicole", "miriam",
        "leonardo", "mattia", "nicolo", "diego", "emanuela", "barbara", "patrizia",
        "monica", "simona", "veronica", "roberta", "cristina", "cinzia", "manuela",
        "daniela", "sabrina", "teresa", "giuseppina", "antonella", "tiziana", "irene",
        "michela", "carolina", "letizia", "debora", "valeria", "ilaria", "serena",
        "eleonora", "giada", "gaia", "emma", "aurora", "ginevra", "bianca", "viola",
        "pietro", "enzo", "raffaele", "pasquale", "gennaro", "ciro", "gaetano", "aldo",
        "angelo", "ernesto", "guido", "ivano", "lorenza", "margherita", "nadia",
        "ornella", "renato", "ruggero", "sandro", "silvio", "tomaso", "ugo", "walter"
    )

    private val NON_NAME_STOPWORDS = setOf(
        "il", "lo", "la", "i", "gli", "le", "un", "uno", "una", "di", "a", "da", "in",
        "con", "su", "per", "tra", "fra", "del", "dello", "della", "dei", "degli",
        "delle", "al", "allo", "alla", "ai", "agli", "alle", "dal", "dallo", "dalla",
        "nel", "nello", "nella", "sul", "sulla", "questo", "questa", "quello", "quella",
        "gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto",
        "settembre", "ottobre", "novembre", "dicembre", "lunedì", "martedì", "mercoledì",
        "giovedì", "venerdì", "sabato", "domenica", "milano", "roma", "torino", "napoli",
        "firenze", "bologna", "venezia", "genova", "palermo", "bari", "italia", "europa",
        "contratto", "documento", "allegato", "oggetto", "spettabile", "gentile", "egregio",
        "articolo", "decreto", "legge", "regolamento", "privacy", "gdpr", "tribunale",
        "fattura", "preventivo", "relazione", "verbale", "comunicazione", "protocollo"
    )

    private val HONORIFIC_FULL_NAME_REGEX = Regex(
        """\b(?:[Ss]ig\.ra|[Ss]ig\.|[Ss]ignor[ae]?|[Dd]ott\.ssa|[Dd]ott\.|[Dd]r\.|[Aa]vv\.|[Ii]ng\.|[Aa]rch\.|[Pp]rof\.ssa|[Pp]rof\.|[Gg]eom\.|[Rr]ag\.|[Nn]otaio|[Oo]n\.|[Ss]en\.)\s+([A-ZÀ-Ü][a-zà-ü']+(?:\s+[A-ZÀ-Ü][a-zà-ü']+)?)"""
    )

    private val TWO_CAP_WORDS_REGEX = Regex(
        """\b([A-ZÀ-Ü][a-zà-ü']{2,})\s+([A-ZÀ-Ü][a-zà-ü']{2,})(?:\s+([A-ZÀ-Ü][a-zà-ü']{2,}))?\b"""
    )

    private val COMPANY_SUFFIX_REGEX = Regex(
        """\b([A-ZÀ-Ü0-9][A-Za-zÀ-ü0-9&'.,\- ]{1,48}?\s+(?:S\.?r\.?l\.?s?\.?|S\.?p\.?A\.?|S\.?a\.?s\.?|S\.?n\.?c\.?|S\.?c\.?a\.?r\.?l\.?|Ltd|GmbH|Inc\.?|Corp\.?))(?=\s|[,.;:!?)]|$)"""
    )

    private val PUBLIC_ENTITY_REGEX = Regex(
        """\b((?:Comune\s+di|Provincia\s+di|Regione|Ministero\s+(?:dell[ae']?\s+)?|Tribunale\s+di|Procura\s+di|Studio\s+Legale|Studio\s+Commerciale|Fondazione|Associazione|Cooperativa|Consorzio|Università\s+(?:degli\s+Studi\s+di\s+|di\s+)?|Banca|Gruppo|Istituto|ASL|AUSL|Azienda\s+Sanitaria)\s+[A-ZÀ-Ü][A-Za-zÀ-ü'0-9.\- ]{2,40}?)(?=\s*(?:[,.;:!?)\n]|e\s|con\s|per\s|in\s|nel\s|$))"""
    )

    private val ADDRESS_REGEX = Regex(
        """\b((?:Via|Viale|Piazza|Piazzale|Corso|Largo|Vicolo|Strada|Contrada|Località|Frazione|Lungotevere|Lungomare)\s+[A-ZÀ-Ü0-9][A-Za-zÀ-ü0-9.'\- ]{2,42}?(?:,?\s*(?:n\.?|num\.?)?\s*\d{1,4}(?:\s?[/\-]?\s?[A-Za-z])?)?(?:\s*[-,]\s*\d{5}\s+[A-ZÀ-Ü][A-Za-zÀ-ü' ]{2,25}(?:\s*\([A-Z]{2}\))?)?)(?=\s*(?:[,.;:!?)\n]|$))"""
    )

    private val ROLE_REGEX = Regex(
        """\b(Amministratore\s+Delegato|Amministratore\s+Unico|Legale\s+Rappresentante|Data\s+Protection\s+Officer|Responsabile\s+(?:del\s+Trattamento|Commerciale|Amministrativo|HR|Risorse\s+Umane|IT|Sicurezza|Qualità|Acquisti|Vendite)|Direttore\s+(?:Generale|Commerciale|Finanziario|Tecnico|Sanitario|Risorse\s+Umane)|Rappresentante\s+Sindacale|Sindaco|Assessore|Consigliere\s+(?:Comunale|Regionale|Delegato)|Presidente\s+(?:del\s+CdA|del\s+Consiglio)?|Vicepresidente|Primario|Dirigente\s+(?:Medico|Scolastico|Pubblico)?|Project\s+Manager|CEO|CFO|CTO|COO|DPO)\b""",
        RegexOption.IGNORE_CASE
    )

    fun detectAll(text: String): List<RawCandidate> {
        val candidates = mutableListOf<RawCandidate>()

        COMPANY_SUFFIX_REGEX.findAll(text).forEach { m ->
            val value = m.groupValues[1].trim()
            if (value.length >= 4) {
                val start = m.range.first + m.value.indexOf(value)
                candidates += RawCandidate(start, start + value.length, value, EntityCategory.AZIENDA, DetectionSource.SLM_NER)
            }
        }

        PUBLIC_ENTITY_REGEX.findAll(text).forEach { m ->
            val value = m.groupValues[1].trim()
            if (value.length >= 6) {
                val start = m.range.first
                candidates += RawCandidate(start, start + value.length, value, EntityCategory.AZIENDA, DetectionSource.SLM_NER)
            }
        }

        ADDRESS_REGEX.findAll(text).forEach { m ->
            val value = m.groupValues[1].trim()
            if (value.length >= 7) {
                val start = m.range.first
                candidates += RawCandidate(start, start + value.length, value, EntityCategory.INDIRIZZO, DetectionSource.SLM_NER)
            }
        }

        ROLE_REGEX.findAll(text).forEach { m ->
            candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.RUOLO, DetectionSource.SLM_NER)
        }

        // Honorific-anchored names (e.g., "sig. Rossi", "Dott. Mario Rossi", "Avv. Bianchi")
        HONORIFIC_FULL_NAME_REGEX.findAll(text).forEach { m ->
            val nameGroup = m.groups[1] ?: return@forEach
            val fullName = nameGroup.value.trim()
            val words = fullName.split(Regex("\\s+"))
            val category = if (words.size >= 2) {
                EntityCategory.PERSONA
            } else if (ITALIAN_FIRST_NAMES.contains(words[0].lowercase(Locale.ITALIAN))) {
                EntityCategory.NOME
            } else {
                EntityCategory.COGNOME
            }
            if (!NON_NAME_STOPWORDS.contains(words[0].lowercase(Locale.ITALIAN))) {
                candidates += RawCandidate(
                    start = nameGroup.range.first,
                    end = nameGroup.range.last + 1,
                    text = fullName,
                    category = category,
                    source = DetectionSource.SLM_NER
                )
            }
        }

        // Two or three capitalized words matching known Italian first names or surname patterns
        TWO_CAP_WORDS_REGEX.findAll(text).forEach { m ->
            val first = m.groupValues[1]
            val second = m.groupValues[2]
            val third = m.groupValues.getOrNull(3).orEmpty()
            val firstLower = first.lowercase(Locale.ITALIAN)
            val secondLower = second.lowercase(Locale.ITALIAN)
            val thirdLower = third.lowercase(Locale.ITALIAN)

            if (firstLower in setOf("via", "viale", "piazza", "corso", "comune", "provincia", "regione", "studio")) {
                return@forEach
            }
            if (secondLower in setOf("srl", "spa", "sas", "snc", "ltd", "gmbh")) {
                return@forEach
            }

            // If 3 words like "Contatta Mario Rossi", drop leading verb/greeting and keep "Mario Rossi"
            if (third.isNotEmpty() && !ITALIAN_FIRST_NAMES.contains(firstLower) && ITALIAN_FIRST_NAMES.contains(secondLower) && !NON_NAME_STOPWORDS.contains(thirdLower)) {
                val startPos = m.groups[2]!!.range.first
                val endPos = m.groups[3]!!.range.last + 1
                candidates += RawCandidate(
                    start = startPos,
                    end = endPos,
                    text = text.substring(startPos, endPos),
                    category = EntityCategory.PERSONA,
                    source = DetectionSource.SLM_NER
                )
                return@forEach
            }

            if (NON_NAME_STOPWORDS.contains(firstLower) || NON_NAME_STOPWORDS.contains(secondLower)) {
                return@forEach
            }

            val isLikelyItalianPerson = ITALIAN_FIRST_NAMES.contains(firstLower) ||
                (!ITALIAN_FIRST_NAMES.contains(secondLower) && looksLikeItalianSurname(secondLower))

            if (isLikelyItalianPerson) {
                val endPos = if (third.isNotEmpty() && !NON_NAME_STOPWORDS.contains(thirdLower) && looksLikeItalianSurname(thirdLower)) {
                    m.groups[3]!!.range.last + 1
                } else {
                    m.groups[2]!!.range.last + 1
                }
                val spanText = text.substring(m.range.first, endPos)
                candidates += RawCandidate(
                    start = m.range.first,
                    end = endPos,
                    text = spanText,
                    category = EntityCategory.PERSONA,
                    source = DetectionSource.SLM_NER
                )
            }
        }

        return candidates
    }

    private fun looksLikeItalianSurname(wordLower: String): Boolean {
        if (wordLower.length < 4) return false
        val suffixes = listOf("ini", "etti", "oni", "ucci", "elli", "ato", "esi", "ese", "esco", "otti", "assi", "ossi", "ardi", "aldi", "elli", "eri", "ori", "ani", "oli")
        return suffixes.any { wordLower.endsWith(it) }
    }
}
