package my.muslimmaps.navigation

import android.content.Context
import my.muslimmaps.places.FavouritePlacesRepository
import my.muslimmaps.prayer.PrayerScheduleHelper
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZonedDateTime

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
    val updatedAtMs: Long,
) {
    val isQualifiedHabitual: Boolean
        get() = lockedByDriver || driveCount >= 2
}

object HabitualRouteManager {
    const val PREFS_NAME = "lalumana_habitual_routes"
    private const val KEY_CORRIDORS = "habitual_corridors_json"
    private const val MAX_CORRIDORS = 80
    private const val ANCHOR_MATCH_METERS = 650.0

    @Volatile
    private var activeSessionOrigin: RoutePoint? = null
    @Volatile
    private var activeSessionDest: NavigationDestination? = null
    private val activeBreadcrumbs = ArrayList<RoutePoint>()

    fun currentTimeBucket(): String {
        val hour = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE).hour
        return if (hour in 5..13) "PAGI" else "PETANG"
    }

    fun startTrackingDriveSession(origin: RoutePoint?, destination: NavigationDestination) {
        synchronized(activeBreadcrumbs) {
            activeSessionOrigin = origin
            activeSessionDest = destination
            activeBreadcrumbs.clear()
            if (origin != null) activeBreadcrumbs.add(origin)
        }
    }

    fun onDriveBreadcrumbFix(point: RoutePoint) {
        synchronized(activeBreadcrumbs) {
            if (activeSessionOrigin == null) activeSessionOrigin = point
            val last = activeBreadcrumbs.lastOrNull()
            if (last == null || GeoMath.distanceMeters(last, point) >= 420.0) {
                if (activeBreadcrumbs.size < 180) activeBreadcrumbs.add(point)
            }
        }
    }

    fun finalizeAndLearnDriveSession(context: Context, activeRoute: RoutePlan?) {
        val orig: RoutePoint
        val dest: NavigationDestination
        val crumbs: List<RoutePoint>
        synchronized(activeBreadcrumbs) {
            orig = activeSessionOrigin ?: activeRoute?.geometry?.firstOrNull() ?: return
            dest = activeSessionDest ?: activeRoute?.let {
                NavigationDestination(it.destinationName, it.destination.latitude, it.destination.longitude)
            } ?: return
            crumbs = activeBreadcrumbs.toList()
            activeBreadcrumbs.clear()
        }

        FavouritePlacesRepository.incrementVisitIfSaved(context, dest.latitude, dest.longitude)
        val isRoutinePlace = FavouritePlacesRepository.isRoutineOrFavouriteDestination(context, dest.latitude, dest.longitude)
        val existingMatch = findMatchingCorridor(context, orig, RoutePoint(dest.latitude, dest.longitude), includeUnqualified = true)

        if (!isRoutinePlace && existingMatch == null && activeRoute?.isHabitualRoutineRoute != true) return

        val sourcePoly = if (crumbs.size >= 4) crumbs else activeRoute?.geometry.orEmpty()
        val sampledVia = extractRepresentativeViaWaypoints(orig, RoutePoint(dest.latitude, dest.longitude), sourcePoly)
        upsertCorridor(
            context = context,
            origin = orig,
            destination = RoutePoint(dest.latitude, dest.longitude),
            destinationName = dest.name,
            viaWaypoints = sampledVia,
            summaryRoad = activeRoute?.summaryRoad.orEmpty(),
            lockExplicitly = activeRoute?.isHabitualRoutineRoute == true,
        )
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
        val candidates = readAll(context).filter { c ->
            (includeUnqualified || c.isQualifiedHabitual) &&
                GeoMath.distanceMeters(c.originAnchor, origin) <= ANCHOR_MATCH_METERS &&
                GeoMath.distanceMeters(c.destinationAnchor, destination) <= ANCHOR_MATCH_METERS
        }
        if (candidates.isEmpty()) return null
        return candidates.sortedWith(
            compareByDescending<SavedHabitualCorridor> { it.lockedByDriver }
                .thenByDescending { it.timeBucket == bucketNow || it.timeBucket == "SEMUA" }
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
            GeoMath.distanceMeters(liveOrigin, wp) > 220.0 &&
                GeoMath.distanceMeters(wp, RoutePoint(destination.latitude, destination.longitude)) > 220.0
        }
        val waypoints = buildList {
            add(liveOrigin)
            addAll(activeVias)
            add(RoutePoint(destination.latitude, destination.longitude))
        }
        val raw = routingRepo.routeThroughWaypoints(waypoints, destination.name) ?: return null
        val modeTag = if (corridor.lockedByDriver) "Laluan Kebiasaan" else "Rutin Kebiasaan (${corridor.driveCount}x)"
        return raw.copy(
            routeBadge = modeTag,
            summaryRoad = corridor.summaryRoad.ifBlank { raw.summaryRoad },
            isHabitualRoutineRoute = true,
            habitualCorridorId = corridor.corridorId,
            habitualViaWaypoints = activeVias,
            practicalityNote = "Memintas profil algoritma ikut jalan kebiasaan pemandu",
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
        if (totalLen < 900.0) return emptyList()

        val targetFractions = if (totalLen < 4_000.0) listOf(0.50) else listOf(0.26, 0.52, 0.78)
        val out = ArrayList<RoutePoint>(targetFractions.size)
        var acc = 0.0
        var fIdx = 0
        for (i in 1 until geometry.size) {
            if (fIdx >= targetFractions.size) break
            acc += GeoMath.distanceMeters(geometry[i - 1], geometry[i])
            if (acc / totalLen >= targetFractions[fIdx]) {
                val cand = geometry[i]
                if (GeoMath.distanceMeters(origin, cand) > 250.0 && GeoMath.distanceMeters(cand, destination) > 250.0) {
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
