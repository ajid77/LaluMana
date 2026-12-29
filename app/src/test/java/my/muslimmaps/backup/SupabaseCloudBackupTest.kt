package my.muslimmaps.backup

import my.muslimmaps.report.SupabaseCommunityReportRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseCloudBackupTest {
    @Test
    fun accountInfoDefaultsToAnonymous() {
        val anon = SupabaseCommunityReportRepository.AccountInfo(
            isGoogleSignedIn = false,
            userId = "anon-123",
            email = null,
            displayName = null,
        )
        assertFalse(anon.isGoogleSignedIn)
        assertEquals("anon-123", anon.userId)
        assertNull(anon.email)
    }

    @Test
    fun accountInfoSupportsGoogleIdentity() {
        val google = SupabaseCommunityReportRepository.AccountInfo(
            isGoogleSignedIn = true,
            userId = "supa-456",
            email = "pemandu@gmail.com",
            displayName = "Pemandu Muslim",
        )
        assertTrue(google.isGoogleSignedIn)
        assertEquals("pemandu@gmail.com", google.email)
        assertEquals("Pemandu Muslim", google.displayName)
    }
}
