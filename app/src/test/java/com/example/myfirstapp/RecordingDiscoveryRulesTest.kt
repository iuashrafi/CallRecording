package com.example.myfirstapp

import com.example.myfirstapp.core.RecorderProfiles
import com.example.myfirstapp.core.RecordingNameParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class RecordingDiscoveryRulesTest {

    private fun millis(s: String) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(s)!!.time

    @Test fun samsungOneUi() {
        val p = RecordingNameParser.parse("Call recording John Doe_250101_101500.m4a")
        assertEquals("John Doe", p.contactName)
        assertEquals(millis("2025-01-01 10:15:00"), p.recordedAtMillis)
    }

    @Test fun samsungOneUiWithNumberOnly() {
        val p = RecordingNameParser.parse("Call recording +91 98765 43210_261210_081947.m4a")
        assertEquals("+91 98765 43210", p.contactName)
        assertEquals(millis("2026-12-10 08:19:47"), p.recordedAtMillis)
    }

    @Test fun samsungOld() {
        val p = RecordingNameParser.parse("John Doe 0123456789_250101_101500.m4a")
        assertEquals("John Doe 0123456789", p.contactName)
        assertEquals(millis("2025-01-01 10:15:00"), p.recordedAtMillis)
    }

    @Test fun xiaomi() {
        val p = RecordingNameParser.parse("John(+911234567890)_20250101101500.mp3")
        assertEquals("John(+911234567890)", p.contactName)
        assertEquals(millis("2025-01-01 10:15:00"), p.recordedAtMillis)
    }

    @Test fun dateUnderscoreTime() {
        val p = RecordingNameParser.parse("9876543210_20250101_101500.m4a")
        assertEquals("9876543210", p.contactName)
        assertEquals(millis("2025-01-01 10:15:00"), p.recordedAtMillis)
    }

    @Test fun dashedDateTime() {
        val p = RecordingNameParser.parse("John 2025-01-01 10-15-00.amr")
        assertEquals("John", p.contactName)
        assertEquals(millis("2025-01-01 10:15:00"), p.recordedAtMillis)
    }

    @Test fun unknownFormatFallsBack() {
        val p = RecordingNameParser.parse("Call recording John.m4a")
        assertEquals("John", p.contactName)
        assertNull(p.recordedAtMillis)
    }

    @Test fun invalidDateIsNotParsed() {
        assertNull(RecordingNameParser.parse("John_259999_999999.m4a").recordedAtMillis)
    }

    @Test fun profileMatching() {
        fun name(path: String) = RecorderProfiles.profileFor(path)?.name
        assertEquals("Samsung", name("/storage/emulated/0/Recordings/Call/Call recording A_250101_101500.m4a"))
        assertEquals("Xiaomi / Redmi / POCO", name("/storage/emulated/0/MIUI/sound_recorder/call_rec/A_20250101101500.mp3"))
        assertEquals("Oppo / Realme / OnePlus (ColorOS)", name("/storage/emulated/0/Music/Recordings/Call Recordings/a.m4a"))
        assertEquals("Vivo / iQOO", name("/storage/emulated/0/Recordings/Record/Call/a.m4a"))
        assertEquals("Generic", name("/storage/emulated/0/CallRecordings/a.m4a"))
        assertNull(name("/storage/emulated/0/Recordings/Voice Recorder/memo.m4a"))
        assertNull(name("/storage/emulated/0/Music/song.mp3"))
    }
}
