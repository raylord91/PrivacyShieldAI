package it.privacyshield.engine

import it.privacyshield.domain.model.DetectionSource
import it.privacyshield.domain.model.EntityCategory
import java.math.BigInteger
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class RawCandidate(
    val start: Int,
    val end: Int,
    val text: String,
    val category: EntityCategory,
    val source: DetectionSource,
    val parsedDate: LocalDate? = null,
    val dateFormatterPattern: String? = null
)

object DeterministicValidators {

    private val CF_REGEX = Regex("""\b[A-Za-z]{6}[0-9LMNPQRSTUVlmnpqrstuv]{2}[ABCDEHLMPRSTabcdehlmprst][0-9LMNPQRSTUVlmnpqrstuv]{2}[A-Za-z][0-9LMNPQRSTUVlmnpqrstuv]{3}[A-Za-z]\b""")
    private val PIVA_REGEX = Regex("""\b(?:IT\s*)?\d{11}\b""", RegexOption.IGNORE_CASE)
    private val IBAN_REGEX = Regex("""\b[A-Z]{2}\d{2}(?:\s?[A-Z0-9]){11,30}\b""")
    private val EMAIL_REGEX = Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""")
    private val PHONE_REGEX = Regex("""(?<!\w)(?:(?:\+|00)\d{1,3}[\s.\-]?)?(?:\(?\d{2,4}\)?[\s.\-]?)?\d{3,4}[\s.\-]?\d{3,4}(?:[\s.\-]?\d{2,4})?\b""")
    private val IPV4_REGEX = Regex("""\b(?:25[0-5]|2[0-4]\d|1?\d\d?)(?:\.(?:25[0-5]|2[0-4]\d|1?\d\d?)){3}\b""")
    private val JWT_REGEX = Regex("""\beyJ[A-Za-z0-9_\-]{8,}\.[A-Za-z0-9_\-]{8,}\.[A-Za-z0-9_\-]{6,}\b""")
    private val BEARER_REGEX = Regex("""\bBearer\s+[A-Za-z0-9\-._~+/]+=*""", RegexOption.IGNORE_CASE)
    private val KNOWN_KEY_REGEX = Regex("""\b(?:sk-[A-Za-z0-9_\-]{16,}|AIza[0-9A-Za-z_\-]{30,}|ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|AKIA[0-9A-Z]{16}|xox[baprs]-[0-9A-Za-z\-]{10,})\b""")
    private val KV_SECRET_REGEX = Regex("""\b(?:api[_\-]?key|access[_\-]?token|secret[_\-]?key|auth[_\-]?token|password)\s*[:=]\s*['"]?[A-Za-z0-9\-._~+/=]{8,}['"]?""", RegexOption.IGNORE_CASE)

    private val NUMERIC_DATE_DMY_SLASH = Regex("""\b(0?[1-9]|[12]\d|3[01])/(0?[1-9]|1[0-2])/(\d{4})\b""")
    private val NUMERIC_DATE_DMY_DASH = Regex("""\b(0?[1-9]|[12]\d|3[01])-(0?[1-9]|1[0-2])-(\d{4})\b""")
    private val NUMERIC_DATE_YMD_DASH = Regex("""\b(\d{4})-(0?[1-9]|1[0-2])-(0?[1-9]|[12]\d|3[01])\b""")
    private val TEXTUAL_IT_DATE = Regex(
        """\b(0?[1-9]|[12]\d|3[01])°?\s+(gennaio|febbraio|marzo|aprile|maggio|giugno|luglio|agosto|settembre|ottobre|novembre|dicembre|gen|feb|mar|apr|mag|giu|lug|ago|set|ott|nov|dic)\s+(\d{4})\b""",
        RegexOption.IGNORE_CASE
    )

    private val MONEY_REGEX = Regex(
        """(?:€|\$|£|EUR|USD|GBP)\s?\d{1,3}(?:[.,]\d{3})*(?:[.,]\d{1,2})?|\b\d{1,3}(?:[.,]\d{3})*(?:[.,]\d{1,2})?\s?(?:€|EUR|euro|USD|\$|GBP)\b""",
        RegexOption.IGNORE_CASE
    )

    private val IT_MONTHS = mapOf(
        "gennaio" to 1, "gen" to 1,
        "febbraio" to 2, "feb" to 2,
        "marzo" to 3, "mar" to 3,
        "aprile" to 4, "apr" to 4,
        "maggio" to 5, "mag" to 5,
        "giugno" to 6, "giu" to 6,
        "luglio" to 7, "lug" to 7,
        "agosto" to 8, "ago" to 8,
        "settembre" to 9, "set" to 9,
        "ottobre" to 10, "ott" to 10,
        "novembre" to 11, "nov" to 11,
        "dicembre" to 12, "dic" to 12
    )

    private val CF_ODD_MAP = mapOf(
        '0' to 1, '1' to 0, '2' to 5, '3' to 7, '4' to 9, '5' to 13, '6' to 15, '7' to 17, '8' to 19, '9' to 21,
        'A' to 1, 'B' to 0, 'C' to 5, 'D' to 7, 'E' to 9, 'F' to 13, 'G' to 15, 'H' to 17, 'I' to 19, 'J' to 21,
        'K' to 2, 'L' to 4, 'M' to 18, 'N' to 20, 'O' to 11, 'P' to 3, 'Q' to 6, 'R' to 8, 'S' to 12, 'T' to 14,
        'U' to 16, 'V' to 10, 'W' to 22, 'X' to 25, 'Y' to 24, 'Z' to 23
    )

    private val CF_EVEN_MAP = mapOf(
        '0' to 0, '1' to 1, '2' to 2, '3' to 3, '4' to 4, '5' to 5, '6' to 6, '7' to 7, '8' to 8, '9' to 9,
        'A' to 0, 'B' to 1, 'C' to 2, 'D' to 3, 'E' to 4, 'F' to 5, 'G' to 6, 'H' to 7, 'I' to 8, 'J' to 9,
        'K' to 10, 'L' to 11, 'M' to 12, 'N' to 13, 'O' to 14, 'P' to 15, 'Q' to 16, 'R' to 17, 'S' to 18, 'T' to 19,
        'U' to 20, 'V' to 21, 'W' to 22, 'X' to 23, 'Y' to 24, 'Z' to 25
    )

    fun detectAll(text: String): List<RawCandidate> {
        val candidates = mutableListOf<RawCandidate>()

        CF_REGEX.findAll(text).forEach { m ->
            if (isValidCodiceFiscale(m.value)) {
                candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.CODICE_FISCALE, DetectionSource.DETERMINISTIC)
            }
        }

        IBAN_REGEX.findAll(text).forEach { m ->
            if (isValidIban(m.value)) {
                candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.IBAN, DetectionSource.DETERMINISTIC)
            }
        }

        PIVA_REGEX.findAll(text).forEach { m ->
            if (isValidPartitaIva(m.value)) {
                candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.PARTITA_IVA, DetectionSource.DETERMINISTIC)
            }
        }

        EMAIL_REGEX.findAll(text).forEach { m ->
            candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.EMAIL, DetectionSource.DETERMINISTIC)
        }

        IPV4_REGEX.findAll(text).forEach { m ->
            candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.IPV4, DetectionSource.DETERMINISTIC)
        }

        listOf(JWT_REGEX, BEARER_REGEX, KNOWN_KEY_REGEX, KV_SECRET_REGEX).forEach { regex ->
            regex.findAll(text).forEach { m ->
                candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.API_KEY_TOKEN, DetectionSource.DETERMINISTIC)
            }
        }

        PHONE_REGEX.findAll(text).forEach { m ->
            if (isValidPhoneNumber(m.value)) {
                candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.TELEFONO, DetectionSource.DETERMINISTIC)
            }
        }

        NUMERIC_DATE_DMY_SLASH.findAll(text).forEach { m ->
            parseDateSafe(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())?.let { ld ->
                candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.DATA, DetectionSource.DETERMINISTIC, ld, "dd/MM/yyyy")
            }
        }

        NUMERIC_DATE_DMY_DASH.findAll(text).forEach { m ->
            parseDateSafe(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())?.let { ld ->
                candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.DATA, DetectionSource.DETERMINISTIC, ld, "dd-MM-yyyy")
            }
        }

        NUMERIC_DATE_YMD_DASH.findAll(text).forEach { m ->
            parseDateSafe(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { ld ->
                candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.DATA, DetectionSource.DETERMINISTIC, ld, "yyyy-MM-dd")
            }
        }

        TEXTUAL_IT_DATE.findAll(text).forEach { m ->
            val day = m.groupValues[1].toIntOrNull()
            val month = IT_MONTHS[m.groupValues[2].lowercase(Locale.ITALIAN)]
            val year = m.groupValues[3].toIntOrNull()
            if (day != null && month != null && year != null) {
                parseDateSafe(year, month, day)?.let { ld ->
                    candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.DATA, DetectionSource.DETERMINISTIC, ld, "d MMMM yyyy")
                }
            }
        }

        MONEY_REGEX.findAll(text).forEach { m ->
            candidates += RawCandidate(m.range.first, m.range.last + 1, m.value, EntityCategory.IMPORTO, DetectionSource.DETERMINISTIC)
        }

        return candidates
    }

    fun isValidCodiceFiscale(raw: String): Boolean {
        val cf = raw.trim().uppercase(Locale.ROOT)
        if (cf.length != 16) return false
        var sum = 0
        for (i in 0 until 15) {
            val ch = cf[i]
            val value = if ((i + 1) % 2 == 1) CF_ODD_MAP[ch] else CF_EVEN_MAP[ch]
            if (value == null) return false
            sum += value
        }
        val expectedCheck = ('A'.code + (sum % 26)).toChar()
        return cf[15] == expectedCheck
    }

    fun isValidPartitaIva(raw: String): Boolean {
        val digits = raw.uppercase(Locale.ROOT).removePrefix("IT").trim()
        if (digits.length != 11 || !digits.all { it.isDigit() }) return false
        if (digits == "00000000000") return false
        var x = 0
        var y = 0
        for (i in 0 until 10) {
            val d = digits[i] - '0'
            if (i % 2 == 0) {
                x += d
            } else {
                val doubled = d * 2
                y += if (doubled > 9) doubled - 9 else doubled
            }
        }
        val check = (10 - ((x + y) % 10)) % 10
        return check == (digits[10] - '0')
    }

    fun isValidIban(raw: String): Boolean {
        val compact = raw.replace(" ", "").uppercase(Locale.ROOT)
        if (compact.length !in 15..34) return false
        if (!compact[0].isLetter() || !compact[1].isLetter() || !compact[2].isDigit() || !compact[3].isDigit()) return false
        val rearranged = compact.substring(4) + compact.substring(0, 4)
        val numericString = buildString {
            for (ch in rearranged) {
                if (ch.isDigit()) append(ch)
                else if (ch in 'A'..'Z') append(ch - 'A' + 10)
                else return false
            }
        }
        return BigInteger(numericString).mod(BigInteger.valueOf(97L)) == BigInteger.ONE
    }

    private fun isValidPhoneNumber(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.contains("/") || trimmed.contains("€") || trimmed.contains("$")) return false
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length !in 8..15) return false
        // Reject plain 11-digit Partita IVA without separators
        if (digits.length == 11 && !trimmed.startsWith("+") && !trimmed.startsWith("00") && trimmed.none { it == ' ' || it == '-' || it == '.' }) {
            if (isValidPartitaIva(digits)) return false
        }
        val hasIntlPrefix = trimmed.startsWith("+") || trimmed.startsWith("00")
        val isItalianMobile = digits.startsWith("3") && digits.length in 9..10
        val isItalianLandline = digits.startsWith("0") && digits.length in 8..11 && (trimmed.contains(" ") || trimmed.contains("-") || trimmed.contains("."))
        return hasIntlPrefix || isItalianMobile || isItalianLandline
    }

    private fun parseDateSafe(year: Int, month: Int, day: Int): LocalDate? {
        if (year !in 1900..2100) return null
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    fun formatShiftedDate(date: LocalDate, shiftDays: Int, pattern: String?): String {
        val shifted = date.plusDays(shiftDays.toLong())
        val formatter = when (pattern) {
            "d MMMM yyyy" -> DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN)
            "dd-MM-yyyy" -> DateTimeFormatter.ofPattern("dd-MM-yyyy")
            "yyyy-MM-dd" -> DateTimeFormatter.ofPattern("yyyy-MM-dd")
            else -> DateTimeFormatter.ofPattern("dd/MM/yyyy")
        }
        return shifted.format(formatter)
    }
}
