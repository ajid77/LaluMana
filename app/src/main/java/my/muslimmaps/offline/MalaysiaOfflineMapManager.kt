package my.muslimmaps.offline

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.MapVisualTheme
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.places.SearchPrecisionRanker
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class MalaysiaOfflineRegionPreset(
    val id: String,
    val titleMs: String,
    val subtitleMs: String,
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double,
    val minZoom: Double = 7.0,
    val maxZoom: Double = 14.2,
)

data class DownloadedOfflinePackInfo(
    val regionId: Long,
    val presetId: String,
    val title: String,
    val completedBytes: Long,
    val isComplete: Boolean,
)

object MalaysiaOfflineMapManager {
    private const val MOSQUE_DB_FILENAME = "offline_malaysia_worship_places.json"
    private const val PREFS_OFFLINE = "lalumana_offline_osm"
    private const val KEY_SYNCED_COUNT = "synced_mosque_count"
    private const val KEY_LAST_SYNC_MS = "last_mosque_sync_ms"

    private val OVERPASS_MIRRORS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
    )

    @Volatile
    private var memoryMosqueCache: List<NearbyPrayerPlace>? = null

    val presets: List<MalaysiaOfflineRegionPreset> = listOf(
        MalaysiaOfflineRegionPreset(
            id = "KLANG_VALLEY_SELANGOR",
            titleMs = "Lembah Klang, Putrajaya, KL & Selangor",
            subtitleMs = "Putrajaya, Cyberjaya, Banting, KLIA, Shah Alam, PJ, KL, Kajang, Klang",
            minLat = 2.58,
            minLon = 101.10,
            maxLat = 3.82,
            maxLon = 101.98,
            minZoom = 8.0,
            maxZoom = 14.5,
        ),
        MalaysiaOfflineRegionPreset(
            id = "SOUTH_NS_MELAKA_JOHOR",
            titleMs = "Zon Selatan (N. Sembilan, Melaka & Johor)",
            subtitleMs = "Nilai, Seremban, Melaka, Muar, Batu Pahat, Kluang, Johor Bahru",
            minLat = 1.25,
            minLon = 101.70,
            maxLat = 2.95,
            maxLon = 104.25,
            minZoom = 7.5,
            maxZoom = 13.8,
        ),
        MalaysiaOfflineRegionPreset(
            id = "NORTH_PERAK_PENANG_KEDAH_PERLIS",
            titleMs = "Zon Utara (Perak, P. Pinang, Kedah & Perlis)",
            subtitleMs = "Tanjung Malim, Ipoh, Taiping, Butterworth, George Town, Alor Setar, Kangar",
            minLat = 3.65,
            minLon = 99.70,
            maxLat = 6.72,
            maxLon = 101.65,
            minZoom = 7.5,
            maxZoom = 13.8,
        ),
        MalaysiaOfflineRegionPreset(
            id = "EAST_COAST_PAHANG_TRG_KELANTAN",
            titleMs = "Pantai Timur (Pahang, Terengganu & Kelantan)",
            subtitleMs = "Bentong, Temerloh, Kuantan, Kemaman, K. Terengganu, Gua Musang, Kota Bharu",
            minLat = 2.65,
            minLon = 101.65,
            maxLat = 6.26,
            maxLon = 103.70,
            minZoom = 7.5,
            maxZoom = 13.6,
        ),
        MalaysiaOfflineRegionPreset(
            id = "BORNEO_SABAH_SARAWAK_LABUAN",
            titleMs = "Sabah, Sarawak & W.P. Labuan (Utama)",
            subtitleMs = "Kuching, Sibu, Bintulu, Miri, Labuan, Kota Kinabalu, Sandakan, Tawau",
            minLat = 1.05,
            minLon = 109.60,
            maxLat = 7.05,
            maxLon = 119.30,
            minZoom = 6.5,
            maxZoom = 12.8,
        ),
    )

    fun buildCurrentGpsRadiusPreset(lat: Double, lon: Double, radiusKm: Double = 35.0): MalaysiaOfflineRegionPreset {
        val dLat = radiusKm / 111.0
        val dLon = radiusKm / (111.0 * kotlin.math.cos(Math.toRadians(lat)).coerceAtLeast(0.3))
        return MalaysiaOfflineRegionPreset(
            id = String.format(Locale.US, "GPS_AREA_%.2f_%.2f", lat, lon),
            titleMs = "Sekitar Lokasi GPS Semasa (${radiusKm.toInt()} km)",
            subtitleMs = "Jubin jalan terperinci + semua Masjid & Surau sekitar anda",
            minLat = lat - dLat,
            minLon = lon - dLon,
            maxLat = lat + dLat,
            maxLon = lon + dLon,
            minZoom = 9.0,
            maxZoom = 15.2,
        )
    }

    fun readOfflineMosqueCount(context: Context): Int = loadOfflineMosques(context).size

    fun listDownloadedMapPacks(
        context: Context,
        onResult: (List<DownloadedOfflinePackInfo>) -> Unit,
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        runCatching {
            MapLibre.getInstance(context.applicationContext)
            val mgr = OfflineManager.getInstance(context.applicationContext)
            mgr.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val regs = offlineRegions.orEmpty()
                    if (regs.isEmpty()) {
                        mainHandler.post { onResult(emptyList()) }
                        return
                    }
                    val collected = ArrayList<DownloadedOfflinePackInfo>(regs.size)
                    var remaining = regs.size
                    for (reg in regs) {
                        val metaJson = runCatching { JSONObject(String(reg.metadata, Charsets.UTF_8)) }.getOrNull()
                        val presetId = metaJson?.optString("presetId").orEmpty()
                        val title = metaJson?.optString("title").orEmpty().ifBlank { "Pek Peta OSM #${reg.id}" }
                        reg.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                            override fun onStatus(status: OfflineRegionStatus?) {
                                collected += DownloadedOfflinePackInfo(
                                    regionId = reg.id,
                                    presetId = presetId,
                                    title = title,
                                    completedBytes = status?.completedResourceSize ?: 0L,
                                    isComplete = status?.isComplete == true,
                                )
                                remaining--
                                if (remaining <= 0) mainHandler.post { onResult(collected.sortedBy { it.title }) }
                            }

                            override fun onError(error: String?) {
                                remaining--
                                if (remaining <= 0) mainHandler.post { onResult(collected.sortedBy { it.title }) }
                            }
                        })
                    }
                }

                override fun onError(error: String) {
                    mainHandler.post { onResult(emptyList()) }
                }
            })
        }.onFailure {
            mainHandler.post { onResult(emptyList()) }
        }
    }

    fun downloadOfflineRegionAndMosques(
        context: Context,
        preset: MalaysiaOfflineRegionPreset,
        theme: MapVisualTheme,
        onProgress: (percent: Int, statusText: String) -> Unit,
        onFinished: (Boolean, String) -> Unit,
    ) {
        val appCtx = context.applicationContext
        val mainHandler = Handler(Looper.getMainLooper())
        runCatching {
            MapLibre.getInstance(appCtx)
            val mgr = OfflineManager.getInstance(appCtx)
            mgr.setOfflineMapboxTileCountLimit(180_000L)
            mgr.setMaximumAmbientCacheSize(220L * 1024L * 1024L, null)

            val bounds = LatLngBounds.from(preset.maxLat, preset.maxLon, preset.minLat, preset.minLon)
            val pixelRatio = appCtx.resources.displayMetrics.density.coerceIn(1.0f, 2.2f)
            val effectiveStyleUrl = if (theme.isSatellite) MapVisualTheme.VELA_DAY.styleUrl else theme.styleUrl
            val definition = OfflineTilePyramidRegionDefinition(
                effectiveStyleUrl,
                bounds,
                preset.minZoom,
                preset.maxZoom,
                pixelRatio,
                false,
            )
            val metadata = JSONObject()
                .put("presetId", preset.id)
                .put("title", preset.titleMs)
                .put("createdAt", System.currentTimeMillis())
                .toString()
                .toByteArray(Charsets.UTF_8)

            onProgress(3, "Menyediakan pek jubin OpenStreetMap (${preset.titleMs})...")
            mgr.createOfflineRegion(definition, metadata, object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                        override fun onStatusChanged(status: OfflineRegionStatus) {
                            val req = status.requiredResourceCount.coerceAtLeast(1L)
                            val done = status.completedResourceCount
                            val pct = ((done.toDouble() / req.toDouble()) * 88.0).toInt().coerceIn(4, 90)
                            val mb = status.completedResourceSize / (1024.0 * 1024.0)
                            mainHandler.post {
                                onProgress(pct, String.format(Locale.US, "Memuat turun peta OSM: %d%% (%.1f MB)", pct, mb))
                            }
                            if (status.isComplete) {
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                offlineRegion.setObserver(null)
                                Thread {
                                    mainHandler.post {
                                        onProgress(93, "Menyegerak pangkalan data penuh Masjid & Surau OSM...")
                                    }
                                    val syncedCount = runCatching {
                                        syncMuslimPlacesInBoundingBoxBlocking(
                                            context = appCtx,
                                            minLat = preset.minLat,
                                            minLon = preset.minLon,
                                            maxLat = preset.maxLat,
                                            maxLon = preset.maxLon,
                                        )
                                    }.getOrDefault(readOfflineMosqueCount(appCtx))
                                    mainHandler.post {
                                        onProgress(100, "Selesai!")
                                        onFinished(
                                            true,
                                            "Pek Offline '${preset.titleMs}' siap disimpan! ($syncedCount Masjid/Surau/Musolla tersedia secara offline).",
                                        )
                                    }
                                }.start()
                            }
                        }

                        override fun onError(error: OfflineRegionError) {
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            mainHandler.post { onFinished(false, "Ralat jubin peta: ${error.message}") }
                        }

                        override fun mapboxTileCountLimitExceeded(limit: Long) {
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            mainHandler.post { onFinished(false, "Had jubin peta offline dicapai ($limit jubin).") }
                        }
                    })
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }

                override fun onError(error: String) {
                    mainHandler.post { onFinished(false, "Gagal mencipta pek peta offline: $error") }
                }
            })
        }.onFailure { err ->
            mainHandler.post { onFinished(false, "Ralat enjin peta offline: ${err.localizedMessage ?: "Tidak diketahui"}") }
        }
    }

    fun deleteOfflinePack(
        context: Context,
        regionId: Long,
        onComplete: () -> Unit,
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        runCatching {
            val mgr = OfflineManager.getInstance(context.applicationContext)
            mgr.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val target = offlineRegions?.firstOrNull { it.id == regionId }
                    if (target == null) {
                        mainHandler.post { onComplete() }
                        return
                    }
                    target.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                        override fun onDelete() { mainHandler.post { onComplete() } }
                        override fun onError(error: String) { mainHandler.post { onComplete() } }
                    })
                }
                override fun onError(error: String) { mainHandler.post { onComplete() } }
            })
        }.onFailure { mainHandler.post { onComplete() } }
    }

    suspend fun syncOfflineMuslimPlacesForArea(
        context: Context,
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
    ): Int = withContext(Dispatchers.IO) {
        syncMuslimPlacesInBoundingBoxBlocking(context.applicationContext, minLat, minLon, maxLat, maxLon)
    }

    private fun syncMuslimPlacesInBoundingBoxBlocking(
        context: Context,
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
    ): Int {
        val midLat = (minLat + maxLat) / 2.0
        val midLon = (minLon + maxLon) / 2.0
        val halfLat = ((maxLat - minLat) / 2.0).coerceAtMost(0.85)
        val halfLon = ((maxLon - minLon) / 2.0).coerceAtMost(0.85)
        val bbox = String.format(Locale.US, "%.4f,%.4f,%.4f,%.4f", midLat - halfLat, midLon - halfLon, midLat + halfLat, midLon + halfLon)
        val query = """
            [out:json][timeout:32];
            (
              nwr["amenity"="place_of_worship"]["religion"~"^(muslim|islam)$",i]($bbox);
              nwr["building"~"^(mosque|masjid|surau|musolla|musholla|musola|balaisah)$",i]($bbox);
              nwr["amenity"="prayer_room"]($bbox);
              nwr["amenity"="place_of_worship"]["name"~"(masjid|surau|musolla|musholla|musola|balaisah|madrasah|al-|ar-)",i]($bbox);
              nwr["name"~"^(masjid|surau|musolla|musholla|musola|balaisah) ",i]($bbox);
            );
            out center tags;
        """.trimIndent()

        var downloaded: List<NearbyPrayerPlace> = emptyList()
        for (mirror in OVERPASS_MIRRORS) {
            val attempt = runCatching {
                val conn = (URL(mirror).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12_000
                    readTimeout = 32_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "LaluMana/4.0.0 Android OfflineSync")
                }
                try {
                    val body = "data=" + URLEncoder.encode(query, "UTF-8")
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                    parseOverpassWorshipPlaces(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            if (!attempt.isNullOrEmpty()) {
                downloaded = attempt
                break
            }
        }
        if (downloaded.isNotEmpty()) mergeAndPersistOfflineMosques(context, downloaded)
        return loadOfflineMosques(context).size
    }

    fun mergeAndPersistOfflineMosques(context: Context, fresh: List<NearbyPrayerPlace>) {
        if (fresh.isEmpty()) return
        synchronized(this) {
            val current = loadOfflineMosques(context)
            val byId = LinkedHashMap<String, NearbyPrayerPlace>(current.size + fresh.size)
            for (p in current) byId[p.id] = p
            for (p in fresh) byId[p.id] = p
            val merged = byId.values.toList()
            memoryMosqueCache = merged

            val arr = JSONArray()
            for (item in merged) {
                arr.put(JSONObject().put("id", item.id).put("n", item.name).put("la", item.latitude).put("lo", item.longitude))
            }
            val file = File(context.applicationContext.filesDir, MOSQUE_DB_FILENAME)
            runCatching {
                file.writeText(arr.toString(), Charsets.UTF_8)
                context.applicationContext.getSharedPreferences(PREFS_OFFLINE, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_SYNCED_COUNT, merged.size)
                    .putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis())
                    .apply()
            }
        }
    }

    fun loadOfflineMosques(context: Context): List<NearbyPrayerPlace> {
        memoryMosqueCache?.let { return it }
        synchronized(this) {
            memoryMosqueCache?.let { return it }
            val file = File(context.applicationContext.filesDir, MOSQUE_DB_FILENAME)
            val parsedFromDisk = if (file.exists()) {
                runCatching {
                    val arr = JSONArray(file.readText(Charsets.UTF_8))
                    buildList(arr.length()) {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val name = o.optString("n").trim()
                            val lat = o.optDouble("la", Double.NaN)
                            val lon = o.optDouble("lo", Double.NaN)
                            if (name.isNotEmpty() && lat.isFinite() && lon.isFinite()) {
                                add(NearbyPrayerPlace(o.optString("id").ifBlank { "offm_$i" }, name, lat, lon, 0))
                            }
                        }
                    }
                }.getOrDefault(emptyList())
            } else emptyList()
            val combined = (parsedFromDisk + builtInSeedMosques).distinctBy { "${it.name.lowercase(Locale.US)}|${(it.latitude * 1000).toInt()}" }
            memoryMosqueCache = combined
            return combined
        }
    }

    fun searchOfflineMosquesByText(
        context: Context,
        query: String,
        origin: RoutePoint?,
        limit: Int = 12,
    ): List<NearbyPrayerPlace> {
        val q = query.trim().lowercase(Locale.US)
        if (q.length < 2) return emptyList()
        val nonGenericTokens = SearchPrecisionRanker.tokenizeQuery(q)
            .filterNot { it in setOf("masjid", "surau", "musolla", "mosque", "berdekatan") }

        val allMosques = loadOfflineMosques(context).map { place ->
            val dist = origin?.let { GeoMath.distanceMeters(it, RoutePoint(place.latitude, place.longitude)).toInt() } ?: 0
            place.copy(distanceMeters = dist)
        }

        val candidates = if (nonGenericTokens.isEmpty()) {
            if (q.contains("masjid") || q.contains("surau") || q.contains("musolla")) allMosques else emptyList()
        } else {
            // Fokus padanan semua ATAU sebahagian kata kunci (cth. 2 patah perkataan), disusun mengikut jarak terdekat dahulu!
            allMosques.filter { place ->
                val nLow = place.name.lowercase(Locale.US)
                nLow.contains(q) || nonGenericTokens.any { tok -> nLow.contains(tok) }
            }
        }

        return SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
            items = candidates,
            origin = origin,
            rawQuery = if (nonGenericTokens.isEmpty()) "" else nonGenericTokens.joinToString(" "),
            extractTitle = { it.name },
            extractSubtitle = { "Masjid / Surau" },
            extractPoint = { RoutePoint(it.latitude, it.longitude) },
        ).take(limit)
    }

    fun findNearbyOfflineMosques(
        context: Context,
        lat: Double,
        lon: Double,
        radiusMeters: Int = 15_000,
        limit: Int = 28,
    ): List<NearbyPrayerPlace> {
        val center = RoutePoint(lat, lon)
        return loadOfflineMosques(context)
            .mapNotNull { place ->
                val d = GeoMath.distanceMeters(center, RoutePoint(place.latitude, place.longitude))
                if (d <= radiusMeters) place.copy(distanceMeters = d.toInt()) else null
            }
            .sortedBy { it.distanceMeters }
            .take(limit)
    }

    private fun parseOverpassWorshipPlaces(json: String): List<NearbyPrayerPlace> {
        val elements = JSONObject(json).optJSONArray("elements") ?: return emptyList()
        return buildList {
            for (i in 0 until elements.length()) {
                val el = elements.getJSONObject(i)
                val tags = el.optJSONObject("tags") ?: continue
                val center = el.optJSONObject("center")
                val lat = el.optDouble("lat", center?.optDouble("lat") ?: Double.NaN)
                val lon = el.optDouble("lon", center?.optDouble("lon") ?: Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                val religion = tags.optString("religion").lowercase(Locale.US)
                if (religion.isNotEmpty() && religion !in listOf("muslim", "islam")) continue
                val rawName = tags.optString("name:ms").takeIf(String::isNotBlank)
                    ?: tags.optString("name").takeIf(String::isNotBlank)
                    ?: tags.optString("alt_name").takeIf(String::isNotBlank)
                    ?: tags.optString("official_name").takeIf(String::isNotBlank)
                    ?: tags.optString("name:en").takeIf(String::isNotBlank)
                    ?: when {
                        tags.optString("amenity") == "prayer_room" -> "Surau / Bilik Solat"
                        tags.optString("building").contains("mosque", true) -> "Masjid"
                        else -> "Surau / Tempat Solat"
                    }
                add(NearbyPrayerPlace("${el.optString("type", "n")}/${el.optLong("id", i.toLong())}", rawName.trim(), lat, lon, 0))
            }
        }.distinctBy { it.id }
    }

    private val builtInSeedMosques: List<NearbyPrayerPlace> = listOf(
        NearbyPrayerPlace("seed/1", "Masjid Putra Putrajaya", 2.9360, 101.6894, 0),
        NearbyPrayerPlace("seed/2", "Masjid Tuanku Mizan Zainal Abidin (Masjid Besi), Putrajaya", 2.9221, 101.6806, 0),
        NearbyPrayerPlace("seed/3", "Masjid Mahmoodiah Presint 18, Putrajaya", 2.9219, 101.6986, 0),
        NearbyPrayerPlace("seed/4", "Surau Al-Munawwarah Presint 5R3, Putrajaya", 2.9016, 101.6762, 0),
        NearbyPrayerPlace("seed/5", "Surau Ar-Rahman Presint 16, Putrajaya", 2.9327, 101.7036, 0),
        NearbyPrayerPlace("seed/6", "Surau Al-Furqan Presint 11, Putrajaya", 2.9612, 101.6764, 0),
        NearbyPrayerPlace("seed/7", "Masjid Raja Haji Fisabilillah, Cyberjaya", 2.9323, 101.6485, 0),
        NearbyPrayerPlace("seed/8", "Masjid Cyberjaya 10", 2.9126, 101.6378, 0),
        NearbyPrayerPlace("seed/9", "Masjid Sultan Abdul Samad KLIA, Sepang", 2.7806, 101.6997, 0),
        NearbyPrayerPlace("seed/10", "Masjid Pekan Dengkil", 2.8602, 101.6786, 0),
        NearbyPrayerPlace("seed/11", "Masjid As-Syakirin Jenderam Hilir, Dengkil", 2.8891, 101.7192, 0),
        NearbyPrayerPlace("seed/12", "Masjid At-Taqwa Banting", 2.8152, 101.5050, 0),
        NearbyPrayerPlace("seed/13", "Masjid Sultan Alaeddin Kampung Bandar, Jugra, Banting", 2.8565, 101.4423, 0),
        NearbyPrayerPlace("seed/14", "Masjid Jamek As-Solihin Kanchong Darat, Banting", 2.7966, 101.4952, 0),
        NearbyPrayerPlace("seed/15", "Masjid Al-Hidayah Telok Panglima Garang", 2.9078, 101.4682, 0),
        NearbyPrayerPlace("seed/16", "Masjid Saujana Putra, Bandar Saujana Putra", 2.9482, 101.5801, 0),
        NearbyPrayerPlace("seed/17", "Masjid Al-Hasanah Bandar Baru Bangi", 2.9598, 101.7547, 0),
        NearbyPrayerPlace("seed/18", "Masjid Universiti Kebangsaan Malaysia (UKM), Bangi", 2.9278, 101.7800, 0),
        NearbyPrayerPlace("seed/19", "Masjid Jamek Pekan Kajang", 2.9927, 101.7867, 0),
        NearbyPrayerPlace("seed/20", "Masjid Universiti Putra Malaysia (UPM), Serdang", 3.0020, 101.7064, 0),
        NearbyPrayerPlace("seed/21", "Masjid As-Salam Puchong Perdana", 3.0079, 101.5956, 0),
        NearbyPrayerPlace("seed/22", "Masjid Darul Ehsan Subang Jaya (SS15)", 3.0785, 101.5882, 0),
        NearbyPrayerPlace("seed/23", "Masjid Sultan Salahuddin Abdul Aziz Shah (Masjid Biru), Shah Alam", 3.0786, 101.5206, 0),
        NearbyPrayerPlace("seed/24", "Masjid Tengku Ampuan Jemaah Bukit Jelutong, Shah Alam", 3.1059, 101.5356, 0),
        NearbyPrayerPlace("seed/25", "Masjid Diraja Sultan Suleiman, Klang", 3.0355, 101.4508, 0),
        NearbyPrayerPlace("seed/26", "Masjid Negara, Kuala Lumpur", 3.1419, 101.6917, 0),
        NearbyPrayerPlace("seed/27", "Masjid Wilayah Persekutuan, Kuala Lumpur", 3.1721, 101.6708, 0),
        NearbyPrayerPlace("seed/28", "Masjid Jamek Sultan Abdul Samad, Kuala Lumpur", 3.1489, 101.6957, 0),
        NearbyPrayerPlace("seed/29", "Masjid Asy-Syakirin KLCC, Kuala Lumpur", 3.1558, 101.7155, 0),
        NearbyPrayerPlace("seed/30", "Masjid Sultan Azlan Shah UIAM, Gombak", 3.2519, 101.7347, 0),
        NearbyPrayerPlace("seed/31", "Surau R&R Seremban (Arah Selatan), Lebuhraya PLUS", 2.7429, 101.8841, 0),
        NearbyPrayerPlace("seed/32", "Surau R&R Seremban (Arah Utara), Lebuhraya PLUS", 2.7453, 101.8832, 0),
        NearbyPrayerPlace("seed/33", "Masjid Negeri, Seremban, Negeri Sembilan", 2.7235, 101.9422, 0),
        NearbyPrayerPlace("seed/34", "Masjid Sri Sendayan, Negeri Sembilan", 2.6716, 101.8551, 0),
        NearbyPrayerPlace("seed/35", "Surau R&R Ayer Keroh (Arah Selatan), Lebuhraya PLUS", 2.3932, 102.1983, 0),
        NearbyPrayerPlace("seed/36", "Masjid Al-Azim (Masjid Negeri Melaka)", 2.2156, 102.2618, 0),
        NearbyPrayerPlace("seed/37", "Masjid Selat Melaka", 2.1789, 102.2490, 0),
        NearbyPrayerPlace("seed/38", "Surau R&R Pagoh (Arah Selatan), Lebuhraya PLUS", 2.1381, 102.7351, 0),
        NearbyPrayerPlace("seed/39", "Surau R&R Machap (Arah Selatan), Lebuhraya PLUS", 1.8880, 103.2612, 0),
        NearbyPrayerPlace("seed/40", "Masjid Sultan Abu Bakar, Johor Bahru", 1.4567, 103.7501, 0),
        NearbyPrayerPlace("seed/41", "Surau R&R Rawang (Arah Utara), Lebuhraya PLUS", 3.3292, 101.5516, 0),
        NearbyPrayerPlace("seed/42", "Surau R&R Tapah (Arah Utara), Lebuhraya PLUS", 4.1852, 101.2856, 0),
        NearbyPrayerPlace("seed/43", "Masjid Sultan Idris Shah II (Masjid Negeri Perak), Ipoh", 4.5966, 101.0762, 0),
        NearbyPrayerPlace("seed/44", "Masjid Ubudiah, Kuala Kangsar, Perak", 4.7641, 100.9508, 0),
        NearbyPrayerPlace("seed/45", "Surau R&R Gunung Semanggol, Lebuhraya PLUS", 4.9781, 100.6558, 0),
        NearbyPrayerPlace("seed/46", "Masjid Negeri Pulau Pinang, George Town", 5.4063, 100.3091, 0),
        NearbyPrayerPlace("seed/47", "Surau R&R Gurun (Arah Utara), Lebuhraya PLUS", 5.8071, 100.4878, 0),
        NearbyPrayerPlace("seed/48", "Masjid Zahir, Alor Setar, Kedah", 6.1204, 100.3652, 0),
        NearbyPrayerPlace("seed/49", "Masjid Al-Hussain (Masjid Terapung), Kuala Perlis", 6.3976, 100.1292, 0),
        NearbyPrayerPlace("seed/50", "Surau R&R Genting Sempah, Lebuhraya Karak", 3.3461, 101.7876, 0),
        NearbyPrayerPlace("seed/51", "Surau R&R Temerloh, Lebuhraya Pantai Timur (LPT1)", 3.4754, 102.3831, 0),
        NearbyPrayerPlace("seed/52", "Surau R&R Gambang, Lebuhraya Pantai Timur (LPT1)", 3.7196, 103.0566, 0),
        NearbyPrayerPlace("seed/53", "Masjid Negeri Sultan Ahmad 1, Kuantan, Pahang", 3.8078, 103.3262, 0),
        NearbyPrayerPlace("seed/54", "Masjid Abidin (Masjid Putih), Kuala Terengganu", 5.3340, 103.1378, 0),
        NearbyPrayerPlace("seed/55", "Masjid Kristal, Pulau Wan Man, Kuala Terengganu", 5.3223, 103.1206, 0),
        NearbyPrayerPlace("seed/56", "Masjid Muhammadi, Kota Bharu, Kelantan", 6.1322, 102.2356, 0),
        NearbyPrayerPlace("seed/57", "Masjid Jamek Negeri Sarawak, Petra Jaya, Kuching", 1.5831, 110.3418, 0),
        NearbyPrayerPlace("seed/58", "Masjid Bandaraya Kota Kinabalu, Sabah", 5.9958, 116.1076, 0),
        NearbyPrayerPlace("seed/59", "Masjid Jamek An-Nur, Wilayah Persekutuan Labuan", 5.2825, 115.2443, 0),
    )
}
