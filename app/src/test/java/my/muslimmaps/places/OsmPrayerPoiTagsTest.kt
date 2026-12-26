package my.muslimmaps.places

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OsmPrayerPoiTagsTest {

    private fun draft(kind: PrayerPoiKind, name: String = "  Surau Contoh  ", level: String = "") =
        OsmPrayerPoiSubmission(
            id = "t1",
            name = name,
            kind = kind,
            latitude = 3.139,
            longitude = 101.6869,
            level = level,
        )

    @Test
    fun surauRnr_isPrayerRoom_open24h_publicAccess() {
        val tags = draft(PrayerPoiKind.SURAU_RNR).osmTagsMap()
        assertEquals("Surau Contoh", tags["name"])
        assertEquals("prayer_room", tags["amenity"])
        assertEquals("muslim", tags["religion"])
        assertEquals("yes", tags["access"])
        assertEquals("24/7", tags["opening_hours"])
        assertEquals("surau", tags["place_of_worship:type"])
        assertFalse(tags.containsKey("building"))
    }

    @Test
    fun masjid_isMosqueBuilding_withFridayPrayer() {
        val tags = draft(PrayerPoiKind.MASJID, name = "Masjid Contoh").osmTagsMap()
        assertEquals("place_of_worship", tags["amenity"])
        assertEquals("mosque", tags["building"])
        assertEquals("yes", tags["prayer:friday"])
        assertFalse(tags.containsKey("opening_hours"))
    }

    @Test
    fun governmentSurau_isCustomersAccess() {
        val tags = draft(PrayerPoiKind.SURAU_GOV).osmTagsMap()
        assertEquals("prayer_room", tags["amenity"])
        assertEquals("customers", tags["access"])
    }

    @Test
    fun level_onlyIncludedWhenProvided() {
        assertFalse(draft(PrayerPoiKind.SURAU_MALL).osmTagsMap().containsKey("level"))
        assertEquals("2", draft(PrayerPoiKind.SURAU_MALL, level = " 2 ").osmTagsMap()["level"])
    }

    @Test
    fun noteBody_containsKindAndTags() {
        val body = draft(PrayerPoiKind.SURAU_RNR).formatOsmNoteBody()
        assertTrue(body.startsWith("[LaluMana? Malaysia Muslim POI]"))
        assertTrue(body.contains("amenity=prayer_room"))
        assertTrue(body.contains("religion=muslim"))
    }

    @Test
    fun editorUrl_centersOnCoordinates() {
        val url = draft(PrayerPoiKind.MUSOLLA).osmIdEditorUrl()
        assertTrue(url, url.contains("map=19/3.139000/101.686900"))
    }

    @Test
    fun kindAndAccess_fromId_fallBackSafely() {
        assertEquals(PrayerPoiKind.SURAU, PrayerPoiKind.fromId("unknown"))
        assertEquals(PrayerPoiAccess.PUBLIC, PrayerPoiAccess.fromId(null))
    }
}
