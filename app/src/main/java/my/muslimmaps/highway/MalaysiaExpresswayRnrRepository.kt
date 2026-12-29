package my.muslimmaps.highway

import android.content.Context
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import org.json.JSONObject
import java.util.Locale

data class HighwayRnrStop(
    val id: String,
    val name: String,
    val highwayCode: String,
    val latitude: Double,
    val longitude: Double,
    val bearingDeg: Int,
    val bidirectional: Boolean,
    val hasSurau: Boolean,
    val hasPetrol: Boolean,
    val hasFood: Boolean,
    val is24h: Boolean,
)

data class ScoredPrayerPitstop(
    val place: NearbyPrayerPlace,
    val isHighwayRnr: Boolean,
    val isFridayJumaatMasjid: Boolean,
    val facilitySummary: String,
)

data class UpcomingHighwayRnrBanner(
    val stop: HighwayRnrStop,
    val distanceAheadMeters: Int,
    val facilityBadge: String,
) {
    fun formattedDistanceLabel(): String =
        if (distanceAheadMeters >= 1_000) {
            String.format(Locale.US, "%.1f km", distanceAheadMeters / 1000.0)
        } else {
            "$distanceAheadMeters m"
        }
}

/**
 * Direktori R&R & Hentian Sebelah Lebuhraya Malaysia + Penilai Hentian Solat Pintar (LaluMana? v2.1):
 * - Memastikan pemandu di Lebuhraya (PLUS, LPT1/LPT2, ELITE, MEX, GCE, Karak, FT4) disyorkan R&R SEHALA
 *   (tidak memilih R&R arah bertentangan atau surau kampung di belakang pagar lebuhraya!).
 * - Pada Hari Jumaat (mod Singgah Solat Jumaat), menapis keluar surau kecil & surau R&R supaya hanya
 *   Masjid Jamek / Masjid Kariah yang mendirikan Solat Jumaat dipilih.
 * - Pada waktu lewat malam (>= 10:00 PM), mengutamakan R&R 24 Jam & Masjid Utama berbanding surau taman yang mungkin berkunci.
 */
object MalaysiaExpresswayRnrRepository {
    private const val ASSET_FILE = "malaysia_rnr_directory.json"

    @Volatile
    private var cachedStops: List<HighwayRnrStop>? = null

    fun loadAllRnrStops(context: Context): List<HighwayRnrStop> {
        cachedStops?.let { return it }
        synchronized(this) {
            cachedStops?.let { return it }
            val parsed = runCatching {
                val raw = context.applicationContext.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
                val arr = JSONObject(raw).optJSONArray("stops") ?: return@runCatching emptyList()
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val lat = o.optDouble("lat", Double.NaN)
                        val lon = o.optDouble("lon", Double.NaN)
                        val name = o.optString("name").trim()
                        if (name.isEmpty() || !lat.isFinite() || !lon.isFinite()) continue
                        add(
                            HighwayRnrStop(
                                id = o.optString("id", "rnr_$i"),
                                name = name,
                                highwayCode = o.optString("highway", "Lebuhraya"),
                                latitude = lat,
                                longitude = lon,
                                bearingDeg = o.optInt("bearingDeg", 0),
                                bidirectional = o.optBoolean("bidirectional", false),
                                hasSurau = o.optBoolean("hasSurau", true),
                                hasPetrol = o.optBoolean("hasPetrol", false),
                                hasFood = o.optBoolean("hasFood", true),
                                is24h = o.optBoolean("is24h", true),
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
            cachedStops = parsed
            return parsed
        }
    }

    fun isLikelyJumaatMasjidName(name: String): Boolean {
        val low = name.trim().lowercase(Locale.US)
        if ("surau" in low || "musolla" in low || "prayer room" in low || "r&r" in low || "hentian" in low || "bilik solat" in low) {
            return false
        }
        return "masjid" in low || "mosque" in low
    }

    suspend fun pickBestPracticalPitstop(
        context: Context,
        interceptPt: RoutePoint,
        routeGeometry: List<RoutePoint>,
        origin: RoutePoint,
        destPt: RoutePoint,
        mosqueRepo: NearbyPrayerPlacesRepository,
        requireFridayJumaatMasjid: Boolean,
        preferFoodForIftar: Boolean,
        isLateNightDrive: Boolean,
    ): ScoredPrayerPitstop? {
        // 1. Semak R&R Lebuhraya Malaysia yang SEHALA sepanjang koridor (hanya jika bukan Solat Jumaat)
        if (!requireFridayJumaatMasjid) {
            val matchingRnrs = loadAllRnrStops(context).mapNotNull { rnr ->
                if (!rnr.hasSurau) return@mapNotNull null
                val rnrPt = RoutePoint(rnr.latitude, rnr.longitude)
                if (GeoMath.distanceMeters(rnrPt, origin) < 800.0 || GeoMath.distanceMeters(rnrPt, destPt) < 800.0) {
                    return@mapNotNull null
                }
                val snap = GeoMath.snapToPolyline(rnrPt, routeGeometry, 0) ?: return@mapNotNull null
                if (snap.crossTrackMeters > 950.0) return@mapNotNull null

                if (!rnr.bidirectional) {
                    val angleDiff = kotlin.math.abs(
                        GeoMath.shortestSignedAngleDelta(snap.segmentBearingDegrees.toDouble(), rnr.bearingDeg.toDouble())
                    )
                    if (angleDiff > 52.0) return@mapNotNull null
                }

                val distToIntercept = GeoMath.distanceMeters(rnrPt, interceptPt)
                if (distToIntercept > 26_000.0) return@mapNotNull null

                val petrolBonus = if (rnr.hasPetrol) -1_800.0 else 0.0
                val foodBonus = if (preferFoodForIftar && rnr.hasFood) -2_500.0 else 0.0
                val score = (snap.crossTrackMeters * 3.0) + (distToIntercept * 0.45) + petrolBonus + foodBonus
                rnr to score
            }

            val bestRnr = matchingRnrs.minByOrNull { it.second }?.first
            if (bestRnr != null) {
                val fac = buildList {
                    add("Surau R&R Sehala")
                    if (bestRnr.hasFood) add("Medan Selera")
                    if (bestRnr.hasPetrol) add("Stesen Minyak")
                    else add("Tiada Stesen Minyak")
                }.joinToString(" + ")

                return ScoredPrayerPitstop(
                    place = NearbyPrayerPlace(
                        id = bestRnr.id,
                        name = "${bestRnr.name} (${bestRnr.highwayCode})",
                        latitude = bestRnr.latitude,
                        longitude = bestRnr.longitude,
                        distanceMeters = GeoMath.distanceMeters(origin, RoutePoint(bestRnr.latitude, bestRnr.longitude)).toInt(),
                    ),
                    isHighwayRnr = true,
                    isFridayJumaatMasjid = false,
                    facilitySummary = fac,
                )
            }
        }

        // 2. Carian Masjid / Surau sekitar titik intercept laluan
        var candidates = mosqueRepo.findAroundPoint(
            latitude = interceptPt.latitude,
            longitude = interceptPt.longitude,
            radiusMeters = if (requireFridayJumaatMasjid) 14_000 else 9_500,
            limit = 16,
        )
        if (candidates.isEmpty()) {
            candidates = mosqueRepo.findAroundPoint(
                latitude = interceptPt.latitude,
                longitude = interceptPt.longitude,
                radiusMeters = 18_500,
                limit = 16,
            )
        }

        val awayFromEndpoints = candidates.filter { m ->
            val pt = RoutePoint(m.latitude, m.longitude)
            GeoMath.distanceMeters(pt, origin) > 600.0 && GeoMath.distanceMeters(pt, destPt) > 600.0
        }.ifEmpty { candidates }

        val jumaatFiltered = if (requireFridayJumaatMasjid) {
            awayFromEndpoints.filter { isLikelyJumaatMasjidName(it.name) }.ifEmpty { awayFromEndpoints }
        } else {
            awayFromEndpoints
        }

        val winner = jumaatFiltered.minByOrNull { m ->
            val pt = RoutePoint(m.latitude, m.longitude)
            val snap = GeoMath.snapToPolyline(pt, routeGeometry, 0)
            val corridorDist = snap?.crossTrackMeters ?: 2_000.0
            val distToIntercept = GeoMath.distanceMeters(pt, interceptPt)
            val isFullMasjid = isLikelyJumaatMasjidName(m.name)
            // Waktu malam (>= 10PM) atau Jumaat: beri keutamaan tinggi kepada Masjid Jamek/Utama berbanding surau taman kecil
            val masjidBonus = when {
                requireFridayJumaatMasjid && isFullMasjid -> -8_000.0
                isLateNightDrive && isFullMasjid -> -2_800.0
                isFullMasjid -> -750.0
                else -> 0.0
            }
            (corridorDist * 1.95) + (distToIntercept * 0.35) + masjidBonus
        } ?: return null

        val isMasjid = isLikelyJumaatMasjidName(winner.name)
        val facNote = when {
            requireFridayJumaatMasjid && isMasjid -> "Masjid Solat Jumaat"
            isMasjid -> "Masjid Kariah / Jamek"
            else -> "Surau / Musolla"
        }
        return ScoredPrayerPitstop(
            place = winner,
            isHighwayRnr = false,
            isFridayJumaatMasjid = isMasjid,
            facilitySummary = facNote,
        )
    }

    /**
     * Mengesan R&R atau Hentian Sebelah Lebuhraya Malaysia yang SEHALA di hadapan pemandu
     * (jarak 350 m hingga 25 km di sepanjang laluan aktif) untuk paparan kad Musafir & 1-ketik Singgah.
     */
    fun findUpcomingRnrOnActiveRoute(
        context: Context,
        driverPt: RoutePoint,
        routeGeometry: List<RoutePoint>,
        nearestGeomIdx: Int = 0,
    ): UpcomingHighwayRnrBanner? = findUpcomingRnrFromList(
        stops = loadAllRnrStops(context),
        driverPt = driverPt,
        routeGeometry = routeGeometry,
        nearestGeomIdx = nearestGeomIdx,
    )

    internal fun findUpcomingRnrFromList(
        stops: List<HighwayRnrStop>,
        driverPt: RoutePoint,
        routeGeometry: List<RoutePoint>,
        nearestGeomIdx: Int = 0,
    ): UpcomingHighwayRnrBanner? {
        if (stops.isEmpty() || routeGeometry.size < 2) return null
        val driverSnap = GeoMath.snapToPolyline(driverPt, routeGeometry, nearestGeomIdx) ?: return null
        if (driverSnap.crossTrackMeters > 220.0) return null

        var bestStop: HighwayRnrStop? = null
        var bestAheadMeters = Double.MAX_VALUE

        for (rnr in stops) {
            val rnrPt = RoutePoint(rnr.latitude, rnr.longitude)
            val airDist = GeoMath.distanceMeters(driverPt, rnrPt)
            if (airDist > 26_000.0 || airDist < 250.0) continue

            val rnrSnap = GeoMath.snapToPolyline(rnrPt, routeGeometry, 0) ?: continue
            if (rnrSnap.crossTrackMeters > 900.0) continue
            if (rnrSnap.segmentIndex < driverSnap.segmentIndex) continue

            val aheadMeters = driverSnap.remainingMeters - rnrSnap.remainingMeters
            if (aheadMeters !in 350.0..25_000.0) continue

            if (!rnr.bidirectional) {
                val angleDiff = kotlin.math.abs(
                    GeoMath.shortestSignedAngleDelta(
                        rnrSnap.segmentBearingDegrees.toDouble(),
                        rnr.bearingDeg.toDouble(),
                    )
                )
                if (angleDiff > 52.0) continue
            }

            if (aheadMeters < bestAheadMeters) {
                bestAheadMeters = aheadMeters
                bestStop = rnr
            }
        }

        val chosen = bestStop ?: return null
        val facilities = buildList {
            if (chosen.hasSurau) add("Surau")
            if (chosen.hasPetrol) add("Minyak")
            if (chosen.hasFood) add("Makan")
        }.ifEmpty { listOf("Hentian") }.joinToString(" · ")

        return UpcomingHighwayRnrBanner(
            stop = chosen,
            distanceAheadMeters = bestAheadMeters.toInt().coerceAtLeast(350),
            facilityBadge = facilities,
        )
    }
}
