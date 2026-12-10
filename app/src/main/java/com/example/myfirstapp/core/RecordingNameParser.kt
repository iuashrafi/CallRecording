package com.example.myfirstapp.core

import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Pulls a contact/number and a recording time out of a call-recording filename.
 *
 * Phone makers name their files differently, so several patterns are tried in turn, e.g.
 * - Samsung (One UI 4+):  `Call recording John Doe_250101_101500.m4a`
 * - Samsung (older):      `John Doe 0123456789_250101_101500.m4a`
 * - Xiaomi (MIUI):        `John(+911234567890)_20250101101500.mp3`
 * - "date time" styles:   `John_20250101_101500.m4a`, `John 2025-01-01 10-15-00.amr`
 *
 * If no timestamp pattern matches, [ParsedName.recordedAtMillis] is null and the caller
 * should fall back to the file's MediaStore date.
 */
object RecordingNameParser {

    data class ParsedName(val contactName: String, val recordedAtMillis: Long?)

    private val EXTENSION = Regex("""\.(m4a|mp3|amr|aac|3gp|3gpp|wav|ogg|opus|awb|mp4)$""", RegexOption.IGNORE_CASE)
    private val PREFIX = Regex("""^(call[ _-]?recording|call[ _-]?rec|call|record)[ _-]+""", RegexOption.IGNORE_CASE)

    private class Pattern(val regex: Regex, val format: String, val toDateString: (MatchResult) -> String)

    private val PATTERNS = listOf(
        // ..._YYYYMMDD_HHMMSS (checked before the Samsung form so the year isn't cut to 2 digits)
        Pattern(Regex("""^(.*?)[ _-]*(\d{8})[ _-](\d{6})$"""), "yyyyMMdd HHmmss") { "${it.groupValues[2]} ${it.groupValues[3]}" },
        // ..._YYMMDD_HHMMSS (Samsung); the date must not follow another digit
        Pattern(Regex("""^(.*?)[ _-]*(?<!\d)(\d{6})_(\d{6})$"""), "yyMMdd HHmmss") { "${it.groupValues[2]} ${it.groupValues[3]}" },
        // ..._YYYYMMDDHHMMSS (Xiaomi and others)
        Pattern(Regex("""^(.*?)[ _-]*(\d{14})$"""), "yyyyMMddHHmmss") { it.groupValues[2] },
        // ... YYYY-MM-DD HH-MM-SS (separators - _ . or :)
        Pattern(
            Regex("""^(.*?)[ _-]*(\d{4})[-_.](\d{2})[-_.](\d{2})[ _-](\d{2})[-_.:](\d{2})[-_.:](\d{2})$"""),
            "yyyyMMdd HHmmss",
        ) { m -> m.groupValues.let { "${it[2]}${it[3]}${it[4]} ${it[5]}${it[6]}${it[7]}" } },
    )

    fun parse(displayName: String): ParsedName {
        val base = displayName.replace(EXTENSION, "").trim()

        for (p in PATTERNS) {
            val match = p.regex.find(base) ?: continue
            val millis = parseDate(p.toDateString(match), p.format) ?: continue
            return ParsedName(cleanContact(match.groupValues[1]), millis)
        }
        return ParsedName(cleanContact(base), null)
    }

    private fun parseDate(value: String, format: String): Long? = try {
        SimpleDateFormat(format, Locale.US).apply { isLenient = false }.parse(value)?.time
    } catch (_: Exception) {
        null
    }

    private fun cleanContact(raw: String): String {
        val cleaned = raw.replace(PREFIX, "").trim(' ', '_', '-', '@')
        return cleaned.ifEmpty { "Unknown" }
    }
}
