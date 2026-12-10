package com.example.myfirstapp.core

/**
 * Folders where phone makers' built-in call recorders save their files.
 *
 * Each entry is a SQL LIKE pattern matched against MediaStore's DATA (absolute path); LIKE is
 * case-insensitive for ASCII. The first profile that matches a file wins, so keep specific
 * patterns above generic ones.
 *
 * These paths come from public reports and vary by OS version and region: treat every
 * non-Samsung entry as unverified until a device test confirms it (see Diagnostics →
 * "Other folders that look like call recordings"). Phones that use the Google Phone app
 * (Pixel, Motorola, Nokia, Nothing, newer OnePlus in some regions) keep call recordings in
 * that app's private storage, where no other app can read them.
 */
data class RecorderProfile(val name: String, val pathPatterns: List<String>)

object RecorderProfiles {

    val ALL: List<RecorderProfile> = listOf(
        RecorderProfile("Samsung", listOf("%/Recordings/Call/%", "%/0/Call/%")),
        RecorderProfile("Xiaomi / Redmi / POCO", listOf("%/MIUI/sound_recorder/call_rec/%", "%/Recordings/call_rec/%")),
        RecorderProfile("OnePlus (OxygenOS 11 and older)", listOf("%/Record/PhoneRecord/%")),
        RecorderProfile(
            "Oppo / Realme / OnePlus (ColorOS)",
            listOf("%/Music/Recordings/Call Recordings/%", "%/Recordings/Call Recordings/%"),
        ),
        RecorderProfile("Vivo / iQOO", listOf("%/Recordings/Record/Call/%", "%/Record/Call/%")),
        RecorderProfile("Huawei / Honor", listOf("%/Sounds/CallRecord/%", "%/Recordings/CallRecord/%")),
        RecorderProfile(
            "Generic",
            listOf("%/CallRecord/%", "%/CallRecordings/%", "%/Call Recordings/%", "%/Call_Recordings/%", "%/CallRecording/%"),
        ),
    )

    val ALL_PATTERNS: List<String> = ALL.flatMap { it.pathPatterns }

    /** Which profile a file path belongs to, using the same rules as SQL LIKE (case-insensitive). */
    fun profileFor(path: String): RecorderProfile? =
        ALL.firstOrNull { profile -> profile.pathPatterns.any { likeMatches(it, path) } }

    internal fun likeMatches(pattern: String, value: String): Boolean {
        val regex = pattern.split("%").joinToString(".*") { Regex.escape(it) }
        return Regex("^$regex$", RegexOption.IGNORE_CASE).matches(value)
    }
}
