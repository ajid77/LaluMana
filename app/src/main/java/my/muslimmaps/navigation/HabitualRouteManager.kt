package my.muslimmaps.navigation

import android.content.Context
import my.muslimmaps.places.FavouritePlacesRepository
import my.muslimmaps.prayer.PrayerScheduleHelper
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.util.UUID

data class SavedHabitualCorridor(
    val corridorId: String,
    val destinationName: String,
    val originAnchor: RoutePoint,
    val destinationAnchor: RoutePoint,
    val timeBucket: String,
    val dayTypeBucket: String,
    val viaWaypoints: List<RoutePoint>,
    val summaryRoad: String,
    val driveCount: Int,
    val lockedByDriver: Boolean,
    val isManualDriverPattern: Boolean,
    val updatedAtMs: Long,
) {
    val isQualifiedHabitual: Boolean
        get() = lockedByDriver || isManualDriverPattern || driveCount >= 2
}

object HabitualRouteManager {
    const val PREFS_NAME = "lalumana_habitual_routes"
    private const val KEY_CORRIDORS = "habitual_corridors_v35_json"
    private const val MAX_CORRIDORS = 120
    private const val ANCHOR_MATCH_METERS = 750.0
    private const val DETOUR_DEVIATION_METERS = 180.0

    @Volatile
    private var activeSessionOrigin: RoutePoint? = null
    @Volatile
    private var activeSessionDest: NavigationDestination? = null
    @Volatile
    private var suggestedBaselinePolylines: List<List<RoutePoint>> = emptyList()
    @Volatile
    private var manualDeviationFixes: Int = 0
    @Volatile
    private var totalFixes: Int = 0
    private val activeBreadcrumbs = ArrayList<RoutePoint>()

    fun currentTimeBucket(now: ZonedDateTime = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE)): String {
        val h = now.hour
        return when {
            h in 5..10 -> "PAGI_PUNCAK"
            h in 11..15 -> "TENGAH_HARI"
            h in 16..20 -> "PETANG_PUNCAK"
            else -> "MALAM"
        }
    }

    fun currentDayTypeBucket(now: ZonedDateTime = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE)): String {
        return when (now.dayOfWeek) {
            DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> "HUJUNG_MINGGU"
            else -> "HARI_BEKERJA"
        }
    }

    fun startTrackingDriveSession(
        origin: RoutePoint?,
        destination: NavigationDestination,
        suggestedBaselineRoutes: List<RoutePlan> = emptyList(),
    ) {
        synchronized(activeBreadcrumbs) {
            activeSessionOrigin = origin
            activeSessionDest = destination
            suggestedBaselinePolylines = suggestedBaselineRoutes.mapNotNull { plan ->
                plan.geometry.takeIf { it.size >= 2 }
            }
            manualDeviationFixes = 0
            totalFixes = 0
            activeBreadcrumbs.clear()
            if (origin != null) activeBreadcrumbs.add(origin)
        }
    }

    fun onDriveBreadcrumbFix(point: RoutePoint) {
        synchronized(activeBreadcrumbs) {
            if (activeSessionOrigin == null) activeSessionOrigin = point
            totalFixes++
            val baselines = suggestedBaselinePolylines
            if (baselines.isNotEmpty()) {
                val minDistToAnySuggested = baselines.minOfOrNull { poly ->
                    GeoMath.distanceToPolylineMeters(point, poly)
                } ?: 0.0
                if (minDistToAnySuggested > DETOUR_DEVIATION_METERS) {
                    manualDeviationFixes++
                }
            }
            val last = activeBreadcrumbs.lastOrNull()
            if (last == null || GeoMath.distanceMeters(last, point) >= 350.0) {
                if (activeBreadcrumbs.size < 240) activeBreadcrumbs.add(point)
            }
        }
    }

    fun finalizeAndLearnDriveSession(
        context: Context,
        activeRoute: RoutePlan?,
        actualDistanceMeters: Double = 0.0,
        actualElapsedSeconds: Long = 0L,
        manualDetourDetected: Boolean = false,
    ): Boolean {
        val orig: RoutePoint
        val dest: NavigationDestination
        val crumbs: List<RoutePoint>
        val devFixes: Int
        val allFixes: Int
        synchronized(activeBreadcrumbs) {
            orig = activeSessionOrigin ?: activeRoute?.geometry?.firstOrNull() ?: return false
            dest = activeSessionDest ?: activeRoute?.let {
                NavigationDestination(it.destinationName, it.destination.latitude, it.destination.longitude)
            } ?: return false
            crumbs = activeBreadcrumbs.toList()
            devFixes = manualDeviationFixes
            allFixes = totalFixes
            activeBreadcrumbs.clear()
            suggestedBaselinePolylines = emptyList()
        }

        FavouritePlacesRepository.incrementVisitIfSaved(context, dest.latitude, dest.longitude)
        val isRoutinePlace = FavouritePlacesRepository.isRoutineOrFavouriteDestination(context, dest.latitude, dest.longitude)
        val existingMatch = findMatchingCorridor(context, orig, RoutePoint(dest.latitude, dest.longitude), includeUnqualified = true)

        val ratioDeviation = if (allFixes >= 3) (devFixes.toDouble() / allFixes.toDouble()) >= 0.25 else false
        val choseManualPattern = manualDetourDetected || devFixes >= 2 || ratioDeviation

        if (!choseManualPattern && !isRoutinePlace && existingMatch == null && activeRoute?.isHabitualRoutineRoute != true) {
            return false
        }

        val sourcePoly = if (crumbs.size >= 3) crumbs else activeRoute?.geometry.orEmpty()
        val sampledVia = extractRepresentativeViaWaypoints(orig, RoutePoint(dest.latitude, dest.longitude), sourcePoly)
        val roadLabel = if (choseManualPattern) {
            val base = activeRoute?.summaryRoad?.takeIf { it.isNotBlank() } ?: "Corak Jalan Manual"
            "Manual ($base)"
        } else {
            activeRoute?.summaryRoad.orEmpty()
        }

        upsertCorridor(
            context = context,
            origin = orig,
            destination = RoutePoint(dest.latitude, dest.longitude),
            destinationName = dest.name,
            viaWaypoints = sampledVia,
            summaryRoad = roadLabel,
            lockExplicitly = activeRoute?.isHabitualRoutineRoute == true,
            isManualPattern = choseManualPattern,
        )
        return choseManualPattern
    }

    fun findMatchingCorridor(
        context: Context,
        origin: RoutePoint,
        destination: RoutePoint,
        includeUnqualified: Boolean = false,
    ): SavedHabitualCorridor? {
        val now = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE)
        val timeBucket = currentTimeBucket(now)
        val dayBucket = currentDayTypeBucket(now)

        val candidates = readAll(context).filter { c ->
            (includeUnqualified || c.isQualifiedHabitual) &&
                GeoMath.distanceMeters(c.originAnchor, origin) <= ANCHOR_MATCH_METERS &&
                GeoMath.distanceMeters(c.destinationAnchor, destination) <= ANCHOR_MATCH_METERS
        }
        if (candidates.isEmpty()) return null

        return candidates.sortedWith(
            compareByDescending<SavedHabitualCorridor> { it.isManualDriverPattern && it.driveCount >= 1 }
                .thenByDescending { it.lockedByDriver }
                .thenByDescending { it.timeBucket == timeBucket && it.dayTypeBucket == dayBucket }
                .thenByDescending { it.timeBucket == timeBucket }
                .thenByDescending { it.driveCount }
                .thenByDescending { it.updatedAtMs }
        ).firstOrNull()
    }

    fun readAll(context: Context): List<SavedHabitualCorridor> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CORRIDORS, "[]")
            .orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val orig = RoutePoint(o.optDouble("oLat", 0.0), o.optDouble("oLon", 0.0))
                    val dst = RoutePoint(o.optDouble("dLat", 0.0), o.optDouble("dLon", 0.0))
                    val viaArr = o.optJSONArray("via") ?: JSONArray()
                    val viaList = buildList(viaArr.length()) {
                        for (j in 0 until viaArr.length()) {
                            val v = viaArr.optJSONObject(j) ?: continue
                            add(RoutePoint(v.optDouble("lat", 0.0), v.optDouble("lon", 0.0)))
                        }
                    }
                    add(
                        SavedHabitualCorridor(
                            corridorId = o.optString("id", UUID.randomUUID().toString()),
                            destinationName = o.optString("destName", "Destinasi"),
                            originAnchor = orig,
                            destinationAnchor = dst,
                            timeBucket = o.optString("timeBucket", "SEMUA"),
                            dayTypeBucket = o.optString("dayBucket", "SEMUA"),
                            viaWaypoints = viaList,
                            summaryRoad = o.optString("road", ""),
                            driveCount = o.optInt("count", 1),
                            lockedByDriver = o.optBoolean("locked", false),
                            isManualDriverPattern = o.optBoolean("manualPattern", false),
                            updatedAtMs = o.optLong("updatedAt", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun upsertCorridor(
        context: Context,
        origin: RoutePoint,
        destination: RoutePoint,
        destinationName: String,
        viaWaypoints: List<RoutePoint>,
        summaryRoad: String,
        lockExplicitly: Boolean,
        isManualPattern: Boolean,
    ): SavedHabitualCorridor {
        val now = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE)
        val timeBucket = currentTimeBucket(now)
        val dayBucket = currentDayTypeBucket(now)
        val nowMs = System.currentTimeMillis()
        val existing = readAll(context).toMutableList()

        val matchIdx = existing.indexOfFirst { c ->
            GeoMath.distanceMeters(c.originAnchor, origin) <= ANCHOR_MATCH_METERS &&
                GeoMath.distanceMeters(c.destinationAnchor, destination) <= ANCHOR_MATCH_METERS &&
                c.timeBucket == timeBucket
        }

        val item = if (matchIdx >= 0) {
            val prev = existing[matchIdx]
            prev.copy(
                destinationName = destinationName.ifBlank { prev.destinationName },
                viaWaypoints = if (viaWaypoints.size >= 2) viaWaypoints else prev.viaWaypoints,
                summaryRoad = summaryRoad.ifBlank { prev.summaryRoad },
                driveCount = prev.driveCount + 1,
                lockedByDriver = prev.lockedByDriver || lockExplicitly,
                isManualDriverPattern = prev.isManualDriverPattern || isManualPattern,
                dayTypeBucket = dayBucket,
                updatedAtMs = nowMs,
            )
        } else {
            SavedHabitualCorridor(
                corridorId = UUID.randomUUID().toString(),
                destinationName = destinationName.ifBlank { "Destinasi" },
                originAnchor = origin,
                destinationAnchor = destination,
                timeBucket = timeBucket,
                dayTypeBucket = dayBucket,
                viaWaypoints = viaWaypoints,
                summaryRoad = summaryRoad,
                driveCount = 1,
                lockedByDriver = lockExplicitly,
                isManualDriverPattern = isManualPattern,
                updatedAtMs = nowMs,
            )
        }

        if (matchIdx >= 0) {
            existing[matchIdx] = item
        } else {
            existing.add(0, item)
        }
        val trimmed = existing.sortedByDescending { it.updatedAtMs }.take(MAX_CORRIDORS)
        saveAll(context, trimmed)
        return item
    }

    private fun extractRepresentativeViaWaypoints(
        origin: RoutePoint,
        destination: RoutePoint,
        poly: List<RoutePoint>,
    ): List<RoutePoint> {
        if (poly.size < 4) return emptyList()
        val inner = poly.subList(1, poly.size - 1)
        val candidates = listOf(
            inner.getOrNull(inner.size / 4),
            inner.getOrNull(inner.size / 2),
            inner.getOrNull((inner.size * 3) / 4),
        ).filterNotNull()
        return candidates.filter { wp ->
            GeoMath.distanceMeters(wp, origin) > 400.0 && GeoMath.distanceMeters(wp, destination) > 400.0
        }.distinctBy { "${(it.latitude * 500).toInt()}|${(it.longitude * 500).toInt()}" }
    }

    private fun saveAll(context: Context, list: List<SavedHabitualCorridor>) {
        val arr = JSONArray()
        for (c in list) {
            val viaArr = JSONArray()
            for (v in c.viaWaypoints) {
                viaArr.put(JSONObject().put("lat", v.latitude).put("lon", v.longitude))
            }
            arr.put(
                JSONObject()
                    .put("id", c.corridorId)
                    .put("destName", c.destinationName)
                    .put("oLat", c.originAnchor.latitude)
                    .put("oLon", c.originAnchor.longitude)
                    .put("dLat", c.destinationAnchor.latitude)
                    .put("dLon", c.destinationAnchor.longitude)
                    .put("timeBucket", c.timeBucket)
                    .put("dayBucket", c.dayTypeBucket)
                    .put("via", viaArr)
                    .put("road", c.summaryRoad)
                    .put("count", c.driveCount)
                    .put("locked", c.lockedByDriver)
                    .put("manualPattern", c.isManualDriverPattern)
                    .put("updatedAt", c.updatedAtMs)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CORRIDORS, arr.toString())
            .apply()
    }
}
