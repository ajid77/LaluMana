// Tambahan pada enum class MapVisualTheme dalam RouteModels.kt:
enum class MapVisualTheme(
    val id: String,
    val titleMs: String,
    val shortBadge: String,
    val styleUrl: String,
    val isDark: Boolean,
) {
    AUTO_DAY_NIGHT(
        id = "AUTO_DAY_NIGHT",
        titleMs = "Auto Siang / Malam (Maghrib - Syuruk)",
        shortBadge = "Peta: Auto",
        styleUrl = "https://tiles.openfreemap.org/styles/positron",
        isDark = false,
    ),
    VELA_DAY(
        id = "VELA_DAY",
        titleMs = "OSM Cerah (Kontras Vela)",
        shortBadge = "Peta: Cerah",
        styleUrl = "https://tiles.openfreemap.org/styles/positron",
        isDark = false,
    ),
    VELA_NIGHT(
        id = "VELA_NIGHT",
        titleMs = "OSM Malam (Gelap Vela)",
        shortBadge = "Peta: Malam",
        styleUrl = "https://tiles.openfreemap.org/styles/dark",
        isDark = true,
    ),
    LIBERTY_3D(
        id = "LIBERTY_3D",
        titleMs = "OSM Klasik 3D (Liberty)",
        shortBadge = "Peta: 3D",
        styleUrl = "https://tiles.openfreemap.org/styles/liberty",
        isDark = false,
    );

    fun resolveEffectiveTheme(isNightNow: Boolean): MapVisualTheme = when (this) {
        AUTO_DAY_NIGHT -> if (isNightNow) VELA_NIGHT else VELA_DAY
        else -> this
    }

    fun nextTheme(): MapVisualTheme = when (this) {
        AUTO_DAY_NIGHT -> VELA_DAY
        VELA_DAY -> VELA_NIGHT
        VELA_NIGHT -> LIBERTY_3D
        LIBERTY_3D -> AUTO_DAY_NIGHT
    }

    companion object {
        fun fromId(id: String?): MapVisualTheme =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO_DAY_NIGHT
    }
}

// Model Benchmark Cadangan & Perbandingan Sinopsis v3.5.0:
data class SuggestedRouteBenchmark(
    val slotCode: String,               // "Route A", "Route B", "Route C"...
    val summaryLabel: String,           // cth. "MEX", "Sg Besi", "Elak Tol"
    val estimatedDurationSeconds: Long,
    val distanceMeters: Double,
    val isInitiallySelected: Boolean,
    val sampledGeometry: List<RoutePoint> = emptyList(),
)

data class RouteComparisonEntry(
    val label: String,                  // cth. "Route A (MEX)"
    val benchmarkDurationSeconds: Long,
    val benchmarkDistanceMeters: Double,
    val savedDurationSeconds: Long,     // Positif = pemandu jimat masa; Negatif = lebih perlahan
    val deltaDistanceMeters: Double,    // Negatif = pemandu lebih dekat; Positif = lebih jauh
    val matchedDriverPath: Boolean = false,
)

data class TripSynopsisReport(
    val destinationName: String,
    val totalDistanceMeters: Double,
    val movingDurationSeconds: Long,
    val totalElapsedSeconds: Long,
    val averageSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val zeroSpeedStopsOverOneMinCount: Int,
    val speedLimitExceedCount: Int = 0,
    val worstOverspeedSummary: String? = null,
    val incidentCountsByTitle: Map<String, Int>,
    val usedManualCustomPattern: Boolean = false,
    val patternLearned: Boolean = false,
    val chosenRouteLabel: String = "Laluan Dipandu",
    val routeComparisons: List<RouteComparisonEntry> = emptyList(),
)