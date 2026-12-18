package my.muslimmaps.navigation

import android.content.Context
import my.muslimmaps.places.FavouritePlacesRepository
import my.muslimmaps.prayer.PrayerScheduleHelper
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.ZonedDateTime
import kotlin.math.abs

data class SavedHabitualCorridor(
    val corridorId: String,
    val destinationName: String,
    val originAnchor: RoutePoint,
    val destinationAnchor: RoutePoint,
    val timeBucket: String,
    val viaWaypoints: List<RoutePoint>,
    val summaryRoad: String,
    val driveCount: Int,
    val lockedByDriver: Boolean,
    val isManualCustomPattern: Boolean = false,
    val updatedAtMs: Long,
) {
    val isQualifiedHabitual: Boolean
        get() = lockedByDriver || driveCount >= 2 || isManualCustomPattern
}

object HabitualRouteManager {
    const val PREFS_NAME = "lalumana_habitual_routes"
    private const val KEY_CORRIDORS = "habitual_corridors_json"
    private const val MAX_CORRIDORS = 120
    private const val ANCHOR_MATCH_METERS = 650.0
    private const val MANUAL_DETOUR_THRESHOLD_METERS = 180.0

    @Volatile
    private var activeSessionOrigin: RoutePoint? = null
    @Volatile
    private var activeSessionDest: NavigationDestination? = null
    @Volatile
    private var activeSessionBenchmarks: List<SuggestedRouteBenchmark> = emptyList()
    private val activeBreadcrumbs = ArrayList<RoutePoint>()

    fun currentTimeBucket(): String {
        val now = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE)
        val isWeekend = now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY
        val hour = now.hour
        return when {
            isWeekend -> "HUJUNG_MINGGU"
            hour in 5..10 -> "PAGI"
            hour in 11..15 -> "TENGAH_HARI"
            hour in 16..20 -> "PETANG"
            else -> "MALAM"
        }
    }

    fun startTrackingDriveSession(
        origin: RoutePoint?,
        destination: NavigationDestination,
        initialBenchmarks: List<SuggestedRouteBenchmark> = emptyList(),
    ) {
        synchronized(activeBreadcrumbs) {
            activeSessionOrigin = origin
            activeSessionDest = destination
            activeSessionBenchmarks = initialBenchmarks
            activeBreadcrumbs.clear()
            if (origin != null) activeBreadcrumbs.add(origin)
        }
    }

    fun onDriveBreadcrumbFix(point: RoutePoint) {
        synchronized(activeBreadcrumbs) {
            if (activeSessionOrigin == null) activeSessionOrigin = point
            val last = activeBreadcrumbs.lastOrNull()
            if (last == null || GeoMath.distanceMeters(last, point) >= 240.0) {
                if (activeBreadcrumbs.size < 260) activeBreadcrumbs.add(point)
            }
        }
    }

    fun snapshotActiveBreadcrumbs(): List<RoutePoint> =
        synchronized(activeBreadcrumbs) { activeBreadcrumbs.toList() }

    fun snapshotActiveBenchmarks(): List<SuggestedRouteBenchmark> =
        activeSessionBenchmarks

    fun detectIntentionalManualDetour(
        breadcrumbs: List<RoutePoint>,
        templateGeometry: List<RoutePoint>,
    ): Boolean {
        if (breadcrumbs.size < 4 || templateGeometry.size < 2) return false
        var offPoints = 0
        var consecutive = 0
        var maxConsecutive = 0
        for (pt in breadcrumbs) {
            val dist = GeoMath.snapToPolyline(pt, templateGeometry)?.crossTrackMeters ?: Double.MAX_VALUE
            if (dist > MANUAL_DETOUR_THRESHOLD_METERS) {
                offPoints++
                consecutive++
                if (consecutive > maxConsecutive) maxConsecutive = consecutive
            } else {
                consecutive = 0
            }
        }
        val offRatio = offPoints.toDouble() / breadcrumbs.size.toDouble()
        return maxConsecutive >= 2 || offRatio >= 0.25
    }

    fun evaluateSynopsisRouteComparison(
        route: RoutePlan,
        actualDurationSeconds: Long,
        actualDistanceMeters: Double,
        fallbackBenchmarks: List<SuggestedRouteBenchmark> = GuidanceState.snapshot.initialSuggestedBenchmarks,
    ): Triple<Boolean, String, List<RouteComparisonEntry>> {
        val crumbs = snapshotActiveBreadcrumbs()
        val benchmarks = fallbackBenchmarks.ifEmpty { snapshotActiveBenchmarks() }
        if (benchmarks.isEmpty()) {
            val label = route.summaryRoad.takeIf { it.isNotBlank() }?.let { "Laluan Anda ($it)" } ?: "Laluan Dipandu"
            return Triple(false, label, emptyList())
        }

        var matchedSlotTitle: String? = null
        val comparisons = benchmarks.take(4).map { bm ->
            val matched = if (crumbs.size >= 4 && bm.sampledGeometry.size >= 2) {
                !detectIntentionalManualDetour(crumbs, bm.sampledGeometry)
            } else {
                bm.isInitiallySelected && abs(actualDistanceMeters - bm.distanceMeters) <= 380.0
            }
            val fullTitle = if (bm.summaryLabel.isNotBlank()) "${bm.slotCode} (${bm.summaryLabel})" else bm.slotCode
            if (matched && matchedSlotTitle == null) {
                matchedSlotTitle = fullTitle
            }
            RouteComparisonEntry(
                label = fullTitle,
                benchmarkDurationSeconds = bm.estimatedDurationSeconds,
                benchmarkDistanceMeters = bm.distanceMeters,
                savedDurationSeconds = bm.estimatedDurationSeconds - actualDurationSeconds,
                deltaDistanceMeters = actualDistanceMeters - bm.distanceMeters,
                matchedDriverPath = matched,
            )
        }

        val usedManual = matchedSlotTitle == null
        val chosenLabel = if (usedManual) {
            val viaRoad = route.summaryRoad.takeIf { it.isNotBlank() }
            if (viaRoad != null) "Laluan Manual Anda ($viaRoad)" else "Laluan Manual Anda"
        } else {
            matchedSlotTitle ?: "Laluan Cadangan"
        }
        return Triple(usedManual, chosenLabel, comparisons)
    }

    fun finalizeAndLearnDriveSession(context: Context, activeRoute: RoutePlan?): Boolean {
        val orig: RoutePoint
        val dest: NavigationDestination
        val crumbs: List<RoutePoint>
        val benchmarks: List<SuggestedRouteBenchmark>
        synchronized(activeBreadcrumbs) {
            orig = activeSessionOrigin ?: activeRoute?.geometry?.firstOrNull() ?: return false
            dest = activeSessionDest ?: activeRoute?.let {
                NavigationDestination(it.destinationName, it.destination.latitude, it.destination.longitude)
            } ?: return false
            crumbs = activeBreadcrumbs.toList()
            benchmarks = activeSessionBenchmarks
            activeBreadcrumbs.clear()
        }

        FavouritePlacesRepository.incrementVisitIfSaved(context, dest.latitude, dest.longitude)
        val isRoutinePlace = FavouritePlacesRepository.isRoutineOrFavouriteDestination(context, dest.latitude, dest.longitude)
        val destPt = RoutePoint(dest.latitude, dest.longitude)
        val existingMatch = findMatchingCorridor(context, orig, destPt, includeUnqualified = true)

        val isManualCustomDetour = if (crumbs.size >= 4 && benchmarks.isNotEmpty()) {
            benchmarks.all { bm ->
                bm.sampledGeometry.size < 2 || detectIntentionalManualDetour(crumbs, bm.sampledGeometry)
            }
        } else false

        if (!isManualCustomDetour && !isRoutinePlace && existingMatch == null && activeRoute?.isHabitualRoutineRoute != true) {
            return false
        }

        val sourcePoly = if (crumbs.size >= 4) crumbs else activeRoute?.geometry.orEmpty()
        val sampledVia = extractRepresentativeViaWaypoints(orig, destPt, sourcePoly)
        if (sampledVia.isEmpty() && isManualCustomDetour && GeoMath.distanceMeters(orig, destPt) < 600.0) {
            return false
        }

        upsertCorridor(
            context = context,
            origin = orig,
            destination = destPt,
            destinationName = dest.name,
            viaWaypoints = sampledVia,
            summaryRoad = activeRoute?.summaryRoad.orEmpty(),
            lockExplicitly = activeRoute?.isHabitualRoutineRoute == true && existingMatch?.lockedByDriver == true,
            isManualCustom = isManualCustomDetour,
        )
        return true
    }

    fun lockPlanAsHabitualRoute(context: Context, origin: RoutePoint, plan: RoutePlan): SavedHabitualCorridor {
        val via = extractRepresentativeViaWaypoints(origin, plan.destination, plan.geometry)
        return upsertCorridor(
            context = context,
            origin = origin,
            destination = plan.destination,
            destinationName = plan.destinationName,
            viaWaypoints = via,
            summaryRoad = plan.summaryRoad,
            lockExplicitly = true,
            isManualCustom = true,
        )
    }

    fun clearHabitualForDestination(context: Context, origin: RoutePoint?, destination: RoutePoint) {
        val filtered = readAll(context).filterNot { c ->
            val destMatch = GeoMath.distanceMeters(c.destinationAnchor, destination) <= ANCHOR_MATCH_METERS
            val origMatch = origin == null || GeoMath.distanceMeters(c.originAnchor, origin) <= ANCHOR_MATCH_METERS
            destMatch && origMatch
        }
        saveAll(context, filtered)
    }

    fun findMatchingCorridor(
        context: Context,
        origin: RoutePoint,
        destination: RoutePoint,
        includeUnqualified: Boolean = false,
    ): SavedHabitualCorridor? {
        val bucketNow = currentTimeBucket()
        val legacyBucket = if (bucketNow == "PAGI") "PAGI" else "PETANG"
        val candidates = readAll(context).filter { c ->
            (includeUnqualified || c.isQualifiedHabitual) &&
                GeoMath.distanceMeters(c.originAnchor, origin) <= ANCHOR_MATCH_METERS &&
                GeoMath.distanceMeters(c.destinationAnchor, destination) <= ANCHOR_MATCH_METERS
        }
        if (candidates.isEmpty()) return null
        return candidates.sortedWith(
            compareByDescending<SavedHabitualCorridor> { it.lockedByDriver }
                .thenByDescending { it.timeBucket == bucketNow || it.timeBucket == "SEMUA" || it.timeBucket == legacyBucket }
                .thenByDescending { it.isManualCustomPattern }
                .thenByDescending { it.driveCount }
                .thenByDescending { it.updatedAtMs }
        ).firstOrNull()
    }

    fun buildHabitualBypassRoutePlan(
        corridor: SavedHabitualCorridor,
        liveOrigin: RoutePoint,
        destination: NavigationDestination,
        routingRepo: OsrmRoutingRepository,
    ): RoutePlan? {
        val activeVias = corridor.viaWaypoints.filter { wp ->
            GeoMath.distanceMeters(liveOrigin, wp) > 200.0 &&
                GeoMath.distanceMeters(wp, RoutePoint(destination.latitude, destination.longitude)) > 200.0
        }
        val waypoints = buildList {
            add(liveOrigin)
            addAll(activeVias)
            add(RoutePoint(destination.latitude, destination.longitude))
        }
        val raw = routingRepo.routeThroughWaypoints(waypoints, destination.name) ?: return null
        val modeTag = when {
            corridor.lockedByDriver -> "Corak Pilihan Anda"
            corridor.isManualCustomPattern -> "Corak Pilihan Anda (${corridor.driveCount}x)"
            else -> "Rutin Kebiasaan (${corridor.driveCount}x)"
        }
        return raw.copy(
            routeBadge = modeTag,
            summaryRoad = corridor.summaryRoad.ifBlank { raw.summaryRoad },
            isHabitualRoutineRoute = true,
            habitualCorridorId = corridor.corridorId,
            habitualViaWaypoints = activeVias,
            practicalityNote = "Dipelajari daripada corak laluan pilihan pemandu LaluMana?",
        )
    }

    fun extractRepresentativeViaWaypoints(
        origin: RoutePoint,
        destination: RoutePoint,
        geometry: List<RoutePoint>,
    ): List<RoutePoint> {
        if (geometry.size < 4) return emptyList()
        var totalLen = 0.0
        for (i in 1 until geometry.size) totalLen += GeoMath.distanceMeters(geometry[i - 1], geometry[i])
        if (totalLen < 750.0) return emptyList()

        val targetFractions = if (totalLen < 3_500.0) listOf(0.50) else listOf(0.25, 0.50, 0.75)
        val out = ArrayList<RoutePoint>(targetFractions.size)
        var acc = 0.0
        var fIdx = 0
        for (i in 1 until geometry.size) {
            if (fIdx >= targetFractions.size) break
            acc += GeoMath.distanceMeters(geometry[i - 1], geometry[i])
            if (acc / totalLen >= targetFractions[fIdx]) {
                val cand = geometry[i]
                if (GeoMath.distanceMeters(origin, cand) > 220.0 && GeoMath.distanceMeters(cand, destination) > 220.0) {
                    out.add(cand)
                }
                fIdx++
            }
        }
        return out
    }

    private fun upsertCorridor(
        context: Context,
        origin: RoutePoint,
        destination: RoutePoint,
        destinationName: String,
        viaWaypoints: List<RoutePoint>,
        summaryRoad: String,
        lockExplicitly: Boolean,
        isManualCustom: Boolean = false,
    ): SavedHabitualCorridor {
        val bucket = if (lockExplicitly) "SEMUA" else currentTimeBucket()
        val all = readAll(context).toMutableList()
        val now = System.currentTimeMillis()

        val idx = all.indexOfFirst { c ->
            GeoMath.distanceMeters(c.originAnchor, origin) <= ANCHOR_MATCH_METERS &&
                GeoMath.distanceMeters(c.destinationAnchor, destination) <= ANCHOR_MATCH_METERS &&
                (lockExplicitly || c.timeBucket == bucket || c.timeBucket == "SEMUA")
        }

        val saved = if (idx >= 0) {
            val old = all.removeAt(idx)
            old.copy(
                destinationName = destinationName.ifBlank { old.destinationName },
                timeBucket = if (lockExplicitly) "SEMUA" else old.timeBucket,
                viaWaypoints = if (viaWaypoints.isNotEmpty()) viaWaypoints else old.viaWaypoints,
                summaryRoad = summaryRoad.ifBlank { old.summaryRoad },
                driveCount = old.driveCount + 1,
                lockedByDriver = old.lockedByDriver || lockExplicitly,
                isManualCustomPattern = old.isManualCustomPattern || isManualCustom,
                updatedAtMs = now,
            )
        } else {
            SavedHabitualCorridor(
                corridorId = "hab_$now",
                destinationName = destinationName,
                originAnchor = origin,
                destinationAnchor = destination,
                timeBucket = bucket,
                viaWaypoints = viaWaypoints,
                summaryRoad = summaryRoad,
                driveCount = if (lockExplicitly) 2 else 1,
                lockedByDriver = lockExplicitly,
                isManualCustomPattern = isManualCustom,
                updatedAtMs = now,
            )
        }
        saveAll(context, (listOf(saved) + all).take(MAX_CORRIDORS))
        return saved
    }

    fun readAll(context: Context): List<SavedHabitualCorridor> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CORRIDORS, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val oLat = o.optDouble("oLat", Double.NaN)
                    val oLon = o.optDouble("oLon", Double.NaN)
                    val dLat = o.optDouble("dLat", Double.NaN)
                    val dLon = o.optDouble("dLon", Double.NaN)
                    if (!oLat.isFinite() || !oLon.isFinite() || !dLat.isFinite() || !dLon.isFinite()) continue
                    val viaArr = o.optJSONArray("vias")
                    val vias = buildList {
                        if (viaArr != null) {
                            for (j in 0 until viaArr.length()) {
                                val v = viaArr.optJSONObject(j) ?: continue
                                val vLa = v.optDouble("la", Double.NaN)
                                val vLo = v.optDouble("lo", Double.NaN)
                                if (vLa.isFinite() && vLo.isFinite()) add(RoutePoint(vLa, vLo))
                            }
                        }
                    }
                    add(
                        SavedHabitualCorridor(
                            corridorId = o.optString("id", "hab_$i"),
                            destinationName = o.optString("destName", "Destinasi Rutin"),
                            originAnchor = RoutePoint(oLat, oLon),
                            destinationAnchor = RoutePoint(dLat, dLon),
                            timeBucket = o.optString("bucket", "SEMUA"),
                            viaWaypoints = vias,
                            summaryRoad = o.optString("road", ""),
                            driveCount = o.optInt("count", 1),
                            lockedByDriver = o.optBoolean("locked", false),
                            isManualCustomPattern = o.optBoolean("manualCustom", false),
                            updatedAtMs = o.optLong("updatedMs", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun exportJsonArray(context: Context): JSONArray {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CORRIDORS, "[]")
        return runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
    }

    fun importJsonArray(context: Context, arr: JSONArray?) {
        if (arr == null) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CORRIDORS, arr.toString())
            .apply()
    }

    private fun saveAll(context: Context, list: List<SavedHabitualCorridor>) {
        val arr = JSONArray()
        for (c in list) {
            val viaArr = JSONArray()
            for (v in c.viaWaypoints) viaArr.put(JSONObject().put("la", v.latitude).put("lo", v.longitude))
            arr.put(
                JSONObject()
                    .put("id", c.corridorId)
                    .put("destName", c.destinationName)
                    .put("oLat", c.originAnchor.latitude)
                    .put("oLon", c.originAnchor.longitude)
                    .put("dLat", c.destinationAnchor.latitude)
                    .put("dLon", c.destinationAnchor.longitude)
                    .put("bucket", c.timeBucket)
                    .put("vias", viaArr)
                    .put("road", c.summaryRoad)
                    .put("count", c.driveCount)
                    .put("locked", c.lockedByDriver)
                    .put("manualCustom", c.isManualCustomPattern)
                    .put("updatedMs", c.updatedAtMs)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CORRIDORS, arr.toString())
            .apply()
    }
}
