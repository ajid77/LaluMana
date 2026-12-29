package my.muslimmaps.diagnostics

import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.security.AppSignatureInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveVoiceAndDiagnosticsTest {

    @Test
    fun closingPrayerWindowVoiceRulesRespectEtaAndJamakTakhir() {
        // Mukim: Asar tinggal 22 minit, ETA masih 45 minit -> perlu ingatkan
        assertTrue(
            NavigationTrackingService.shouldAnnounceClosingPrayerWindow(
                prayerName = "Asar",
                minutesLeft = 22L,
                remainingEtaMinutes = 45L,
                musafirModeId = "MUKIM_TAMAM",
            )
        )

        // Mukim: Asar tinggal 25 minit, tetapi pemandu tiba dalam 10 minit -> tidak perlu ganggu
        assertFalse(
            NavigationTrackingService.shouldAnnounceClosingPrayerWindow(
                prayerName = "Asar",
                minutesLeft = 25L,
                remainingEtaMinutes = 10L,
                musafirModeId = "MUKIM_TAMAM",
            )
        )

        // Musafir Jamak Takhir: Zohor tinggal 18 minit -> ditangguh ke Asar, jangan ganggu
        assertFalse(
            NavigationTrackingService.shouldAnnounceClosingPrayerWindow(
                prayerName = "Zohor",
                minutesLeft = 18L,
                remainingEtaMinutes = 60L,
                musafirModeId = "JAMAK_TAKHIR",
            )
        )

        // Musafir Jamak Takhir: Asar tinggal 18 minit (akhir waktu pasangan!) -> WAJIB ingatkan
        assertTrue(
            NavigationTrackingService.shouldAnnounceClosingPrayerWindow(
                prayerName = "Asar",
                minutesLeft = 18L,
                remainingEtaMinutes = 60L,
                musafirModeId = "JAMAK_TAKHIR",
            )
        )
    }

    @Test
    fun formatDigestColonHexProducesStandardSha1Format() {
        val sha1 = AppSignatureInspector.formatDigestColonHex("LaluMana".toByteArray(Charsets.UTF_8), "SHA-1")
        // 20-byte SHA-1 = 20 pasang hex dipisahkan oleh 19 titik bertindih (59 aksara)
        assertEquals(59, sha1.length)
        assertEquals(19, sha1.count { it == ':' })
    }

    @Test
    fun diagnosticLogEntryIncludesHeaderAndStackTraceWhenThrowableProvided() {
        val plain = DiagnosticLogRecorder.formatLogEntry("2026-12-29 22:30:00", "WARN", "GPS", "Isyarat hilang")
        assertEquals("[2026-12-29 22:30:00] [WARN/GPS] Isyarat hilang", plain)

        val err = DiagnosticLogRecorder.formatLogEntry(
            "2026-12-29 22:31:00",
            "ERR",
            "CAR_HUR",
            "Ralat permukaan",
            IllegalStateException("Display terputus"),
        )
        assertTrue(err.contains("[ERR/CAR_HUR] Ralat permukaan"))
        assertTrue(err.contains("IllegalStateException: Display terputus"))
    }
}
