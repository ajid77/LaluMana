package my.muslimmaps

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.view.WindowManager
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.gms.location.*
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.muslimmaps.car.AndroidAutoCheckResult
import my.muslimmaps.car.CarAutoReadiness
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.DoaSettings
import my.muslimmaps.navigation.DoaTriggerMode
import my.muslimmaps.navigation.FamousMaleQari
import my.muslimmaps.navigation.GuidanceSnapshot
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.LiveTrafficGrade
import my.muslimmaps.navigation.NavAudioMode
import my.muslimmaps.navigation.MapTrafficPin
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.navigation.OpenMapPanel
import my.muslimmaps.navigation.OsrmRoutingRepository
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.analytics.TripAnalyticsJournal
import my.muslimmaps.backup.SettingsBackupManager
import my.muslimmaps.backup.SupabaseCloudBackupRepository
import my.muslimmaps.offline.MalaysiaOfflineMapManager
import my.muslimmaps.navigation.AppUiDarkMode
import my.muslimmaps.navigation.HabitualRouteManager
import my.muslimmaps.navigation.MapVisualTheme
import my.muslimmaps.navigation.UnplottedRoadLearner
import my.muslimmaps.report.SupabaseCommunityRoadRepository
import my.muslimmaps.navigation.MalaysiaRouteProfile
import my.muslimmaps.navigation.RoadSpeedLimitRepository
import my.muslimmaps.places.FavouriteCategory
import my.muslimmaps.places.FavouritePlaceEntry
import my.muslimmaps.places.FavouritePlacesRepository
import my.muslimmaps.places.GoogleHybridSearchEngine
import my.muslimmaps.places.MalaysiaOfflineGazetteer
import my.muslimmaps.places.PrivatePlaceCategory
import my.muslimmaps.places.PrivatePlaceEntry
import my.muslimmaps.places.PrivatePlacesRepository
import my.muslimmaps.places.QuickTagRepository
import my.muslimmaps.places.SearchHistoryRepository
import my.muslimmaps.places.SearchPrecisionRanker
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
import my.muslimmaps.ui.ApproachingSafetyAlertOverlayBanner
import my.muslimmaps.ui.ContributeOsmPrayerPoiDialog
import my.muslimmaps.ui.FavouritePlacesManagerDialog
import my.muslimmaps.ui.GitHubUpdatePromptDialog
import my.muslimmaps.ui.PrivatePlacesManagerDialog
import my.muslimmaps.ui.SafetyAlertVerificationOverlayCard
import my.muslimmaps.ui.ActiveSlowZoneOverlayPill
import my.muslimmaps.ui.JakimFullPrayerScheduleDialog
import my.muslimmaps.ui.LaluManaTheme
import my.muslimmaps.ui.MainScreenPrayerStatusPill
import my.muslimmaps.ui.NightVisibilityHelper
import my.muslimmaps.ui.SavePinDestinationTargetDialog
import my.muslimmaps.ui.SpeedLimitCorrectionDialog
import my.muslimmaps.ui.SuddenDeceleration500mOverlayBanner
import my.muslimmaps.ui.TempatKebiasaanMultiListDialog
import my.muslimmaps.update.GitHubReleaseInfo
import my.muslimmaps.update.GitHubReleaseUpdater
import my.muslimmaps.places.QuickTagSlot
import my.muslimmaps.places.SavedQuickTag
import my.muslimmaps.prayer.*
import my.muslimmaps.ui.ActiveNavBottomTelemetryBar
import my.muslimmaps.ui.ArrivalConfirmationOverlayCard
import my.muslimmaps.ui.CleanFramelessYellowTriangleAlert
import my.muslimmaps.ui.CreditsAttributionFooter
import my.muslimmaps.ui.IconicStreetQuoteText
import my.muslimmaps.ui.MapLayerAndRecenterFloatingButtons
import my.muslimmaps.ui.MiniThreeLineMenuButton
import my.muslimmaps.ui.OpenStreetMapBadgePill
import my.muslimmaps.ui.SpeedLimitAndKmhOverlayBadge
import my.muslimmaps.ui.SystematicMiniMenuDrawer
import my.muslimmaps.ui.QuickDestinationIconBoxOverlay
import my.muslimmaps.ui.ResizableMapBottomSheet
import my.muslimmaps.ui.ResizableTopSearchDropdownContainer
import my.muslimmaps.ui.SheetSnapPreset
import my.muslimmaps.ui.TripSynopsisFullModal
import my.muslimmaps.report.CommunityHazardRepository
import my.muslimmaps.report.CommunityRoadReport
import my.muslimmaps.report.SupabaseCommunityReportRepository
import my.muslimmaps.report.HazardSubOption
import my.muslimmaps.report.RoadHazardType
import my.muslimmaps.traffic.GoogleLiveTrafficRepository
import my.muslimmaps.qibla.QiblaCompassOverlay
import org.json.JSONArray
import org.json.JSONObject
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private val MALAYSIA_ZONE: ZoneId = PrayerScheduleHelper.MALAYSIA_ZONE
private val reverseAreaCache = ConcurrentHashMap<String, String>()

private data class PlaceSuggestion(
    val id: String,
    val title: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double? = null,
    val isMosque: Boolean = false,
    val osmType: String? = null,
    val osmId: Long? = null,
    val categoryLabel: String? = null,
    val fullAddress: String? = null,
    val openingHours: String? = null,
    val phone: String? = null,
    val website: String? = null,
)

private data class SelectedPlaceInfo(
    val title: String,
    val categoryLabel: String,
    val fullAddress: String,
    val latitude: Double,
    val longitude: Double,
    val osmType: String? = null,
    val osmId: Long? = null,
    val operatorOrBrand: String? = null,
    val facilitiesSummary: String? = null,
    val levelInfo: String? = null,
    val openingHours: String? = null,
    val phone: String? = null,
    val website: String? = null,
    val descriptionNote: String? = null,
    val loadingDetails: Boolean = false,
)

private data class PrayerInterceptForecast(
    val prayerName: String,
    val prayerClock: String,
    val prayerDateTime: ZonedDateTime?,
    val zoneCode: String,
    val minutesUntilPrayer: Long,
    val arrivesBeforePrayer: Boolean,
    val estimatedAreaLabel: String,
    val interceptPoint: RoutePoint,
    val nearbyMosques: List<NearbyPrayerPlace>,
    val loading: Boolean = false,
)

private object AppVectorIcons {
    val search: ImageVector by lazy {
        ImageVector.Builder(name = "Search", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(stroke = SolidColor(Color(0xFF49454F)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(15.5f, 14f)
                horizontalLineToRelative(-0.79f)
                lineToRelative(-0.28f, -0.27f)
                curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
                curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
                reflectiveCurveTo(3f, 5.91f, 3f, 9.5f)
                reflectiveCurveTo(5.91f, 16f, 9.5f, 16f)
                curveToRelative(1.61f, 0f, 3.09f, -0.59f, 4.23f, -1.57f)
                lineToRelative(0.27f, 0.28f)
                verticalLineToRelative(0.79f)
                lineToRelative(5f, 4.99f)
                lineTo(20.49f, 19f)
                lineToRelative(-4.99f, -5f)
                close()
            }
            .path(stroke = SolidColor(Color(0xFF49454F)), strokeLineWidth = 2f) {
                moveTo(9.5f, 14f)
                curveToRelative(-2.49f, 0f, -4.5f, -2.01f, -4.5f, -4.5f)
                reflectiveCurveTo(7.01f, 5f, 9.5f, 5f)
                reflectiveCurveTo(14f, 7.01f, 14f, 9.5f)
                reflectiveCurveTo(11.99f, 14f, 9.5f, 14f)
                close()
            }
            .build()
    }

    val backArrow: ImageVector by lazy {
        ImageVector.Builder(name = "Back", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(stroke = SolidColor(Color(0xFF1D1B20)), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(19f, 12f)
                lineTo(5f, 12f)
                moveTo(11f, 6f)
                lineTo(5f, 12f)
                lineTo(11f, 18f)
            }
            .build()
    }

    val closeX: ImageVector by lazy {
        ImageVector.Builder(name = "Close", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(stroke = SolidColor(Color(0xFF49454F)), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
            .build()
    }

    val mosque: ImageVector by lazy {
        ImageVector.Builder(name = "Mosque", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(fill = SolidColor(Color(0xFF065F46))) {
                moveTo(12f, 2.5f)
                lineTo(10.8f, 5.2f)
                curveTo(8.2f, 6.1f, 6.5f, 8.2f, 6.5f, 10.8f)
                verticalLineTo(12f)
                horizontalLineTo(17.5f)
                verticalLineTo(10.8f)
                curveTo(17.5f, 8.2f, 15.8f, 6.1f, 13.2f, 5.2f)
                close()
                moveTo(4f, 13f)
                horizontalLineTo(20f)
                verticalLineTo(20.5f)
                horizontalLineTo(4f)
                close()
                moveTo(20.5f, 5f)
                lineTo(19f, 8f)
                verticalLineTo(12f)
                horizontalLineTo(22f)
                verticalLineTo(8f)
                close()
            }
            .build()
    }

    val pin: ImageVector by lazy {
        ImageVector.Builder(name = "Pin", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(fill = SolidColor(Color(0xFFD32F2F))) {
                moveTo(12f, 2f)
                curveTo(8.13f, 2f, 5f, 5.13f, 5f, 9f)
                curveToRelative(0f, 5.25f, 7f, 13f, 7f, 13f)
                reflectiveCurveToRelative(7f, -7.75f, 7f, -13f)
                curveToRelative(0f, -3.87f, -3.13f, -7f, -7f, -7f)
                close()
            }
            .path(fill = SolidColor(Color.White)) {
                moveTo(12f, 11.5f)
                curveToRelative(-1.38f, 0f, -2.5f, -1.12f, -2.5f, -2.5f)
                reflectiveCurveToRelative(1.12f, -2.5f, 2.5f, -2.5f)
                reflectiveCurveToRelative(2.5f, 1.12f, 2.5f, 2.5f)
                reflectiveCurveToRelative(-1.12f, 2.5f, -2.5f, 2.5f)
                close()
            }
            .build()
    }

    val reportFlag: ImageVector by lazy {
        ImageVector.Builder(name = "Report", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(stroke = SolidColor(Color.White), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 4f)
                verticalLineTo(20f)
                moveTo(5f, 5f)
                horizontalLineTo(18f)
                lineTo(15.5f, 9.5f)
                lineTo(18f, 14f)
                horizontalLineTo(5f)
            }
            .build()
    }

    val volumeOn: ImageVector by lazy {
        ImageVector.Builder(name = "VolumeOn", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(fill = SolidColor(Color(0xFF1769AA))) {
                moveTo(4f, 9.5f)
                horizontalLineTo(8f)
                lineTo(13f, 5f)
                verticalLineTo(19f)
                lineTo(8f, 14.5f)
                horizontalLineTo(4f)
                close()
            }
            .path(stroke = SolidColor(Color(0xFF1769AA)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(16.5f, 8.5f)
                curveToRelative(1.3f, 1.8f, 1.3f, 5.2f, 0f, 7f)
                moveTo(19.5f, 6f)
                curveToRelative(2.1f, 3f, 2.1f, 9f, 0f, 12f)
            }
            .build()
    }

    val volumeAlertsOnly: ImageVector by lazy {
        ImageVector.Builder(name = "VolumeAlertsOnly", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(fill = SolidColor(Color(0xFFD97706))) {
                moveTo(4f, 9.5f)
                horizontalLineTo(8f)
                lineTo(13f, 5f)
                verticalLineTo(19f)
                lineTo(8f, 14.5f)
                horizontalLineTo(4f)
                close()
            }
            .path(stroke = SolidColor(Color(0xFFD97706)), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round) {
                moveTo(18f, 7f)
                lineTo(18f, 13f)
            }
            .path(fill = SolidColor(Color(0xFFD97706))) {
                moveTo(18f, 17.5f)
                curveToRelative(-0.83f, 0f, -1.5f, -0.67f, -1.5f, -1.5f)
                reflectiveCurveToRelative(0.67f, -1.5f, 1.5f, -1.5f)
                reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
                reflectiveCurveToRelative(-0.67f, 1.5f, -1.5f, 1.5f)
                close()
            }
            .build()
    }

    val volumeMuted: ImageVector by lazy {
        ImageVector.Builder(name = "VolumeMuted", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(fill = SolidColor(Color(0xFFC62828))) {
                moveTo(4f, 9.5f)
                horizontalLineTo(8f)
                lineTo(13f, 5f)
                verticalLineTo(19f)
                lineTo(8f, 14.5f)
                horizontalLineTo(4f)
                close()
            }
            .path(stroke = SolidColor(Color(0xFFC62828)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(16f, 9.5f)
                lineTo(21f, 14.5f)
                moveTo(21f, 9.5f)
                lineTo(16f, 14.5f)
            }
            .build()
    }

    fun audioIconFor(mode: NavAudioMode): ImageVector = when (mode) {
        NavAudioMode.FULL -> volumeOn
        NavAudioMode.ALERTS_ONLY -> volumeAlertsOnly
        NavAudioMode.SILENT -> volumeMuted
    }

    val moonStar: ImageVector by lazy {
        ImageVector.Builder(name = "MoonStar", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(fill = SolidColor(Color(0xFF065F46))) {
                moveTo(14.5f, 3.2f)
                curveTo(9.4f, 3.2f, 5.2f, 7.4f, 5.2f, 12.5f)
                curveTo(5.2f, 17.6f, 9.4f, 21.8f, 14.5f, 21.8f)
                curveTo(16.8f, 21.8f, 18.9f, 21.0f, 20.5f, 19.6f)
                curveTo(16.2f, 19.9f, 12.4f, 16.6f, 12.4f, 12.2f)
                curveTo(12.4f, 8.1f, 15.5f, 4.7f, 19.5f, 4.2f)
                curveTo(18.0f, 3.5f, 16.3f, 3.2f, 14.5f, 3.2f)
                close()
                moveTo(18.5f, 7.0f)
                lineTo(19.3f, 9.1f)
                lineTo(21.5f, 9.2f)
                lineTo(19.8f, 10.6f)
                lineTo(20.4f, 12.7f)
                lineTo(18.5f, 11.5f)
                lineTo(16.6f, 12.7f)
                lineTo(17.2f, 10.6f)
                lineTo(15.5f, 9.2f)
                lineTo(17.7f, 9.1f)
                close()
            }
            .build()
    }

    val clock: ImageVector by lazy {
        ImageVector.Builder(name = "Clock", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(
                stroke = SolidColor(Color(0xFF1F2937)),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3f)
                curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f)
                reflectiveCurveTo(7.03f, 21f, 12f, 21f)
                reflectiveCurveTo(21f, 16.97f, 21f, 12f)
                reflectiveCurveTo(16.97f, 3f, 12f, 3f)
                close()
                moveTo(12f, 7f)
                verticalLineTo(12f)
                lineTo(15.5f, 14.2f)
            }
            .build()
    }

    private fun buildTurnVector(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(
                stroke = SolidColor(Color(0xFF15803D)),
                strokeLineWidth = 2.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
            .build()

    val arrowStraight: ImageVector by lazy {
        buildTurnVector("ArrowStraight") {
            moveTo(12f, 20f)
            lineTo(12f, 4f)
            moveTo(6.5f, 9.5f)
            lineTo(12f, 4f)
            lineTo(17.5f, 9.5f)
        }
    }

    val arrowRight: ImageVector by lazy {
        buildTurnVector("ArrowRight") {
            moveTo(7f, 20f)
            lineTo(7f, 10f)
            lineTo(19f, 10f)
            moveTo(14f, 5f)
            lineTo(19f, 10f)
            lineTo(14f, 15f)
        }
    }

    val arrowSlightRight: ImageVector by lazy {
        buildTurnVector("ArrowSlightRight") {
            moveTo(8f, 20f)
            lineTo(8f, 13f)
            lineTo(17.5f, 5f)
            moveTo(11.5f, 5f)
            lineTo(17.5f, 5f)
            lineTo(17.5f, 11f)
        }
    }

    val arrowSharpRight: ImageVector by lazy {
        buildTurnVector("ArrowSharpRight") {
            moveTo(7f, 20f)
            lineTo(7f, 6f)
            lineTo(18f, 16.5f)
            moveTo(18f, 10.5f)
            lineTo(18f, 16.5f)
            lineTo(12f, 16.5f)
        }
    }

    val arrowLeft: ImageVector by lazy {
        buildTurnVector("ArrowLeft") {
            moveTo(17f, 20f)
            lineTo(17f, 10f)
            lineTo(5f, 10f)
            moveTo(10f, 5f)
            lineTo(5f, 10f)
            lineTo(10f, 15f)
        }
    }

    val arrowSlightLeft: ImageVector by lazy {
        buildTurnVector("ArrowSlightLeft") {
            moveTo(16f, 20f)
            lineTo(16f, 13f)
            lineTo(6.5f, 5f)
            moveTo(12.5f, 5f)
            lineTo(6.5f, 5f)
            lineTo(6.5f, 11f)
        }
    }

    val arrowSharpLeft: ImageVector by lazy {
        buildTurnVector("ArrowSharpLeft") {
            moveTo(17f, 20f)
            lineTo(17f, 6f)
            lineTo(6f, 16.5f)
            moveTo(6f, 10.5f)
            lineTo(6f, 16.5f)
            lineTo(12f, 16.5f)
        }
    }

    val arrowUTurn: ImageVector by lazy {
        buildTurnVector("ArrowUTurn") {
            // U-turn Malaysia (pemanduan kiri -> pusing balik ke sebelah kanan)
            moveTo(7f, 20f)
            lineTo(7f, 9f)
            curveTo(7f, 4.5f, 16.5f, 4.5f, 16.5f, 9f)
            lineTo(16.5f, 17.5f)
            moveTo(12.5f, 13.5f)
            lineTo(16.5f, 17.5f)
            lineTo(20.5f, 13.5f)
        }
    }

    val arrowRoundabout: ImageVector by lazy {
        buildTurnVector("ArrowRoundabout") {
            moveTo(12f, 21f)
            lineTo(12f, 16f)
            moveTo(17f, 11f)
            curveTo(17f, 8.24f, 14.76f, 6f, 12f, 6f)
            curveTo(9.24f, 6f, 7f, 8.24f, 7f, 11f)
            curveTo(7f, 13.76f, 9.24f, 16f, 12f, 16f)
            curveTo(14.76f, 16f, 17f, 13.76f, 17f, 11f)
            moveTo(12f, 6f)
            lineTo(12f, 2.5f)
            moveTo(9f, 5f)
            lineTo(12f, 2.5f)
            lineTo(15f, 5f)
        }
    }

    val arrowDestination: ImageVector by lazy {
        buildTurnVector("ArrowDestination") {
            moveTo(6f, 21f)
            lineTo(6f, 4f)
            lineTo(18f, 8f)
            lineTo(6f, 12.5f)
        }
    }

    fun maneuverArrowFor(maneuver: String?, instruction: String?): ImageVector {
        val m = maneuver.orEmpty().lowercase().trim()
        val inst = instruction.orEmpty().lowercase()
        return when {
            m == "uturn" || m == "u-turn" || inst.contains("u-turn") -> arrowUTurn
            m.contains("roundabout") || m.contains("rotary") || inst.contains("roundabout") -> arrowRoundabout
            m == "arrive" || m == "destination" || inst.startsWith("arrive") -> arrowDestination
            m == "sharp right" || inst.contains("sharp right") -> arrowSharpRight
            m == "slight right" || m == "off ramp right" || inst.contains("slight right") -> arrowSlightRight
            m == "right" || inst.contains("turn right") || inst.contains("exit right") -> arrowRight
            m == "sharp left" || inst.contains("sharp left") -> arrowSharpLeft
            m == "slight left" || m == "off ramp left" || m == "off ramp" || inst.contains("slight left") -> arrowSlightLeft
            m == "left" || inst.contains("turn left") || inst.contains("exit left") -> arrowLeft
            else -> arrowStraight
        }
    }
}

class MainActivity : ComponentActivity() {
    private var incomingGeoTarget by mutableStateOf<NavigationDestination?>(null)
    private var incomingGeoQuery by mutableStateOf<String?>(null)
    private var incomingSharedRawLink by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleGeoIntent(intent)
        setContent {
            var rootSnap by remember { mutableStateOf(GuidanceState.snapshot) }
            var zoneMaghribHm by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            var zoneSyurukHm by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            DisposableEffect(Unit) {
                val obs: (GuidanceSnapshot) -> Unit = { rootSnap = it }
                GuidanceState.observe(obs)
                onDispose { GuidanceState.remove(obs) }
            }
            val sysDark = isSystemInDarkTheme()
            val isDarkNow = NightVisibilityHelper.resolveIsDarkNow(
                mode = rootSnap.uiDarkMode,
                systemDark = sysDark,
                now = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE),
                maghribHourMinute = zoneMaghribHm,
                syurukHourMinute = zoneSyurukHm,
            )
            LaluManaTheme(darkTheme = isDarkNow) {
                LaluManaHome(
                    isDarkUiActive = isDarkNow,
                    onUpdateLocalNightBoundaries = { magHm, syuHm ->
                        zoneMaghribHm = magHm
                        zoneSyurukHm = syuHm
                        NightVisibilityHelper.updateCachedNightBoundaries(magHm, syuHm)
                    },
                    externalTarget = incomingGeoTarget,
                    externalQuery = incomingGeoQuery,
                    externalSharedMapText = incomingSharedRawLink,
                    onExternalConsumed = {
                        incomingGeoTarget = null
                        incomingGeoQuery = null
                        incomingSharedRawLink = null
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleGeoIntent(intent)
    }

    override fun onDestroy() {
        if (isFinishing && !GuidanceState.snapshot.active) {
            GuidanceState.resetAppSessionTimerOnExit()
        }
        super.onDestroy()
    }

    private fun handleGeoIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!sharedText.isNullOrBlank()) {
                incomingSharedRawLink = sharedText
                return
            }
        }
        val uri = intent.data ?: return
        val scheme = uri.scheme.orEmpty().lowercase(Locale.US)
        if (scheme == "geo") {
            parseGeoUri(uri)?.let { (dest, q) ->
                incomingGeoTarget = dest
                incomingGeoQuery = q
            }
        } else if (scheme in listOf("http", "https", "google.navigation")) {
            incomingSharedRawLink = uri.toString()
        }
    }
}

private fun parseGeoUri(uri: Uri): Pair<NavigationDestination?, String?>? {
    val ssp = uri.schemeSpecificPart ?: return null
    val coordsPart = ssp.substringBefore("?")
    val queryPart = ssp.substringAfter("?", "")
    val qParam = queryPart.split("&")
        .firstOrNull { it.startsWith("q=", ignoreCase = true) }
        ?.substringAfter("=")
        ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
        ?.trim()

    if (!qParam.isNullOrBlank()) {
        val label = qParam.substringAfter("(", "").substringBefore(")").trim()
        val coordCandidate = qParam.substringBefore("(").trim()
        val parts = coordCandidate.split(",")
        if (parts.size >= 2) {
            val lat = parts[0].trim().toDoubleOrNull()
            val lon = parts[1].trim().toDoubleOrNull()
            if (lat != null && lon != null && (lat != 0.0 || lon != 0.0)) {
                return NavigationDestination(label.ifBlank { "Lokasi Geo" }, lat, lon) to null
            }
        }
        return null to qParam
    }

    val latLon = coordsPart.split(",")
    if (latLon.size >= 2) {
        val lat = latLon[0].trim().toDoubleOrNull()
        val lon = latLon[1].trim().toDoubleOrNull()
        if (lat != null && lon != null && (lat != 0.0 || lon != 0.0)) {
            return NavigationDestination("Pin Geo", lat, lon) to null
        }
    }
    return null
}

@Composable
private fun LaluManaHome(
    isDarkUiActive: Boolean = false,
    onUpdateLocalNightBoundaries: (Pair<Int, Int>?, Pair<Int, Int>?) -> Unit = { _, _ -> },
    externalTarget: NavigationDestination? = null,
    externalQuery: String? = null,
    externalSharedMapText: String? = null,
    onExternalConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val localView = LocalView.current
    val owner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val zones = remember { JakimZoneCatalog.read(context) }
    val zoneResolver = remember { JakimZoneResolver(context) }
    val mosqueRepo = remember { NearbyPrayerPlacesRepository(context) }
    val prayerRepo = remember { JakimPrayerTimesRepository(context.applicationContext) }
    val routingRepo = remember { OsrmRoutingRepository() }
    val prefs = remember { context.getSharedPreferences("user_settings", Context.MODE_PRIVATE) }

    var permission by remember { mutableStateOf(hasLocation(context)) }
    var location by remember { mutableStateOf(lastLocation(context)) }
    var lastResolvedContextPoint by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var selectedZone by remember { mutableStateOf<JakimZone?>(null) }
    var mosqueList by remember { mutableStateOf<List<NearbyPrayerPlace>>(emptyList()) }
    var reports by remember { mutableStateOf<List<CommunityRoadReport>>(CommunityHazardRepository.readActiveReports(context)) }
    var selectedCommunityReport by remember { mutableStateOf<CommunityRoadReport?>(null) }
    var map by remember { mutableStateOf<GoogleMap?>(null) }

    var destination by remember { mutableStateOf<NavigationDestination?>(null) }
    var selectedPlaceInfo by remember { mutableStateOf<SelectedPlaceInfo?>(null) }
    var lastSearchResults by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var previewSilentRoute by remember { mutableStateOf<RoutePlan?>(null) }
    var baseDirectRoutes by remember { mutableStateOf<List<RoutePlan>>(emptyList()) }
    var journeyAdvice by remember { mutableStateOf<JourneyPrayerAdvice?>(null) }
    var prayerAdviceLoading by remember { mutableStateOf(false) }
    var livePrayerOverlay by remember { mutableStateOf<LivePrayerOverlayModel?>(null) }
    var currentPrayerSummary by remember { mutableStateOf<PrayerStatusSummary?>(null) }
    var showPrayerScheduleDialog by remember { mutableStateOf(false) }
    LaunchedEffect(currentPrayerSummary?.today?.maghrib, currentPrayerSummary?.today?.syuruk) {
        val day = currentPrayerSummary?.today ?: return@LaunchedEffect
        fun parseHm(clock: String): Pair<Int, Int>? {
            val parts = clock.trim().split(":")
            val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
            return h to m
        }
        onUpdateLocalNightBoundaries(parseHm(day.maghrib), parseHm(day.syuruk))
    }

    var musafirOptInEnabled by remember {
        mutableStateOf(MusafirTravelPrefs.isMusafirEnabled(context))
    }
    var musafirMode by remember {
        mutableStateOf(MusafirPrayerMode.fromId(prefs.getString("musafir_prayer_mode", MusafirPrayerMode.MUKIM_TAMAM.id)))
    }
    var musafirDistanceKm by remember {
        mutableIntStateOf(prefs.getInt("musafir_threshold_km", 81).coerceIn(40, 300))
    }
    var manualMusafirOverride by remember {
        mutableStateOf(prefs.getBoolean("manual_musafir_override", false))
    }
    var screenAlwaysOnEnabled by remember {
        mutableStateOf(prefs.getBoolean("screen_always_on", true))
    }
    var showMosqueIconUnderSearch by remember {
        mutableStateOf(prefs.getBoolean("show_nearby_mosque_icon_under_search", true))
    }
    var doaSettings by remember { mutableStateOf(DoaKenderaanManager.readSettings(context)) }
    var showMainHamburgerMenu by remember { mutableStateOf(false) }
    var showNavAudioMenu by remember { mutableStateOf(false) }
    var showAndroidAutoDialog by remember { mutableStateOf(false) }
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var isMapCameraDetached by remember { mutableStateOf(false) }
    var mapPanCollapseTrigger by remember { mutableIntStateOf(0) }
    var activeBottomSheetHeightDp by remember { mutableStateOf(98.dp) }
    var quickTags by remember { mutableStateOf(QuickTagRepository.readAll(context)) }
    var tempatKebiasaanList by remember { mutableStateOf(QuickTagRepository.readAllTempatKebiasaan(context)) }
    var showTempatKebiasaanDialog by remember { mutableStateOf(false) }
    var editingQuickTag by remember { mutableStateOf<SavedQuickTag?>(null) }
    var favouritePlaces by remember { mutableStateOf(FavouritePlacesRepository.readAll(context)) }
    var manualPinDropMode by remember { mutableStateOf(false) }
    var showSavePinTargetDialog by remember { mutableStateOf(false) }
    var verifiedUnplottedRoads by remember { mutableStateOf(UnplottedRoadLearner.loadAllVerifiedCommunityRoads(context)) }
    var showFavouritesDialog by remember { mutableStateOf(false) }
    var privatePlaces by remember { mutableStateOf(PrivatePlacesRepository.readAll(context)) }
    var showPrivatePinsOnMap by remember { mutableStateOf(PrivatePlacesRepository.isShowOnMapEnabled(context)) }
    var showPrivatePlacesDialog by remember { mutableStateOf(false) }
    var contributePoiTarget by remember { mutableStateOf<Triple<Double, Double, Pair<String, String>>?>(null) }
    var showSpeedLimitCorrectionDialog by remember { mutableStateOf(false) }
    var habitualRoutesVersion by remember { mutableIntStateOf(0) }

    var routeAlternatives by remember { mutableStateOf<List<RoutePlan>>(emptyList()) }
    var selectedRouteIndex by remember { mutableIntStateOf(0) }
    var route by remember { mutableStateOf<RoutePlan?>(GuidanceState.snapshot.route) }
    var routeLoading by remember { mutableStateOf(false) }
    var routeError by remember { mutableStateOf<String?>(null) }
    var navigating by remember { mutableStateOf(GuidanceState.snapshot.active) }
    var confirmEndNavDialog by remember { mutableStateOf(false) }
    var stepIndex by remember { mutableIntStateOf(GuidanceState.snapshot.stepIndex) }
    var guidanceSnapshot by remember { mutableStateOf(GuidanceState.snapshot) }

    var query by remember { mutableStateOf("") }
    var hasSubmittedFullSearch by remember { mutableStateOf(false) }
    var mosqueOnlyFilter by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var showSuggestions by remember { mutableStateOf(false) }
    var searchingSuggestions by remember { mutableStateOf(false) }
    var suppressSuggestionFetch by remember { mutableStateOf(false) }
    var availableGitHubRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { targetUri ->
        if (targetUri != null) {
            SettingsBackupManager.writeBackupToUri(context, targetUri)
                .onSuccess { msg -> message = msg }
                .onFailure { err -> message = "Gagal menyimpan backup: ${err.localizedMessage}" }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { sourceUri ->
        if (sourceUri != null) {
            SettingsBackupManager.restoreBackupFromUri(context, sourceUri)
                .onSuccess { msg ->
                    musafirOptInEnabled = MusafirTravelPrefs.isMusafirEnabled(context)
                    musafirMode = MusafirPrayerMode.fromId(prefs.getString("musafir_prayer_mode", MusafirPrayerMode.MUKIM_TAMAM.id))
                    musafirDistanceKm = prefs.getInt("musafir_threshold_km", 81).coerceIn(40, 300)
                    manualMusafirOverride = prefs.getBoolean("manual_musafir_override", false)
                    screenAlwaysOnEnabled = prefs.getBoolean("screen_always_on", true)
                    showMosqueIconUnderSearch = prefs.getBoolean("show_nearby_mosque_icon_under_search", true)
                    doaSettings = DoaKenderaanManager.readSettings(context)
                    quickTags = QuickTagRepository.readAll(context)
                    tempatKebiasaanList = QuickTagRepository.readAllTempatKebiasaan(context)
                    favouritePlaces = FavouritePlacesRepository.readAll(context)
                    privatePlaces = PrivatePlacesRepository.readAll(context)
                    verifiedUnplottedRoads = UnplottedRoadLearner.loadAllVerifiedCommunityRoads(context)
                    habitualRoutesVersion++
                    message = msg
                }
                .onFailure { err -> message = "Restore gagal: ${err.localizedMessage}" }
        }
    }

    LaunchedEffect(Unit) {
        if (GitHubReleaseUpdater.isAutoCheckEnabled(context)) {
            delay(2_200L)
            GitHubReleaseUpdater.checkLatestRelease().onSuccess { releaseInfo ->
                if (releaseInfo.isNewerThanInstalled && !GitHubReleaseUpdater.wasTagDismissed(context, releaseInfo.tagName)) {
                    availableGitHubRelease = releaseInfo
                }
            }
        }
    }
    var reportMenu by remember { mutableStateOf(false) }
    var droppedReportPoint by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var reportAnchorPoint by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var reportAnchorBearing by remember { mutableStateOf<Float?>(null) }
    var now by remember { mutableStateOf(ZonedDateTime.now(MALAYSIA_ZONE)) }
    val effectiveMapIsDark = remember(isDarkUiActive, guidanceSnapshot.mapTheme) {
        guidanceSnapshot.mapTheme.resolveEffectiveTheme(isDarkUiActive).isDark
    }

    val topMapPaddingPx = remember(density) { with(density) { 170.dp.toPx().toDouble() } }
    val previewBottomPaddingPx = remember(density) { with(density) { 215.dp.toPx().toDouble() } }

    fun focusMapOnPin(lat: Double, lon: Double, zoomLevel: Double = 16.5) {
        map?.setPadding(0, topMapPaddingPx.toInt(), 0, previewBottomPaddingPx.toInt())
        val pos = CameraPosition.Builder()
            .target(LatLng(lat, lon))
            .zoom(zoomLevel.toFloat())
            .tilt(0f)
            .bearing(0f)
            .build()
        map?.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 650, null)
    }

    fun returnToMainMenu() {
        showSuggestions = false
        focusManager.clearFocus()
        suppressSuggestionFetch = true
        query = ""
        mosqueOnlyFilter = false
        suggestions = emptyList()
        lastSearchResults = emptyList()
        destination = null
        selectedPlaceInfo = null
        previewSilentRoute = null
        baseDirectRoutes = emptyList()
        journeyAdvice = null
        prayerAdviceLoading = false
        livePrayerOverlay = null
        droppedReportPoint = null
        routeAlternatives = emptyList()
        selectedRouteIndex = 0
        route = null
        routeError = null
        routeLoading = false
        message = null
        location?.let { fix ->
            map?.setPadding(0, 0, 0, 0)
            val pos = CameraPosition.Builder()
                .target(LatLng(fix.latitude, fix.longitude))
                .zoom(15.2f)
                .tilt(0f)
                .bearing(0f)
                .build()
            map?.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 550, null)
        }
    }

    BackHandler(enabled = navigating) {
        confirmEndNavDialog = true
    }

    BackHandler(enabled = !navigating && (showSuggestions || destination != null)) {
        when {
            showSuggestions -> {
                showSuggestions = false
                focusManager.clearFocus()
            }
            routeAlternatives.isNotEmpty() -> {
                routeAlternatives = emptyList()
                baseDirectRoutes = emptyList()
                journeyAdvice = null
                selectedRouteIndex = 0
                route = null
                routeError = null
                message = null
                destination?.let { focusMapOnPin(it.latitude, it.longitude) }
            }
            destination != null -> {
                returnToMainMenu()
            }
        }
    }

    // Kekalkan skrin telefon menyala (ALWAYS ON) mengikut suis "Skrin sentiasa ON" dalam menu Tetapan
    DisposableEffect(navigating, screenAlwaysOnEnabled, localView) {
        val window = (context as? Activity)?.window
        val keepAwake = navigating && screenAlwaysOnEnabled
        if (keepAwake) {
            localView.keepScreenOn = true
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            localView.keepScreenOn = false
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            localView.keepScreenOn = false
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(navigating) {
        while (true) {
            now = ZonedDateTime.now(MALAYSIA_ZONE)
            delay(1_000L)
        }
    }

    DisposableEffect(Unit) {
        val observer: (GuidanceSnapshot) -> Unit = { state ->
            guidanceSnapshot = state
            navigating = state.active
            stepIndex = state.stepIndex
            if (state.active) {
                showSuggestions = false
            } else {
                confirmEndNavDialog = false
            }
            if (state.route != null) {
                route = state.route
                if (state.active) {
                    destination = NavigationDestination(
                        state.route.destinationName,
                        state.route.destination.latitude,
                        state.route.destination.longitude,
                    )
                    if (routeAlternatives.none { it === state.route }) {
                        routeAlternatives = listOf(state.route)
                        selectedRouteIndex = 0
                    }
                }
            }
        }
        GuidanceState.observe(observer)
        onDispose { GuidanceState.remove(observer) }
    }

    LaunchedEffect(reports) { CommunityHazardRepository.saveReports(context, reports) }
    LaunchedEffect(Unit) {
        MalaysiaOfflineMapManager.ensureAllMalaysiaMosquesSyncedInBackground(context)
        while (true) {
            SupabaseCommunityReportRepository.sync(context).onSuccess {
                reports = CommunityHazardRepository.readActiveReports(context)
            }
            SupabaseCommunityRoadRepository.sync(context).onSuccess { sharedRoads ->
                val merged = LinkedHashMap<String, my.muslimmaps.navigation.LearnedCommunityRoad>()
                (UnplottedRoadLearner.loadAllVerifiedCommunityRoads(context) + sharedRoads).forEach { road ->
                    val previous = merged[road.id]
                    merged[road.id] = when {
                        previous == null -> road
                        road.serverId != null -> road
                        else -> road.copy(serverId = previous.serverId, accessStatus = previous.accessStatus)
                    }
                }
                verifiedUnplottedRoads = merged.values.toList()
            }
            SupabaseCloudBackupRepository.scheduleAutoBackup(context, delayMs = 2_000L)
            delay(120_000L)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            reports = reports.filter { it.expiresAt > System.currentTimeMillis() }
        }
    }

    val requestPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permission = hasLocation(context)
    }

    LaunchedEffect(Unit) {
        val perms = buildList {
            if (!permission) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (perms.isNotEmpty()) requestPermission.launch(perms.toTypedArray())
    }

    LaunchedEffect(permission, owner, navigating) {
        if (!permission) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val client = LocationServices.getFusedLocationProviderClient(context)
            runCatching {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                    .addOnSuccessListener { fix ->
                        if (fix != null && (location == null || fix.time >= location!!.time)) location = fix
                    }
            }
            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let { location = it }
                }
            }
            val interval = if (navigating) 1000L else 3000L
            val minInterval = if (navigating) 500L else 1500L
            val minimumDistance = if (navigating) 0f else 5f
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, interval)
                .setMinUpdateIntervalMillis(minInterval)
                .setMinUpdateDistanceMeters(minimumDistance)
                .build()
            runCatching { client.requestLocationUpdates(req, callback, Looper.getMainLooper()) }
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                client.removeLocationUpdates(callback)
            }
        }
    }

    val activeLat = guidanceSnapshot.currentLocation?.latitude ?: location?.latitude
    val activeLon = guidanceSnapshot.currentLocation?.longitude ?: location?.longitude
    LaunchedEffect(activeLat, activeLon) {
        val lat = activeLat ?: return@LaunchedEffect
        val lon = activeLon ?: return@LaunchedEffect
        val lastPt = lastResolvedContextPoint
        val movedEnough = lastPt == null ||
            haversineMeters(RoutePoint(lastPt.first, lastPt.second), RoutePoint(lat, lon)) >= 500f

        if (!movedEnough && selectedZone != null) return@LaunchedEffect
        lastResolvedContextPoint = lat to lon

        val resolvedZone = withContext(Dispatchers.Default) {
            zoneResolver.findZone(lat, lon, zones)
        }
        if (resolvedZone != null) {
            selectedZone = resolvedZone
            prefs.edit().putBoolean("auto_jakim_zone", true).putString("jakim_zone", resolvedZone.code).apply()
        }
        runCatching {
            PrayerScheduleHelper.resolveForCoordinate(context, lat, lon)
        }.onSuccess { summary ->
            if (summary != null) currentPrayerSummary = summary
        }
        val fixForMosques = Location("active").apply {
            latitude = lat
            longitude = lon
        }
        runCatching { mosqueRepo.findNearby(fixForMosques) }.onSuccess { mosqueList = it }
    }

    // Kira waktu solat seterusnya & masjid berdekatan sepanjang laluan apabila navigasi dimulai (peka Jamak Takdim / Takhir / Qasar)
    val activePlanForForecast: RoutePlan? = if (navigating) route else null
    val minuteTick = now.toEpochSecond() / 60L
    LaunchedEffect(activeLat, activeLon, minuteTick) {
        val lat = activeLat ?: return@LaunchedEffect
        val lon = activeLon ?: return@LaunchedEffect
        runCatching { PrayerScheduleHelper.resolveForCoordinate(context, lat, lon) }
            .getOrNull()?.let { currentPrayerSummary = it }
    }
    val driverGridKey = remember(activeLat, activeLon) {
        if (activeLat != null && activeLon != null) {
            String.format(Locale.US, "%.2f,%.2f", activeLat, activeLon)
        } else ""
    }

    LaunchedEffect(
        navigating,
        activePlanForForecast,
        musafirMode,
        musafirOptInEnabled,
        musafirDistanceKm,
        manualMusafirOverride,
        driverGridKey,
        minuteTick,
    ) {
        val plan = activePlanForForecast
        if (!navigating || plan == null) {
            livePrayerOverlay = null
            return@LaunchedEffect
        }
        val dLat = activeLat ?: return@LaunchedEffect
        val dLon = activeLon ?: return@LaunchedEffect
        val driverPt = RoutePoint(dLat, dLon)

        val computed = runCatching {
            PrayerJourneyPlanner.evaluateLiveOverlay(
                driverPt = driverPt,
                plan = plan,
                liveRemainingSeconds = guidanceSnapshot.remainingDurationSeconds,
                selectedMode = musafirMode,
                manualMusafirOverride = manualMusafirOverride,
                musafirOptInForEligibleDistance = musafirOptInEnabled,
                musafirThresholdKm = musafirDistanceKm,
                now = now,
                zones = zones,
                zoneResolver = zoneResolver,
                prayerRepo = prayerRepo,
                mosqueRepo = mosqueRepo,
            )
        }.getOrNull()

        if (navigating && computed != null) {
            livePrayerOverlay = computed
        }
    }

    fun buildNearbyMosqueSuggestions(keyword: String): List<PlaceSuggestion> {
        val kw = keyword.trim()
        val originPt = location?.let { RoutePoint(it.latitude, it.longitude) }
        val nonGenericTokens = SearchPrecisionRanker.tokenizeQuery(kw)
            .filterNot { it in setOf("masjid", "surau", "musolla", "mosque", "berdekatan") }

        val candidates = if (nonGenericTokens.isEmpty()) {
            mosqueList
        } else {
            mosqueList.filter { place ->
                val nLow = place.name.lowercase(Locale.US)
                nLow.contains(kw.lowercase(Locale.US)) || nonGenericTokens.any { tok -> nLow.contains(tok) }
            }
        }

        val mapped = candidates.map { place ->
            val rawType = place.id.substringBefore("/", "").lowercase()
            val rawOsmId = place.id.substringAfter("/", "").toLongOrNull()
            val exactDistM = originPt?.let {
                haversineMeters(it, RoutePoint(place.latitude, place.longitude)).toDouble()
            } ?: place.distanceMeters.toDouble()
            PlaceSuggestion(
                id = "mosque_${place.id}",
                title = place.name,
                subtitle = "Masjid / Surau berdekatan",
                latitude = place.latitude,
                longitude = place.longitude,
                distanceMeters = exactDistM,
                isMosque = true,
                osmType = rawType.takeIf { it in listOf("node", "way", "relation") },
                osmId = rawOsmId,
                categoryLabel = "Masjid / Tempat Ibadat",
            )
        }
        return SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
            items = mapped,
            origin = originPt,
            rawQuery = nonGenericTokens.joinToString(" "),
            extractTitle = { it.title },
            extractSubtitle = { it.subtitle },
            extractCategory = { it.categoryLabel.orEmpty() },
            extractPoint = { RoutePoint(it.latitude, it.longitude) },
            maxRadiusMeters = 30_000.0,
        ).take(16)
    }

    // Carian v1.4.0:
    // - Semasa menaip pada keyboard (hasSubmittedFullSearch == false), HANYA tunjukkan Sejarah Carian Jalan
    //   sejurus 1 atau 2 aksara huruf ditaip tanpa sebarang pop-up luar yang mengganggu penaipan penuh!
    // - Carian penuh pilihan lokasi/jalan hanya dibuka selepas pengguna menekan butang Cari / Enter (submitDirectSearch).
    LaunchedEffect(query, mosqueOnlyFilter, mosqueList, hasSubmittedFullSearch) {
        if (suppressSuggestionFetch) return@LaunchedEffect
        val trimmed = query.trim()

        if (mosqueOnlyFilter) {
            val localMosques = buildNearbyMosqueSuggestions(trimmed)
            if (localMosques.isNotEmpty()) {
                suggestions = localMosques
                lastSearchResults = localMosques
                showSuggestions = true
            }

            if (trimmed.length >= 2) {
                delay(260)
                searchingSuggestions = true
                val searchTerm = if (trimmed.contains("masjid", ignoreCase = true) ||
                    trimmed.contains("surau", ignoreCase = true)
                ) trimmed else "masjid $trimmed"
                val remoteMosques = runCatching {
                    withContext(Dispatchers.IO) {
                        fetchAutocompleteSuggestions(searchTerm, location, maxRadiusMeters = 30_000.0).filter { it.isMosque }
                    }
                }.getOrDefault(emptyList())
                val originForMosq = location?.let { RoutePoint(it.latitude, it.longitude) }
                val merged = rankSuggestionsByNearestGeolocation(
                    mergeSuggestions(localMosques, remoteMosques),
                    originForMosq,
                    trimmed,
                    maxRadiusMeters = 30_000.0,
                )
                suggestions = merged
                if (merged.isNotEmpty()) lastSearchResults = merged
                showSuggestions = merged.isNotEmpty()
                searchingSuggestions = false
            } else {
                searchingSuggestions = false
                if (localMosques.isEmpty() && location != null) {
                    searchingSuggestions = true
                    val fetched = runCatching {
                        withContext(Dispatchers.IO) {
                            mosqueRepo.findNearby(location!!)
                        }
                    }.getOrDefault(emptyList())
                    if (fetched.isNotEmpty()) {
                        mosqueList = fetched
                        val mapped = buildNearbyMosqueSuggestions(trimmed)
                        suggestions = mapped
                        lastSearchResults = mapped
                        showSuggestions = mapped.isNotEmpty()
                    }
                    searchingSuggestions = false
                }
            }
            return@LaunchedEffect
        }

        if (trimmed.isEmpty()) {
            val localNow = java.time.LocalDateTime.now(MALAYSIA_ZONE)
            val weekday = localNow.dayOfWeek.value in 1..5
            val minuteOfDay = localNow.hour * 60 + localNow.minute
            val officeWindow = (minuteOfDay in (6 * 60)..(9 * 60)) || (minuteOfDay in (13 * 60 + 30)..(14 * 60 + 30))
            val homeWindow = minuteOfDay in (16 * 60)..(18 * 60)
            val savedTags = QuickTagRepository.readAll(context)
            val scheduledSlots = buildList {
                if (weekday && officeWindow) savedTags[QuickTagSlot.OFFICE]?.takeIf { it.isConfigured }?.let { add(it) }
                if (homeWindow) savedTags[QuickTagSlot.HOME]?.takeIf { it.isConfigured }?.let { add(it) }
            }
            suggestions = scheduledSlots.map { saved ->
                PlaceSuggestion(
                    id = "schedule_${saved.slot.id}", title = saved.customLabel,
                    subtitle = if (saved.slot == QuickTagSlot.OFFICE) "Cadangan waktu pejabat · Hari bekerja" else "Cadangan waktu pulang",
                    latitude = saved.latitude!!, longitude = saved.longitude!!, distanceMeters = null,
                    isMosque = false, categoryLabel = "Destinasi ikut waktu", fullAddress = saved.addressLine,
                )
            }
            showSuggestions = suggestions.isNotEmpty()
            searchingSuggestions = false
            return@LaunchedEffect
        }

        val originPt = location?.let { RoutePoint(it.latitude, it.longitude) }
        val historyMatches = SearchHistoryRepository.matchForTyping(context, trimmed, originPt, limit = 6)
            .map { (entry, distM) ->
                PlaceSuggestion(
                    id = entry.id,
                    title = entry.title,
                    subtitle = listOfNotNull("Sejarah Carian", entry.subtitle.takeIf { it.isNotBlank() }).joinToString(" | "),
                    latitude = entry.latitude,
                    longitude = entry.longitude,
                    distanceMeters = distM,
                    isMosque = entry.isMosque,
                    categoryLabel = "Sejarah Carian",
                    fullAddress = entry.subtitle,
                )
            }

        val favInstantMatches = FavouritePlacesRepository.searchFavourites(context, trimmed, originPt, limit = 4)
            .map { (fav, distM) ->
                PlaceSuggestion(
                    id = fav.id,
                    title = fav.title,
                    subtitle = listOfNotNull("Kesukaan (${fav.category.labelMs})", fav.addressLine.takeIf { it.isNotBlank() }).joinToString(" | "),
                    latitude = fav.latitude,
                    longitude = fav.longitude,
                    distanceMeters = distM,
                    isMosque = fav.category == FavouriteCategory.MOSQUE,
                    categoryLabel = "Lokasi Kesukaan",
                    fullAddress = fav.addressLine,
                )
            }

        val tkInstantMatches = tempatKebiasaanList.filter { tk ->
            "${tk.label} ${tk.addressLine}".lowercase(Locale.US).contains(trimmed.lowercase(Locale.US))
        }.map { tk ->
            PlaceSuggestion(
                id = tk.id,
                title = tk.label,
                subtitle = listOfNotNull("Tempat Kebiasaan", tk.addressLine.takeIf { it.isNotBlank() }).joinToString(" | "),
                latitude = tk.latitude,
                longitude = tk.longitude,
                distanceMeters = originPt?.let { haversineMeters(it, RoutePoint(tk.latitude, tk.longitude)).toDouble() },
                isMosque = tk.label.contains("masjid", true) || tk.label.contains("surau", true),
                categoryLabel = "Tempat Kebiasaan",
                fullAddress = tk.addressLine,
            )
        }

        val privateInstantMatches = PrivatePlacesRepository.searchPrivate(context, trimmed, originPt, limit = 4)
            .map { (priv, distM) ->
                PlaceSuggestion(
                    id = priv.id,
                    title = priv.title,
                    subtitle = listOfNotNull("Peribadi (${priv.category.labelMs})", priv.note.takeIf { it.isNotBlank() }).joinToString(" | "),
                    latitude = priv.latitude,
                    longitude = priv.longitude,
                    distanceMeters = distM,
                    isMosque = false,
                    categoryLabel = "Lokasi Peribadi",
                    fullAddress = priv.addressLine,
                )
            }

        val savedAndHist = rankSuggestionsByNearestGeolocation(
            mergeSuggestions(tkInstantMatches + privateInstantMatches + favInstantMatches, historyMatches),
            originPt,
            trimmed,
        )
        if (savedAndHist.isNotEmpty()) {
            suggestions = savedAndHist
            showSuggestions = true
        }
        if (trimmed.length < 2) {
            searchingSuggestions = false
            return@LaunchedEffect
        }

        val offlineInstantMatches = MalaysiaOfflineGazetteer.search(trimmed, originPt, limit = 5).map { (place, distM) ->
            PlaceSuggestion(
                id = "off_${place.name.hashCode()}",
                title = place.name,
                subtitle = place.stateArea,
                latitude = place.latitude,
                longitude = place.longitude,
                distanceMeters = distM,
                isMosque = place.isMosque,
                categoryLabel = if (place.isMosque) "Masjid Utama Malaysia" else "Bandar / Lokasi Malaysia",
                fullAddress = "${place.name}, ${place.stateArea}, Malaysia",
            )
        }
        val localMosqueMatches = buildNearbyMosqueSuggestions(trimmed).take(4)
        val instantPreview = rankSuggestionsByNearestGeolocation(mergeSuggestions(savedAndHist, mergeSuggestions(localMosqueMatches, offlineInstantMatches)), originPt, trimmed)
        if (instantPreview.isNotEmpty()) {
            suggestions = instantPreview
            lastSearchResults = instantPreview
            showSuggestions = true
        }

        delay(260)
        searchingSuggestions = true
        val remoteMatches = runCatching {
            withContext(Dispatchers.IO) {
                fetchAutocompleteSuggestions(trimmed, location)
            }
        }.getOrDefault(emptyList())

        val combined = rankSuggestionsByNearestGeolocation(
            mergeSuggestions(savedAndHist, mergeSuggestions(localMosqueMatches, mergeSuggestions(remoteMatches, offlineInstantMatches))),
            originPt,
            trimmed,
        )
        suggestions = combined
        if (combined.isNotEmpty()) {
            lastSearchResults = combined
        }
        showSuggestions = combined.isNotEmpty()
        searchingSuggestions = false
    }

    fun previewDestinationOnMap(
        title: String,
        lat: Double,
        lon: Double,
        initialCategory: String = "Lokasi Pilihan",
        initialAddress: String = "",
        osmType: String? = null,
        osmId: Long? = null,
        openingHours: String? = null,
        phone: String? = null,
        website: String? = null,
        fetchMoreDetails: Boolean = true,
    ) {
        showSuggestions = false
        focusManager.clearFocus()
        routeAlternatives = emptyList()
        baseDirectRoutes = emptyList()
        journeyAdvice = null
        prayerAdviceLoading = false
        selectedRouteIndex = 0
        route = null
        previewSilentRoute = null
        livePrayerOverlay = null
        routeError = null
        message = null

        val target = NavigationDestination(title, lat, lon)
        destination = target
        droppedReportPoint = lat to lon
        selectedPlaceInfo = SelectedPlaceInfo(
            title = title,
            categoryLabel = initialCategory,
            fullAddress = initialAddress,
            latitude = lat,
            longitude = lon,
            osmType = osmType,
            osmId = osmId,
            openingHours = openingHours,
            phone = phone,
            website = website,
            loadingDetails = fetchMoreDetails,
        )
        focusMapOnPin(lat, lon, zoomLevel = 16.5)

        if (fetchMoreDetails) {
            scope.launch {
                val enriched = runCatching {
                    withContext(Dispatchers.IO) {
                        fetchOpenMapPlaceDetails(
                            fallbackTitle = title,
                            lat = lat,
                            lon = lon,
                            osmType = osmType,
                            osmId = osmId,
                        )
                    }
                }.getOrNull()

                val currentDest = destination
                if (currentDest != null &&
                    kotlin.math.abs(currentDest.latitude - lat) < 1e-5 &&
                    kotlin.math.abs(currentDest.longitude - lon) < 1e-5
                ) {
                    if (enriched != null) {
                        val refinedTitle = if (title == "Pin Pilihan" || title == "Pin Geo") {
                            enriched.title
                        } else {
                            title
                        }
                        destination = NavigationDestination(refinedTitle, lat, lon)
                        selectedPlaceInfo = enriched.copy(
                            title = refinedTitle,
                            categoryLabel = enriched.categoryLabel.ifBlank { initialCategory },
                            fullAddress = enriched.fullAddress.ifBlank { initialAddress },
                            openingHours = enriched.openingHours ?: openingHours,
                            phone = enriched.phone ?: phone,
                            website = enriched.website ?: website,
                            loadingDetails = false,
                        )
                    } else {
                        selectedPlaceInfo = selectedPlaceInfo?.copy(loadingDetails = false)
                    }
                }
            }
        }
    }

    fun selectSuggestionForPreview(item: PlaceSuggestion) {
        suppressSuggestionFetch = true
        hasSubmittedFullSearch = false
        query = item.title
        SearchHistoryRepository.recordSelection(
            context = context,
            title = item.title,
            subtitle = item.fullAddress?.takeIf { it.isNotBlank() } ?: item.subtitle,
            latitude = item.latitude,
            longitude = item.longitude,
            isMosque = item.isMosque,
        )
        previewDestinationOnMap(
            title = item.title,
            lat = item.latitude,
            lon = item.longitude,
            initialCategory = item.categoryLabel ?: if (item.isMosque) "Masjid / Tempat Ibadat" else "Lokasi Peta",
            initialAddress = item.fullAddress ?: item.subtitle,
            osmType = item.osmType,
            osmId = item.osmId,
            openingHours = item.openingHours,
            phone = item.phone,
            website = item.website,
            fetchMoreDetails = true,
        )
    }

    suspend fun fetchRoutes(
        target: NavigationDestination,
        chosenProfile: MalaysiaRouteProfile = guidanceSnapshot.routeProfile,
    ): Pair<RoutePoint, List<RoutePlan>> {
        val fix = location ?: error("Menunggu isyarat GPS semasa anda")
        val origin = RoutePoint(fix.latitude, fix.longitude)
        val end = RoutePoint(target.latitude, target.longitude)
        val habitualCorridor = HabitualRouteManager.findMatchingCorridor(context, origin, end)
        val alternatives = withContext(Dispatchers.IO) {
            val standard = routingRepo.routes(origin, end, target.name, profile = chosenProfile)
            val habitualPlan = habitualCorridor?.let {
                HabitualRouteManager.buildHabitualBypassRoutePlan(it, origin, target, routingRepo)
            }
            if (habitualPlan != null) {
                listOf(habitualPlan) + standard.filterNot {
                    kotlin.math.abs(it.distanceMeters - habitualPlan.distanceMeters) < 120.0 &&
                        kotlin.math.abs(it.durationSeconds - habitualPlan.durationSeconds) < 35.0
                }
            } else {
                standard
            }
        }
        return origin to alternatives
    }

    fun fitMapToAllRoutes(origin: RoutePoint, options: List<RoutePlan>) {
        if (options.isEmpty()) return
        map?.let { ready ->
            val bounds = LatLngBounds.Builder().apply {
                include(LatLng(origin.latitude, origin.longitude))
                options.flatMap { it.geometry }.forEach { include(LatLng(it.latitude, it.longitude)) }
            }.build()
            val topPad = topMapPaddingPx.toInt()
            val bottomPad = with(density) { 335.dp.toPx().toInt() }
            runCatching {
                ready.setPadding(0, topPad, 0, bottomPad)
                ready.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 54), 650, null)
            }
        }
    }

    suspend fun rebuildCombinedRoutesWithFiqh(
        origin: RoutePoint,
        target: NavigationDestination,
        directOptions: List<RoutePlan>,
        chosenMode: MusafirPrayerMode,
        manualOverride: Boolean,
        optInForEligible: Boolean = musafirOptInEnabled,
        thresholdKm: Int = musafirDistanceKm,
        animateBounds: Boolean,
    ) {
        if (directOptions.isEmpty()) return
        prayerAdviceLoading = true
        val advice = runCatching {
            PrayerJourneyPlanner.evaluateJourney(
                origin = origin,
                destination = target,
                fastestRoute = directOptions.first(),
                selectedMode = chosenMode,
                manualMusafirOverride = manualOverride,
                musafirOptInForEligibleDistance = optInForEligible,
                musafirThresholdKm = thresholdKm,
                now = ZonedDateTime.now(MALAYSIA_ZONE),
                zones = zones,
                zoneResolver = zoneResolver,
                prayerRepo = prayerRepo,
                mosqueRepo = mosqueRepo,
                routingRepo = routingRepo,
            )
        }.getOrNull()
        prayerAdviceLoading = false
        journeyAdvice = advice

        val combined = buildList {
            val prayerRoute = advice?.recommendedPrayerRoute
            if (prayerRoute != null && advice.preferDirectRouteFirst) {
                // Contohnya Jamak Takhir atau sempat tiba sebelum masuk waktu: Laluan Terpantas #1, Singgah Masjid sebagai pilihan tambahan
                add(directOptions.first())
                add(prayerRoute)
                addAll(directOptions.drop(1))
            } else if (prayerRoute != null) {
                // Contohnya Jamak Takdim atau waktu solat masuk tengah jalan: Laluan Terpantas #1, Laluan Singgah Solat #2, diikuti Elak Tol / Alternatif
                add(directOptions.first())
                add(prayerRoute)
                addAll(directOptions.drop(1))
            } else {
                addAll(directOptions)
            }
        }.take(4)

        routeAlternatives = combined
        // Jika pengguna memilih Jamak Takdim / Solat Biasa yang memerlukan hentian solat, pratonton laluan Singgah Solat atau Terpantas mengikut keutamaan Fiqh
        val defaultIdx = when {
            combined.firstOrNull()?.isHabitualRoutineRoute == true -> 0
            advice?.recommendedPrayerRoute != null && !advice.preferDirectRouteFirst ->
                combined.indexOfFirst { it.isPrayerStopRoute }.takeIf { it >= 0 } ?: 0
            else -> 0
        }
        selectedRouteIndex = defaultIdx
        route = null
        if (animateBounds) {
            fitMapToAllRoutes(origin, combined)
        }
        message = "${combined.size} pilihan laluan ditemui | ketik kad atau garisan peta untuk banding"
    }

    fun updateMusafirPreference(
        newMode: MusafirPrayerMode,
        newManualOverride: Boolean = manualMusafirOverride,
        newThresholdKm: Int = musafirDistanceKm,
        newOptInForEligible: Boolean = musafirOptInEnabled,
    ) {
        val safeKm = newThresholdKm.coerceIn(40, 300)
        val effectiveMode = if (!newOptInForEligible && !newManualOverride) {
            MusafirPrayerMode.MUKIM_TAMAM
        } else if (newMode == MusafirPrayerMode.MUKIM_TAMAM) {
            MusafirPrayerMode.JAMAK_TAKDIM
        } else {
            newMode
        }
        musafirMode = effectiveMode
        manualMusafirOverride = newManualOverride
        musafirDistanceKm = safeKm
        musafirOptInEnabled = newOptInForEligible
        MusafirTravelPrefs.setMusafirEnabled(context, newOptInForEligible)
        prefs.edit()
            .putString("musafir_prayer_mode", effectiveMode.id)
            .putBoolean("manual_musafir_override", newManualOverride)
            .putInt("musafir_threshold_km", safeKm)
            .apply()
        GuidanceState.setMusafirMode(effectiveMode.id)

        val target = destination
        val fix = location
        if (target != null && fix != null && baseDirectRoutes.isNotEmpty()) {
            scope.launch {
                rebuildCombinedRoutesWithFiqh(
                    origin = RoutePoint(fix.latitude, fix.longitude),
                    target = target,
                    directOptions = baseDirectRoutes,
                    chosenMode = effectiveMode,
                    manualOverride = newManualOverride,
                    optInForEligible = newOptInForEligible,
                    thresholdKm = safeKm,
                    animateBounds = false,
                )
            }
        }
    }

    fun confirmAndPlanRoutes(target: NavigationDestination) {
        scope.launch {
            destination = target
            routeLoading = true
            routeError = null
            message = null
            try {
                val (origin, options) = fetchRoutes(target)
                if (options.isEmpty()) error("Tiada laluan pemanduan ditemui ke lokasi ini")
                baseDirectRoutes = options
                routeAlternatives = options
                selectedRouteIndex = 0
                fitMapToAllRoutes(origin, options)
                rebuildCombinedRoutesWithFiqh(
                    origin = origin,
                    target = target,
                    directOptions = options,
                    chosenMode = musafirMode,
                    manualOverride = manualMusafirOverride,
                    animateBounds = true,
                )
            } catch (error: Exception) {
                routeError = error.message ?: "Gagal mengira pilihan laluan"
            } finally {
                routeLoading = false
            }
        }
    }

    fun submitDirectSearch(
        searchText: String = query,
        maxRadiusMeters: Double? = null,
    ) {
        val trimmed = searchText.trim()
        if (trimmed.isBlank() && !mosqueOnlyFilter) return
        focusManager.clearFocus()
        suppressSuggestionFetch = true
        hasSubmittedFullSearch = true
        scope.launch {
            searchingSuggestions = true
            routeError = null
            message = null
            try {
                // Jika pengguna menampal (paste) terus pautan kongsi Google Maps (cth. https://maps.app.goo.gl/...) ke dalam kotak carian:
                if (GoogleHybridSearchEngine.looksLikeSharedMapLink(trimmed)) {
                    message = "Menghuraikan pautan lokasi Google Maps..."
                    val resolved = GoogleHybridSearchEngine.resolveSharedGoogleMapsInput(trimmed)
                    if (resolved.destination != null) {
                        previewDestinationOnMap(
                            title = resolved.destination.name,
                            lat = resolved.destination.latitude,
                            lon = resolved.destination.longitude,
                            initialCategory = "Pautan Kongsi Google Maps",
                        )
                        return@launch
                    } else if (!resolved.fallbackSearchQuery.isNullOrBlank() && !GoogleHybridSearchEngine.looksLikeSharedMapLink(resolved.fallbackSearchQuery)) {
                        query = resolved.fallbackSearchQuery
                    }
                }
                val originPt = location?.let { RoutePoint(it.latitude, it.longitude) }
                val effectiveMaxRadius = maxRadiusMeters ?: if (mosqueOnlyFilter) 30_000.0 else null
                val hist = SearchHistoryRepository.matchForTyping(context, trimmed, originPt, limit = 4).map { (entry, distM) ->
                    PlaceSuggestion(
                        id = entry.id,
                        title = entry.title,
                        subtitle = listOfNotNull("Sejarah Carian", entry.subtitle.takeIf { it.isNotBlank() }).joinToString(" | "),
                        latitude = entry.latitude,
                        longitude = entry.longitude,
                        distanceMeters = distM,
                        isMosque = entry.isMosque,
                        categoryLabel = "Sejarah Carian",
                        fullAddress = entry.subtitle,
                    )
                }
                val offlineMosques = MalaysiaOfflineMapManager.searchOfflineMosquesByText(context, trimmed, originPt, limit = 8).map { m ->
                    PlaceSuggestion(
                        id = "offmosque_${m.id}",
                        title = m.name,
                        subtitle = "Masjid / Surau OSM Malaysia",
                        latitude = m.latitude,
                        longitude = m.longitude,
                        distanceMeters = if (originPt != null) m.distanceMeters.toDouble() else null,
                        isMosque = true,
                        categoryLabel = "Masjid / Surau Offline OSM",
                        fullAddress = "${m.name}, Malaysia",
                    )
                }
                val effectiveQuery = if (mosqueOnlyFilter && trimmed.isEmpty()) "masjid berdekatan" else trimmed
                val results = withContext(Dispatchers.IO) {
                    fetchAutocompleteSuggestions(effectiveQuery, location, maxRadiusMeters = effectiveMaxRadius)
                }
                val combined = mergeSuggestions(hist, mergeSuggestions(offlineMosques, results))
                val rawList = if (mosqueOnlyFilter) combined.filter { it.isMosque }.ifEmpty { combined } else combined
                val listToUse = rankSuggestionsByNearestGeolocation(
                    items = rawList,
                    origin = originPt,
                    queryText = effectiveQuery,
                    maxRadiusMeters = effectiveMaxRadius,
                )
                if (listToUse.isEmpty()) {
                    if (effectiveMaxRadius != null) {
                        error("Tiada lokasi '$effectiveQuery' ditemui dalam lingkungan 0 - ${(effectiveMaxRadius / 1000.0).toInt()} km dari GPS semasa anda")
                    } else {
                        error("Tiada lokasi ditemui untuk '$effectiveQuery'")
                    }
                }
                suggestions = listToUse
                lastSearchResults = listToUse
                // Apabila pengguna selesai menaip penuh atau menekan cip kategori:
                // Paparkan senarai pilihan yang telah disusun mengikut jarak terdekat dahulu supaya pengguna boleh pilih!
                if (listToUse.size == 1) {
                    selectSuggestionForPreview(listToUse.first())
                } else {
                    showSuggestions = true
                }
            } catch (error: Exception) {
                routeError = "Carian gagal: ${error.message.orEmpty()}"
            } finally {
                searchingSuggestions = false
            }
        }
    }

    LaunchedEffect(externalTarget, externalQuery, externalSharedMapText, location != null) {
        if (!externalSharedMapText.isNullOrBlank()) {
            message = "Menghuraikan lokasi pautan Google Maps..."
            val resolved = GoogleHybridSearchEngine.resolveSharedGoogleMapsInput(externalSharedMapText)
            onExternalConsumed()
            if (resolved.destination != null) {
                previewDestinationOnMap(
                    title = resolved.destination.name,
                    lat = resolved.destination.latitude,
                    lon = resolved.destination.longitude,
                    initialCategory = "Pautan Kongsi Google Maps",
                )
            } else if (!resolved.fallbackSearchQuery.isNullOrBlank()) {
                suppressSuggestionFetch = true
                query = resolved.fallbackSearchQuery
                submitDirectSearch(resolved.fallbackSearchQuery)
            } else {
                message = "Pautan lokasi tidak dapat dikenal pasti."
            }
            return@LaunchedEffect
        }
        if (location == null) return@LaunchedEffect
        when {
            externalTarget != null -> {
                previewDestinationOnMap(
                    title = externalTarget.name,
                    lat = externalTarget.latitude,
                    lon = externalTarget.longitude,
                )
                onExternalConsumed()
            }
            !externalQuery.isNullOrBlank() -> {
                suppressSuggestionFetch = true
                query = externalQuery
                submitDirectSearch(externalQuery)
                onExternalConsumed()
            }
        }
    }

    fun beginNavigation(plan: RoutePlan, optionIndex: Int) {
        if (!hasLocation(context)) return
        showSuggestions = false
        focusManager.clearFocus()
        route = plan
        selectedRouteIndex = optionIndex
        val origin = location?.let { RoutePoint(it.latitude, it.longitude) }
        val shouldPlayDoa = DoaKenderaanManager.evaluateAndConsumeTrigger(context, plan.distanceMeters)
        GuidanceState.start(
            plan = plan,
            origin = origin,
            showDoaBanner = shouldPlayDoa,
            musafirModeId = musafirMode.id,
            candidateRoutes = routeAlternatives,
        )
        val serviceIntent = Intent(context, NavigationTrackingService::class.java)
            .putExtra(NavigationTrackingService.EXTRA_PLAY_DOA, shouldPlayDoa)
        ContextCompat.startForegroundService(context, serviceIntent)
    }

    val activeCompassLocation = remember(guidanceSnapshot.currentLocation, location) {
        guidanceSnapshot.currentLocation?.let { pt ->
            Location("active").apply {
                latitude = pt.latitude
                longitude = pt.longitude
                location?.altitude?.let { altitude = it }
            }
        } ?: location
    }

    val combinedMosquePins = remember(mosqueList, livePrayerOverlay?.nearbyMosques) {
        val extra = livePrayerOverlay?.nearbyMosques.orEmpty()
        (mosqueList + extra).distinctBy { it.id }
    }

    Box(Modifier.fillMaxSize()) {
        OpenMapPanel(
            modifier = Modifier.fillMaxSize(),
            currentLocation = location,
            trafficPins = reports.map {
                MapTrafficPin(
                    id = it.id,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    colorHex = it.effectiveBadgeColorHex,
                    label = it.displayTitleMs,
                )
            },
            onTrafficPinClick = { reportId -> selectedCommunityReport = reports.firstOrNull { it.id == reportId } },
            mosquePins = combinedMosquePins,
            privatePins = if (showPrivatePinsOnMap) {
                privatePlaces.map { p ->
                    MapTrafficPin(
                        id = p.id,
                        latitude = p.latitude,
                        longitude = p.longitude,
                        colorHex = "#7C3AED",
                        label = p.title,
                    )
                }
            } else emptyList(),
            selectedDestinationPin = destination,
            routeAlternatives = routeAlternatives,
            selectedRouteIndex = selectedRouteIndex,
            navigationActive = navigating,
            navigationLocation = guidanceSnapshot.currentLocation,
            navigationBearing = guidanceSnapshot.bearingDegrees,
            navigationSpeedKmh = guidanceSnapshot.currentSpeedKmh,
            carRollDegrees = guidanceSnapshot.carRollDegrees,
            carBraking = guidanceSnapshot.isBraking,
            gpsSignalLost = guidanceSnapshot.gpsSignalLost,
            liveTrafficEnabled = guidanceSnapshot.liveTrafficOverlayOn,
            mapTheme = guidanceSnapshot.mapTheme,
            carProjectionActive = guidanceSnapshot.carProjectionSurfaceActive,
            recenterTrigger = recenterTrigger,
            onCameraDetachedChange = { detached ->
                if (detached && !isMapCameraDetached) {
                    mapPanCollapseTrigger++
                }
                isMapCameraDetached = detached
            },
            traveledFraction = guidanceSnapshot.traveledFraction,
            unplottedRoads = verifiedUnplottedRoads,
            manualPinDropMode = manualPinDropMode,
            onMapTapForPin = { lat, lon ->
                manualPinDropMode = false
                previewDestinationOnMap(
                    title = "Pin Pilihan",
                    lat = lat,
                    lon = lon,
                    initialCategory = "Pin Peta Manual",
                    initialAddress = String.format(Locale.US, "%.5f, %.5f", lat, lon),
                    fetchMoreDetails = true,
                )
            },
            onSelectRouteOnMap = { tappedIdx ->
                if (tappedIdx in routeAlternatives.indices) {
                    selectedRouteIndex = tappedIdx
                }
            },
            onLongPress = { lat, lon ->
                manualPinDropMode = false
                previewDestinationOnMap(
                    title = "Pin Pilihan",
                    lat = lat,
                    lon = lon,
                    initialCategory = "Pin Peta Manual",
                    initialAddress = String.format(Locale.US, "%.5f, %.5f", lat, lon),
                    fetchMoreDetails = true,
                )
            },
            onMapReady = { map = it },
        )

        selectedCommunityReport?.let { report ->
            val ownReport = CommunityHazardRepository.isLocalReport(context, report.id)
            AlertDialog(
                onDismissRequest = { selectedCommunityReport = null },
                title = { Text(report.displayTitleMs) },
                text = {
                    Text(
                        if (ownReport) "Laporan anda. Pemandu lain boleh mengesahkan laporan ini."
                        else "${report.yesVotes} pemandu mengesahkan laporan ini masih aktif. Adakah anda nampak keadaan ini?"
                    )
                },
                confirmButton = {
                    if (!ownReport) {
                        TextButton(onClick = {
                            scope.launch {
                                SupabaseCommunityReportRepository.confirm(context, report.id, stillActive = true)
                                    .onSuccess {
                                        SupabaseCommunityReportRepository.sync(context)
                                        reports = CommunityHazardRepository.readActiveReports(context)
                                        message = "Terima kasih. Pengesahan anda direkodkan."
                                    }
                                    .onFailure { message = "Pengesahan gagal. Semak sambungan atau cuba kemudian." }
                                selectedCommunityReport = null
                            }
                        }) { Text("Masih ada") }
                    }
                },
                dismissButton = {
                    if (!ownReport) {
                        TextButton(onClick = {
                            scope.launch {
                                SupabaseCommunityReportRepository.confirm(context, report.id, stillActive = false)
                                    .onSuccess {
                                        SupabaseCommunityReportRepository.sync(context)
                                        reports = CommunityHazardRepository.readActiveReports(context)
                                        message = "Maklum balas bahawa laporan telah tiada direkodkan."
                                    }
                                    .onFailure { message = "Maklum balas gagal. Semak sambungan atau cuba kemudian." }
                                selectedCommunityReport = null
                            }
                        }) { Text("Sudah tiada") }
                    } else {
                        TextButton(onClick = { selectedCommunityReport = null }) { Text("Tutup") }
                    }
                },
            )
        }

        // Blok Atas Responsif (v3.1.1): Baris Header Proporsional + Kotak Carian Satu Lapisan Kemas (tanpa ikon terpotong atau kotak gelembung berganda)
        if (!navigating) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MiniThreeLineMenuButton(
                            onClick = {
                                focusManager.clearFocus()
                                showSuggestions = false
                                showMainHamburgerMenu = true
                            },
                        )
                        QiblaCompassOverlay(
                            location = activeCompassLocation,
                            compactHeaderMode = true,
                        )
                        MainScreenPrayerStatusPill(
                            summary = currentPrayerSummary,
                            onClick = { showPrayerScheduleDialog = true },
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    QuickDestinationIconBoxOverlay(
                        tags = quickTags,
                        onTapTag = { tag ->
                            if (tag.slot == QuickTagSlot.FAVORITE) {
                                tempatKebiasaanList = QuickTagRepository.readAllTempatKebiasaan(context)
                                showTempatKebiasaanDialog = true
                            } else if (tag.isConfigured && tag.latitude != null && tag.longitude != null) {
                                previewDestinationOnMap(
                                    title = tag.customLabel,
                                    lat = tag.latitude,
                                    lon = tag.longitude,
                                    initialCategory = tag.slot.defaultTitle,
                                    initialAddress = tag.addressLine,
                                    fetchMoreDetails = true,
                                )
                            } else {
                                editingQuickTag = tag
                            }
                        },
                        onEditTag = { tag ->
                            if (tag.slot == QuickTagSlot.FAVORITE) {
                                tempatKebiasaanList = QuickTagRepository.readAllTempatKebiasaan(context)
                                showTempatKebiasaanDialog = true
                            } else {
                                editingQuickTag = tag
                            }
                        },
                    )
                }

                // Kotak Carian Destinasi Satu Lapisan Moden & Ramping (tiada bingkai berganda atau placeholder 3-baris)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                    border = BorderStroke(1.5.dp, if (isDarkUiActive) Color(0xFF34D399) else Color(0xFF059669)),
                    tonalElevation = 5.dp,
                    shadowElevation = 8.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        if (destination != null) {
                            Surface(
                                onClick = { returnToMainMenu() },
                                shape = RoundedCornerShape(11.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, Color(0xFF10B981)),
                                modifier = Modifier.size(34.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppVectorIcons.backArrow,
                                        contentDescription = "Kembali ke menu utama",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                        } else {
                            Surface(
                                onClick = { submitDirectSearch(query) },
                                shape = RoundedCornerShape(11.dp),
                                color = Color(0xFF059669),
                                modifier = Modifier.size(34.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppVectorIcons.search,
                                        contentDescription = "Cari destinasi",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                val hintText = when {
                                    mosqueOnlyFilter -> "Cari masjid atau surau berdekatan..."
                                    location == null -> "Mengesan lokasi GPS semasa..."
                                    else -> "Cari tempat, masjid atau pautan peta..."
                                }
                                Text(
                                    text = hintText,
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isDarkUiActive) Color(0xFFA7F3D0) else Color(0xFF065F46),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { next ->
                                    suppressSuggestionFetch = false
                                    hasSubmittedFullSearch = false
                                    query = next
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = if (isDarkUiActive) Color(0xFFF8FAFC) else Color(0xFF111827),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    lineHeight = 19.sp,
                                ),
                                cursorBrush = SolidColor(Color(0xFF059669)),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { submitDirectSearch(query) }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (searchingSuggestions) {
                            CircularProgressIndicator(
                                color = Color(0xFF059669),
                                modifier = Modifier.size(17.dp),
                                strokeWidth = 2.dp,
                            )
                        }

                        if (query.isNotEmpty()) {
                            Surface(
                                onClick = {
                                    suppressSuggestionFetch = true
                                    hasSubmittedFullSearch = false
                                    query = ""
                                    if (!mosqueOnlyFilter) {
                                        suggestions = emptyList()
                                        showSuggestions = false
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(26.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppVectorIcons.closeX,
                                        contentDescription = "Padam carian",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Cip Kategori Pantas OpenStreetMap Ala Vela Maps di bawah Box Carian Navigasi
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (showMosqueIconUnderSearch || mosqueOnlyFilter) {
                        Surface(
                            onClick = {
                                val nextState = !mosqueOnlyFilter
                                mosqueOnlyFilter = nextState
                                suppressSuggestionFetch = false
                                if (nextState) {
                                    val local = buildNearbyMosqueSuggestions(query)
                                    if (local.isNotEmpty()) {
                                        suggestions = local
                                        lastSearchResults = local
                                        showSuggestions = true
                                    }
                                } else if (query.trim().length < 2) {
                                    suggestions = emptyList()
                                    showSuggestions = false
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (mosqueOnlyFilter) Color(0xFF065F46) else MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            border = BorderStroke(
                                1.3.dp,
                                if (mosqueOnlyFilter) Color(0xFF065F46) else Color(0xFF10B981),
                            ),
                            tonalElevation = 4.dp,
                            shadowElevation = 6.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = AppVectorIcons.mosque,
                                    contentDescription = "Masjid Berdekatan",
                                    tint = if (mosqueOnlyFilter) Color.White else Color(0xFF065F46),
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Masjid Berdekatan",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (mosqueOnlyFilter) Color.White else Color(0xFF065F46),
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            favouritePlaces = FavouritePlacesRepository.readAll(context)
                            showFavouritesDialog = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.3.dp, Color(0xFFD97706)),
                        tonalElevation = 4.dp,
                        shadowElevation = 6.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = "Kesukaan (${favouritePlaces.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E),
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            privatePlaces = PrivatePlacesRepository.readAll(context)
                            showPrivatePlacesDialog = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF5F3FF),
                        border = BorderStroke(1.3.dp, Color(0xFF7C3AED)),
                        tonalElevation = 4.dp,
                        shadowElevation = 6.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = "Peribadi (${privatePlaces.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF5B21B6),
                            )
                        }
                    }

                    listOf(
                        Triple("Makan", "restoran", Color(0xFFD97706)),
                        Triple("Stesen Minyak", "stesen minyak", Color(0xFF2563EB)),
                        Triple("R&R / Parkir", "hentian parkir", Color(0xFF475569)),
                        Triple("Klinik / Hospital", "klinik hospital", Color(0xFFDC2626)),
                        Triple("Bank / ATM", "bank atm", Color(0xFF0D9488)),
                    ).forEach { (chipLabel, searchKw, chipColor) ->
                        Surface(
                            onClick = {
                                mosqueOnlyFilter = false
                                query = searchKw
                                // Peraturan v2.5: Semua cip kategori pantas (kecuali Kesukaan) terhad kepada jarak 0 km - 30 km dari GPS semasa!
                                submitDirectSearch(searchKw, maxRadiusMeters = 30_000.0)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                            border = BorderStroke(1.1.dp, chipColor.copy(alpha = 0.55f)),
                            tonalElevation = 3.dp,
                            shadowElevation = 5.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Canvas(modifier = Modifier.size(8.dp)) {
                                    drawCircle(color = chipColor)
                                }
                                Text(
                                    text = chipLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF1F2937),
                                )
                            }
                        }
                    }
                }

                // Senarai pilihan destinasi boleh laras naik-turun (ResizableTopSearchDropdownContainer v3.1.0)
                if (showSuggestions && suggestions.isNotEmpty()) {
                    ResizableTopSearchDropdownContainer(
                        itemCount = suggestions.size,
                        autoCollapseTrigger = mapPanCollapseTrigger,
                        onHideDropdown = {
                            showSuggestions = false
                            focusManager.clearFocus()
                        },
                    ) { heightCapMod ->
                        LazyColumn(
                            modifier = heightCapMod.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 4.dp),
                        ) {
                            itemsIndexed(suggestions, key = { _, item -> item.id }) { index, item ->
                                Surface(
                                    onClick = { selectSuggestionForPreview(item) },
                                    color = Color.Transparent,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (item.isMosque) AppVectorIcons.mosque else AppVectorIcons.pin,
                                            contentDescription = null,
                                            tint = if (item.isMosque) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                softWrap = true,
                                            )
                                            val distText = item.distanceMeters?.let { formatDistance(it) }
                                            val fullSub = listOfNotNull(
                                                item.subtitle.takeIf { it.isNotBlank() },
                                                distText,
                                            ).joinToString(" | ")
                                            if (fullSub.isNotBlank()) {
                                                Text(
                                                    text = fullSub,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    softWrap = true,
                                                )
                                            }
                                        }
                                    }
                                }
                                if (index < suggestions.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 44.dp, end = 14.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Semasa Navigasi Aktif: Banner Peach bermula di kiri + Simbol Anak Panah Hijau, Kompas Kiblat di bawahnya, dan butang bulat "X" di bawah kanan
        if (navigating && route != null) {
            val activeRoute = route!!
            val turn = activeRoute.steps.getOrNull(stepIndex.coerceIn(activeRoute.steps.indices))
            val remDurSec = if (guidanceSnapshot.remainingDurationSeconds > 0L) {
                guidanceSnapshot.remainingDurationSeconds.toDouble()
            } else {
                activeRoute.effectiveDurationSeconds
            }
            val remDistMeters = if (guidanceSnapshot.remainingDistanceMeters > 0.0) {
                guidanceSnapshot.remainingDistanceMeters
            } else {
                activeRoute.distanceMeters
            }
            val distLabel = if (guidanceSnapshot.distanceToNextMeters > 0) {
                formatDistance(guidanceSnapshot.distanceToNextMeters.toDouble())
            } else {
                "0 m"
            }
            val arrowIcon = AppVectorIcons.maneuverArrowFor(turn?.maneuver, turn?.instruction)
            val peachBg = Color(0xFFFFDFC4)
            val peachBorder = Color(0xFFF3B88C)
            val arrowGreen = Color(0xFF15803D)
            val darkInk = Color(0xFF1F2937)

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(top = 8.dp, start = 12.dp, end = 12.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Banner navigasi bermula di kiri, latar belakang Peach & Simbol Anak Panah Hijau (menggantikan teks "Turn right")
                Surface(
                    modifier = Modifier.widthIn(min = 215.dp, max = 350.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = peachBg,
                    border = BorderStroke(1.dp, peachBorder),
                    shadowElevation = 6.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Simbol Anak Panah Hijau yang besar & jelas untuk perhatian segera pemandu
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(42.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = arrowIcon,
                                    contentDescription = "Arah belokan seterusnya",
                                    tint = arrowGreen,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = distLabel,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = darkInk,
                                )
                                val roadLabel = turn?.road?.takeIf { it.isNotBlank() }
                                if (roadLabel != null) {
                                    Text(
                                        text = "|",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = darkInk.copy(alpha = 0.45f),
                                    )
                                    Text(
                                        text = roadLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = arrowGreen,
                                        softWrap = true,
                                    )
                                }
                            }
                            val navEtaColor = when (guidanceSnapshot.liveTrafficGrade ?: activeRoute.trafficGrade) {
                                LiveTrafficGrade.HEAVY -> Color(0xFFB71C1C)
                                LiveTrafficGrade.MODERATE -> Color(0xFFB45309)
                                else -> darkInk.copy(alpha = 0.84f)
                            }
                            Text(
                                text = "${activeRoute.destinationName} | ${formatDuration(remDurSec)} (${formatDistance(remDistMeters)})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = navEtaColor,
                                softWrap = true,
                            )
                            val turnManeuverLow = turn?.maneuver?.lowercase(Locale.US).orEmpty()
                            val turnInstLow = turn?.instruction?.lowercase(Locale.US).orEmpty()
                            val laneSlots: Pair<List<Pair<String, Boolean>>, String>? = if (guidanceSnapshot.distanceToNextMeters in 1f..650f) {
                                when {
                                    "uturn" in turnManeuverLow || "u-turn" in turnInstLow ->
                                        listOf("⬆" to false, "⬆" to false, "↺" to true) to "Lorong Paling Kanan (Pusingan-U)"
                                    "roundabout" in turnManeuverLow || "roundabout" in turnInstLow ->
                                        listOf("↰" to true, "⬆" to true, "↱" to false) to "Masuk Bulatan • Ikut Lorong"
                                    "right" in turnManeuverLow || "turn right" in turnInstLow ->
                                        listOf("⬆" to false, "⬆" to false, "↱" to true) to "Berada di Lorong Kanan"
                                    "left" in turnManeuverLow || "turn left" in turnInstLow ->
                                        listOf("↰" to true, "⬆" to false, "⬆" to false) to "Berada di Lorong Kiri"
                                    else -> null
                                }
                            } else null
                            if (laneSlots != null) {
                                Spacer(Modifier.height(3.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    laneSlots.first.forEach { (sym, active) ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (active) arrowGreen else darkInk.copy(alpha = 0.14f),
                                        ) {
                                            Text(
                                                text = sym,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (active) Color.White else darkInk.copy(alpha = 0.48f),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = laneSlots.second,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = arrowGreen,
                                    )
                                }
                            }
                        }

                        Box {
                            Surface(
                                onClick = { showNavAudioMenu = true },
                                shape = RoundedCornerShape(15.dp),
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(32.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppVectorIcons.audioIconFor(guidanceSnapshot.audioMode),
                                        contentDescription = guidanceSnapshot.audioMode.titleMs,
                                        tint = Color.Unspecified,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showNavAudioMenu,
                                onDismissRequest = { showNavAudioMenu = false },
                            ) {
                                NavAudioMode.entries.forEach { modeItem ->
                                    val isCurrent = guidanceSnapshot.audioMode == modeItem
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                imageVector = AppVectorIcons.audioIconFor(modeItem),
                                                contentDescription = null,
                                                tint = Color.Unspecified,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        text = {
                                            Column {
                                                Text(
                                                    text = modeItem.titleMs,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                    softWrap = true,
                                                )
                                                Text(
                                                    text = modeItem.subtitleMs,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    softWrap = true,
                                                )
                                            }
                                        },
                                        onClick = {
                                            GuidanceState.setAudioMode(modeItem, context)
                                            showNavAudioMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Kad Bacaan Doa Menaiki Kenderaan ketika permulaan navigasi (boleh ditutup/dilangkau bila-bila masa)
                if (guidanceSnapshot.doaBannerActive) {
                    Surface(
                        modifier = Modifier.widthIn(min = 240.dp, max = 355.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF064E3B).copy(alpha = 0.95f),
                        border = BorderStroke(1.dp, Color(0xFF34D399)),
                        shadowElevation = 6.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = AppVectorIcons.moonStar,
                                        contentDescription = null,
                                        tint = Color(0xFFFDE68A),
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "Doa Kenderaan (${doaSettings.qari.displayName})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFFDE68A),
                                    )
                                }
                                Surface(
                                    onClick = {
                                        GuidanceState.setDoaBannerActive(false)
                                        context.startService(
                                            Intent(context, NavigationTrackingService::class.java)
                                                .setAction(NavigationTrackingService.ACTION_SKIP_DOA)
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White.copy(alpha = 0.18f),
                                    modifier = Modifier.size(24.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = AppVectorIcons.closeX,
                                            contentDescription = "Tutup doa",
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = DoaKenderaanManager.ARABIC_TEXT,
                                fontSize = 15.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                            Text(
                                text = DoaKenderaanManager.MALAY_MEANING,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD1FAE5),
                                softWrap = true,
                            )
                        }
                    }
                }

                // Kompas Kiblat + Info Waktu Solat di bawah banner kiri (tidak pernah bertindih dalam potret mahupun landskap)
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QiblaCompassOverlay(location = activeCompassLocation)
                    PrayerInterceptTextOverlay(
                        overlay = livePrayerOverlay,
                        now = now,
                        isDarkMap = guidanceSnapshot.mapTheme.isDark || isDarkUiActive,
                        onClick = { showPrayerScheduleDialog = true },
                    )
                }

                val weatherOrigin = guidanceSnapshot.currentLocation ?: location?.let { RoutePoint(it.latitude, it.longitude) }
                LaunchedEffect(weatherOrigin?.latitude, weatherOrigin?.longitude, guidanceSnapshot.active, guidanceSnapshot.route?.destination) {
                    weatherOrigin?.let { pt ->
                        my.muslimmaps.safety.CorridorWeatherChecker.refreshNonBlockingIfNeeded(
                            here = pt,
                            routeGeometry = guidanceSnapshot.route?.geometry.orEmpty(),
                            destinationPoint = if (guidanceSnapshot.active) guidanceSnapshot.route?.destination else null,
                        )
                    }
                }
                my.muslimmaps.safety.CorridorWeatherChecker.weatherBannerText(guidanceSnapshot.active)?.let { weatherText ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0F172A).copy(alpha = 0.78f),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.22f)),
                        shadowElevation = 2.dp,
                    ) {
                        Text(
                            text = weatherText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                guidanceSnapshot.suddenDecelerationAlert?.let { decelAlert ->
                    SuddenDeceleration500mOverlayBanner(alert = decelAlert)
                }

                guidanceSnapshot.activeSlowZoneBadge?.let { slowBadge ->
                    ActiveSlowZoneOverlayPill(badgeText = slowBadge)
                }

                guidanceSnapshot.approachingSafetyAlert?.let { safetyBanner ->
                    ApproachingSafetyAlertOverlayBanner(banner = safetyBanner)
                }

                // Amaran kehilangan isyarat GPS selepas tempoh menunggu 15 saat
                if (guidanceSnapshot.gpsSignalLost) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFB45309).copy(alpha = 0.94f),
                        border = BorderStroke(1.2.dp, Color(0xFFFDE68A)),
                        shadowElevation = 6.dp,
                    ) {
                        Text(
                            text = "Signal GPS tidak dapat dikesan",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                } else {
                    guidanceSnapshot.silentRerouteBanner?.let { rerouteBanner ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF065F46).copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, Color(0xFF6EE7B7)),
                            shadowElevation = 5.dp,
                        ) {
                            Text(
                                text = rerouteBanner,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Overlay HAD LAJU Kawasan + Speedometer Digital "KM/h" (bertukar merah apabila melebihi had laju)
            if (guidanceSnapshot.mandatoryRerouteNotice == null) {
                SpeedLimitAndKmhOverlayBadge(
                    currentSpeedKmh = guidanceSnapshot.currentSpeedKmh,
                    speedLimitKmh = guidanceSnapshot.currentSpeedLimitKmh,
                    isLimitVerified = guidanceSnapshot.currentSpeedLimitVerified,
                    isOverSpeedLimit = guidanceSnapshot.isOverSpeedLimit,
                    onTapCorrectLimit = { showSpeedLimitCorrectionDialog = true },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .navigationBarsPadding()
                        .padding(start = 12.dp, bottom = 86.dp),
                )
            }

            // Overlay Bawah Navigasi Aktif: ETA Tiba & Jumlah Keseluruhan Tempoh Sesi Aplikasi (reset apabila exit)
            if (guidanceSnapshot.mandatoryRerouteNotice == null) {
                ActiveNavBottomTelemetryBar(
                    now = now,
                    remainingDurationSeconds = remDurSec.toLong(),
                    trafficGrade = guidanceSnapshot.liveTrafficGrade ?: activeRoute.trafficGrade,
                    onTriggerArrivalCheck = {
                        context.startService(
                            Intent(context, NavigationTrackingService::class.java)
                                .setAction(NavigationTrackingService.ACTION_FORCE_ARRIVAL_PROMPT)
                        )
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .navigationBarsPadding()
                        .padding(start = 12.dp, end = 82.dp, bottom = 18.dp),
                )
            }

            // Simbol bulat "X" di posisi bawah kanan untuk menamatkan navigasi
            Surface(
                onClick = { confirmEndNavDialog = true },
                shape = RoundedCornerShape(27.dp),
                color = Color(0xFFD32F2F),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 18.dp, bottom = 20.dp)
                    .size(54.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppVectorIcons.closeX,
                        contentDescription = "Tamatkan navigasi",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            guidanceSnapshot.safetyVerificationPrompt?.let { verifyPrompt ->
                if (guidanceSnapshot.mandatoryRerouteNotice == null && guidanceSnapshot.arrivalConfirmationPrompt == null) {
                    SafetyAlertVerificationOverlayCard(
                        prompt = verifyPrompt,
                        onVoteYes = {
                            MalaysiaSafetyAlertRepository.recordVerificationVote(context, verifyPrompt.alert.id, stillActive = true)
                            GuidanceState.dismissSafetyVerification()
                            message = "Disahkan aktif! Anda boleh hantar ke repo GitHub melalui Menu > Tetapan."
                        },
                        onVoteNo = {
                            MalaysiaSafetyAlertRepository.recordVerificationVote(context, verifyPrompt.alert.id, stillActive = false)
                            GuidanceState.dismissSafetyVerification()
                            message = "Maklum balas 'Tiada' direkodkan."
                        },
                        onDismiss = { GuidanceState.dismissSafetyVerification() },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 152.dp),
                    )
                }
            }

            // Kad Kecil & Centre Pengesahan "Belum Lagi" / "Tamat" apabila butang Tamat (X) ditekan
            if (confirmEndNavDialog) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 296.dp)
                            .fillMaxWidth(0.86f),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFFFFDF7),
                        border = BorderStroke(1.8.dp, Color(0xFF334155)),
                        tonalElevation = 8.dp,
                        shadowElevation = 18.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            Text(
                                text = "Tamatkan perjalanan di titik ini?",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A),
                            )
                            Text(
                                text = "${activeRoute.destinationName} • Kira Sinopsis & pelajari corak laluan hingga titik semasa.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF475569),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    onClick = {
                                        confirmEndNavDialog = false
                                        NavigationTrackingService.snoozeArrivalKeepCounting(context)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFEFF6FF),
                                    border = BorderStroke(1.3.dp, Color(0xFF2563EB)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "Belum Lagi",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF1E40AF),
                                        )
                                    }
                                }
                                Button(
                                    onClick = {
                                        confirmEndNavDialog = false
                                        NavigationTrackingService.completeActiveJourneyAndBuildSynopsis(
                                            context = context,
                                            musafirModeId = musafirMode.id,
                                        )
                                        verifiedUnplottedRoads = UnplottedRoadLearner.loadAllVerifiedCommunityRoads(context)
                                        favouritePlaces = FavouritePlacesRepository.readAll(context)
                                        habitualRoutesVersion++
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp),
                                ) {
                                    Text(
                                        text = "Tamat",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Panel Bawah: [1] Pengesahan Pin & Pilihan Pelbagai Laluan (Kaedah C + Jamak/Qasar) ATAU [2] Main Menu Ringkas
        if (!navigating) {
            val activeTarget = destination
            if (activeTarget != null) {
                val info = selectedPlaceInfo
                val straightDistance = location?.let {
                    haversineMeters(
                        RoutePoint(it.latitude, it.longitude),
                        RoutePoint(activeTarget.latitude, activeTarget.longitude),
                    ).toDouble()
                }
                val hasRoutes = routeAlternatives.isNotEmpty()

                val sheetTitle = if (hasRoutes) {
                    "Pilihan Laluan: ${info?.title ?: activeTarget.name}"
                } else {
                    info?.title ?: activeTarget.name
                }
                ResizableMapBottomSheet(
                    title = sheetTitle,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    initialPreset = SheetSnapPreset.HALF,
                    peekHeightDp = if (hasRoutes) 156.dp else 148.dp,
                    halfFraction = if (hasRoutes) 0.46f else 0.39f,
                    expandedFraction = 0.76f,
                    autoCollapseTrigger = mapPanCollapseTrigger,
                    onHeightChangedDp = { h -> activeBottomSheetHeightDp = h },
                    onDismiss = { returnToMainMenu() },
                ) { _ ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { returnToMainMenu() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = AppVectorIcons.backArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Menu", style = MaterialTheme.typography.labelMedium, softWrap = true)
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {


                                if (hasRoutes) {
                                    FilledTonalButton(
                                        onClick = {
                                            routeAlternatives = emptyList()
                                            baseDirectRoutes = emptyList()
                                            journeyAdvice = null
                                            selectedRouteIndex = 0
                                            route = null
                                            focusMapOnPin(activeTarget.latitude, activeTarget.longitude)
                                        },
                                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                                    ) {
                                        Text("Lihat Pin", style = MaterialTheme.typography.labelSmall, softWrap = true)
                                    }
                                } else if (lastSearchResults.size > 1) {
                                    FilledTonalButton(
                                        onClick = {
                                            suggestions = lastSearchResults
                                            showSuggestions = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp),
                                    ) {
                                        Text(
                                            "Lain (${lastSearchResults.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                            }
                        }

                        // Apabila laluan belum dikira: papar kad penuh info OSM Pin. Apabila laluan sudah ada: papar tajuk ringkas destinasi.
                        if (!hasRoutes) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = AppVectorIcons.pin,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = info?.title ?: activeTarget.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                softWrap = true,
                                            )
                                        }
                                        if (info?.loadingDetails == true) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        }
                                    }

                                    val metaParts = buildList {
                                        info?.categoryLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                                        straightDistance?.let { add("${formatDistance(it)} dari anda") }
                                        add(String.format(Locale.US, "%.5f, %.5f", activeTarget.latitude, activeTarget.longitude))
                                    }
                                    Text(
                                        text = metaParts.joinToString(" | "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        softWrap = true,
                                    )

                                    info?.operatorOrBrand?.takeIf { it.isNotBlank() }?.let { op ->
                                        Text(text = op, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, softWrap = true)
                                    }
                                    info?.fullAddress?.takeIf { it.isNotBlank() }?.let { addr ->
                                        Text(text = addr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, softWrap = true)
                                    }
                                    info?.levelInfo?.takeIf { it.isNotBlank() }?.let { lvl ->
                                        Text(text = lvl, style = MaterialTheme.typography.bodySmall, softWrap = true)
                                    }
                                    info?.facilitiesSummary?.takeIf { it.isNotBlank() }?.let { fac ->
                                        Text(text = "Kemudahan: $fac", style = MaterialTheme.typography.bodySmall, softWrap = true)
                                    }
                                    info?.openingHours?.takeIf { it.isNotBlank() }?.let { hours ->
                                        Text(text = "Waktu operasi: ${TimeFormat12h.convertAny24hTokensInText(hours)}", style = MaterialTheme.typography.bodySmall, softWrap = true)
                                    }
                                    info?.phone?.takeIf { it.isNotBlank() }?.let { tel ->
                                        Text(text = "Telefon: $tel", style = MaterialTheme.typography.bodySmall, softWrap = true)
                                    }
                                    info?.website?.takeIf { it.isNotBlank() }?.let { site ->
                                        Text(text = "Web: $site", style = MaterialTheme.typography.bodySmall, softWrap = true)
                                    }
                                    info?.descriptionNote?.takeIf { it.isNotBlank() }?.let { desc ->
                                        Text(text = desc, style = MaterialTheme.typography.bodySmall, softWrap = true)
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = AppVectorIcons.pin,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Pilihan Laluan ke ${info?.title ?: activeTarget.name}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = true,
                                )
                            }
                        }

                        if (routeLoading || prayerAdviceLoading) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        if (!hasRoutes && !routeLoading) {
                            val isAlreadyFav = remember(favouritePlaces, activeTarget) {
                                FavouritePlacesRepository.findMatchingFavourite(context, activeTarget.latitude, activeTarget.longitude) != null
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { showSavePinTargetDialog = true },
                                    border = BorderStroke(1.3.dp, Color(0xFFD97706)),
                                    modifier = Modifier.weight(0.45f),
                                ) {
                                    Text(
                                        text = if (isAlreadyFav) "Simpan / Ubah" else "Simpan Lokasi",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDarkUiActive) Color(0xFFFDE68A) else Color(0xFF92400E),
                                    )
                                }
                                Button(
                                    enabled = location != null,
                                    onClick = { confirmAndPlanRoutes(activeTarget) },
                                    modifier = Modifier.weight(0.55f),
                                ) {
                                    Text("Direction To", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Panel Profil Pemilihan Laluan Praktikal Malaysia v2.0 + Memori Laluan Kebiasaan
                        if (hasRoutes) {
                            val hasHabitualFirst = routeAlternatives.firstOrNull()?.isHabitualRoutineRoute == true
                            if (hasHabitualFirst) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFFFFBEB),
                                    border = BorderStroke(1.2.dp, Color(0xFFF59E0B)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "Laluan Kebiasaan Anda aktif (memintas profil biasa; amaran Banjir/Jalan Tutup kekal dipaparkan).",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF92400E),
                                            modifier = Modifier.weight(1f),
                                            softWrap = true,
                                        )
                                        TextButton(
                                            onClick = {
                                                val origPt = location?.let { RoutePoint(it.latitude, it.longitude) }
                                                HabitualRouteManager.clearHabitualForDestination(
                                                    context,
                                                    origPt,
                                                    RoutePoint(activeTarget.latitude, activeTarget.longitude),
                                                )
                                                habitualRoutesVersion++
                                                confirmAndPlanRoutes(activeTarget)
                                            },
                                        ) {
                                            Text("Reset", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB91C1C))
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MalaysiaRouteProfile.entries.forEach { prof ->
                                    val isCurrentProf = guidanceSnapshot.routeProfile == prof
                                    Surface(
                                        onClick = {
                                            GuidanceState.setRouteProfile(prof, context)
                                            confirmAndPlanRoutes(activeTarget)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCurrentProf) Color(0xFF1E3A8A) else Color(0xFFF1F5F9),
                                        border = BorderStroke(1.dp, if (isCurrentProf) Color(0xFF1E3A8A) else Color(0xFFCBD5E1)),
                                    ) {
                                        Text(
                                            text = prof.shortChip,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCurrentProf) Color.White else Color(0xFF1E293B),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                            val advice = journeyAdvice
                            if (advice != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (advice.isMusafirActive) Color(0xFFECFDF5) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (advice.isMusafirActive) Color(0xFF10B981) else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(
                                                    imageVector = AppVectorIcons.moonStar,
                                                    contentDescription = null,
                                                    tint = Color(0xFF065F46),
                                                    modifier = Modifier.size(15.dp),
                                                )
                                                Text(
                                                    text = advice.headlineBadge,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF065F46),
                                                )
                                            }

                                            if (advice.isTwoMarhalah) {
                                                // Jarak >= 2 Marhalah: Mod Musafir (Qasar/Jamak) ditawarkan sebagai PILIHAN!
                                                FilledTonalButton(
                                                    onClick = {
                                                        val turnOn = !advice.isMusafirActive
                                                        val targetMode = if (turnOn) MusafirPrayerMode.JAMAK_TAKDIM else MusafirPrayerMode.MUKIM_TAMAM
                                                        updateMusafirPreference(
                                                            newMode = targetMode,
                                                            newManualOverride = if (!turnOn) false else manualMusafirOverride,
                                                            newOptInForEligible = turnOn,
                                                        )
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(28.dp),
                                                ) {
                                                    Text(
                                                        text = if (advice.isMusafirActive) "Tukar ke Solat Tamam" else "Aktifkan Mod Musafir",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            } else {
                                                // Jarak < 2 Marhalah: kekal Mukim Tamam melainkan pemandu sedang outstation musafir
                                                TextButton(
                                                    onClick = {
                                                        val turnOnOutstation = !manualMusafirOverride
                                                        val targetMode = if (turnOnOutstation) MusafirPrayerMode.JAMAK_TAKDIM else MusafirPrayerMode.MUKIM_TAMAM
                                                        updateMusafirPreference(
                                                            newMode = targetMode,
                                                            newManualOverride = turnOnOutstation,
                                                            newOptInForEligible = musafirOptInEnabled,
                                                        )
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(26.dp),
                                                ) {
                                                    Text(
                                                        text = if (manualMusafirOverride) "Tukar ke Mukim" else "Mod Outstation",
                                                        style = MaterialTheme.typography.labelSmall,
                                                    )
                                                }
                                            }
                                        }

                                        if (advice.isMusafirActive) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                listOf(
                                                    MusafirPrayerMode.JAMAK_TAKDIM to "Takdim + Qasar",
                                                    MusafirPrayerMode.JAMAK_TAKHIR to "Takhir + Qasar",
                                                    MusafirPrayerMode.SOLAT_BIASA to "Qasar Sahaja",
                                                ).forEach { (modeItem, shortLabel) ->
                                                    val isChosen = advice.activeMode == modeItem
                                                    Surface(
                                                        onClick = {
                                                            updateMusafirPreference(
                                                                newMode = modeItem,
                                                                newOptInForEligible = true,
                                                            )
                                                        },
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (isChosen) Color(0xFF065F46) else Color.White,
                                                        border = BorderStroke(
                                                            1.dp,
                                                            if (isChosen) Color(0xFF065F46) else Color(0xFFA7F3D0),
                                                        ),
                                                        modifier = Modifier.weight(1f),
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                                        ) {
                                                            Text(
                                                                text = shortLabel,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = if (isChosen) Color.White else Color(0xFF065F46),
                                                                softWrap = true,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Text(
                                            text = advice.fiqhGuidanceText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF1F2937),
                                            softWrap = true,
                                        )
                                    }
                                }
                            }

                            // Senarai Kad Perbandingan Pelbagai Laluan (termasuk ETA Trafik Langsung Google Maps)
                            val fastestSec = routeAlternatives.minOfOrNull { it.effectiveDurationSeconds } ?: 0.0
                            val safeSelectedIdx = selectedRouteIndex.coerceIn(routeAlternatives.indices)

                            routeAlternatives.forEachIndexed { index, option ->
                                val isSelected = safeSelectedIdx == index
                                val isPrayerCard = option.isPrayerStopRoute
                                val deltaMins = ((option.effectiveDurationSeconds - fastestSec) / 60.0).toInt()
                                val deltaLabel = when {
                                    deltaMins <= 0 -> "Terpantas"
                                    else -> "+$deltaMins min"
                                }

                                val containerBg = when {
                                    isSelected && isPrayerCard -> Color(0xFFD1FAE5)
                                    isSelected -> MaterialTheme.colorScheme.primaryContainer
                                    isPrayerCard -> Color(0xFFF0FDF4)
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                }
                                val borderCol = when {
                                    isSelected && isPrayerCard -> Color(0xFF059669)
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isPrayerCard -> Color(0xFF6EE7B7)
                                    else -> Color.Transparent
                                }

                                Card(
                                    onClick = { selectedRouteIndex = index },
                                    colors = CardDefaults.cardColors(containerColor = containerBg),
                                    border = if (borderCol != Color.Transparent) BorderStroke(1.8.dp, borderCol) else null,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                if (isPrayerCard) {
                                                    Icon(
                                                        imageVector = AppVectorIcons.mosque,
                                                        contentDescription = null,
                                                        tint = Color(0xFF065F46),
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                                Text(
                                                    text = option.routeBadge,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isPrayerCard) Color(0xFF065F46) else MaterialTheme.colorScheme.onSurface,
                                                )
                                                if (option.summaryRoad.isNotBlank()) {
                                                    Text(
                                                        text = "| ${option.summaryRoad}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        softWrap = true,
                                                    )
                                                }
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (deltaMins <= 0) Color(0xFFDBEAFE) else Color.White.copy(alpha = 0.85f),
                                            ) {
                                                Text(
                                                    text = deltaLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (deltaMins <= 0) Color(0xFF1D4ED8) else Color(0xFF374151),
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                )
                                            }
                                        }

                                        val trafficNote = option.trafficDelaySeconds?.let { delayS ->
                                            val delayM = (delayS / 60.0).toInt()
                                            when {
                                                option.trafficGrade == LiveTrafficGrade.HEAVY && delayM >= 2 -> " | Sesak (+$delayM min)"
                                                option.trafficGrade == LiveTrafficGrade.MODERATE && delayM >= 2 -> " | Trafik sederhana (+$delayM min)"
                                                option.durationInTrafficSeconds != null -> " | Trafik lancar"
                                                else -> ""
                                            }
                                        }.orEmpty()
                                        val durColor = when (option.trafficGrade) {
                                            LiveTrafficGrade.HEAVY -> Color(0xFFC62828)
                                            LiveTrafficGrade.MODERATE -> Color(0xFFB45309)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                        Text(
                                            text = "${formatDuration(option.effectiveDurationSeconds)} | ${formatDistance(option.distanceMeters)}$trafficNote",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = durColor,
                                        )
                                        if (option.trafficSpans.isNotEmpty()) {
                                            Text(
                                                text = "🟢 Ringan   🟠 Sederhana   🔴 Sesak",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        option.trafficSignalCount?.let { count ->
                                            Text(
                                                text = "🚦 $count lampu isyarat dipetakan (anggaran OSM)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            if (option.trafficSpans.any { it.level >= 2 }) {
                                                Text(
                                                    text = "Lingkar merah: lampu berhampiran segmen trafik sesak (bukan punca yang disahkan)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFFB91C1C),
                                                    softWrap = true,
                                                )
                                            }
                                        }

                                        option.practicalityNote?.takeIf { it.isNotBlank() }?.let { pracNote ->
                                            Text(
                                                text = pracNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (option.isHabitualRoutineRoute) Color(0xFF92400E) else Color(0xFF475569),
                                                softWrap = true,
                                            )
                                        }
                                        option.prayerStopDetail?.takeIf { it.isNotBlank() }?.let { pNote ->
                                            Text(
                                                text = pNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF047857),
                                                softWrap = true,
                                            )
                                        }
                                    }
                                }
                            }

                            val chosenPlan = routeAlternatives[safeSelectedIdx]
                            if (!chosenPlan.isHabitualRoutineRoute && !chosenPlan.isPrayerStopRoute && location != null) {
                                OutlinedButton(
                                    onClick = {
                                        val origPt = RoutePoint(location!!.latitude, location!!.longitude)
                                        HabitualRouteManager.lockPlanAsHabitualRoute(context, origPt, chosenPlan)
                                        favouritePlaces = FavouritePlacesRepository.addOrUpdate(
                                            context = context,
                                            title = activeTarget.name,
                                            addressLine = info?.fullAddress.orEmpty(),
                                            latitude = activeTarget.latitude,
                                            longitude = activeTarget.longitude,
                                        )
                                        habitualRoutesVersion++
                                        message = "Dikunci sebagai Laluan Kebiasaan & Lokasi Kesukaan anda!"
                                        confirmAndPlanRoutes(activeTarget)
                                    },
                                    border = BorderStroke(1.2.dp, Color(0xFFD97706)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Kunci Laluan Ini Sebagai Laluan Kebiasaan Saya",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E),
                                    )
                                }
                            }
                            Button(
                                onClick = { beginNavigation(chosenPlan, safeSelectedIdx) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (chosenPlan.isPrayerStopRoute) Color(0xFF059669) else MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Mula Navigasi (${chosenPlan.routeBadge} - ${formatDuration(chosenPlan.effectiveDurationSeconds)})",
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        routeError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            } else {
                // [2] BAR BAWAH BERSIH & MINIMALIS + PETIKAN IKONIK DI BAWAH SKRIN (Semua tetapan tersusun rapi dalam Ikon Tiga Line Mini di atas kiri)
                val activeReportsCount = reports.count { it.expiresAt > System.currentTimeMillis() }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = "LaluMana?",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isDarkUiActive) Color(0xFF6EE7B7) else Color(0xFF064E3B),
                                    softWrap = true,
                                )
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isDarkUiActive) Color(0xFF34D399) else Color(0xFF059669),
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            if (activeReportsCount > 0) {
                                Text(
                                    text = "Laporan aktif: $activeReportsCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    softWrap = true,
                                )
                            }
                        }

                        message?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                softWrap = true,
                            )
                        }

                        // Petikan ikonik di bahagian paling bawah skrin dengan fon kecil & italic
                        IconicStreetQuoteText(textColor = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // [OVERLAY 0] BUTANG TERAPUNG GAYA VELA MAPS: PENUKAR TEMA PETA OSM + BUTANG KHAS KEMBALI KE LOKASI SEMASA (RECENTER)
        val anyResizableSheetOpen = !navigating && (
            destination != null || showTempatKebiasaanDialog || showFavouritesDialog || showPrivatePlacesDialog || editingQuickTag != null
        )
        val rightControlsBottomOffset = when {
            navigating && guidanceSnapshot.mandatoryRerouteNotice != null -> 395.dp
            navigating -> 152.dp
            anyResizableSheetOpen -> (activeBottomSheetHeightDp + 12.dp).coerceIn(110.dp, 360.dp)
            else -> 98.dp
        }
        MapLayerAndRecenterFloatingButtons(
            mapTheme = guidanceSnapshot.mapTheme.resolveEffectiveTheme(effectiveMapIsDark),
            isCameraDetached = isMapCameraDetached,
            manualPinModeActive = !navigating && manualPinDropMode,
            onToggleManualPinMode = if (!navigating) {
                {
                    manualPinDropMode = !manualPinDropMode
                    message = if (manualPinDropMode) {
                        "Mod Pin Manual: Ketik mana-mana titik atas peta untuk 'Direction To' atau 'Simpan Lokasi'"
                    } else null
                }
            } else null,
            onCycleMapTheme = {
                val nextTheme = GuidanceState.cycleMapTheme(context)
                message = "Tema peta: ${nextTheme.titleMs}"
            },
            onRecenterLocation = {
                recenterTrigger++
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = rightControlsBottomOffset),
        )

        // [OVERLAY 1] IKON SEGI TIGA KUNING ALERT TANPA BULATAN LUAR (HANYA MUNCUL KETIKA NAVIGASI TELAH BERMULA SAHAJA)
        if (navigating) {
            val navAlertBottomOffset = if (guidanceSnapshot.mandatoryRerouteNotice != null) 380.dp else 88.dp
            CleanFramelessYellowTriangleAlert(
                onClick = {
                    val opening = !reportMenu
                    if (opening) {
                        reportAnchorPoint = guidanceSnapshot.currentLocation?.let { it.latitude to it.longitude }
                            ?: location?.let { it.latitude to it.longitude }
                        reportAnchorBearing = guidanceSnapshot.bearingDegrees.takeIf { it.isFinite() }
                    }
                    reportMenu = opening
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 18.dp, bottom = navAlertBottomOffset),
            )
        }

        // [OVERLAY 2] 6 BAR PIL KATEGORI AMARAN TERAPUNG BERBINGKAI PASTEL (JAJARAN KANAN + SUB-BAR MELUNCUR)
        if (reportMenu) {
            var expandedHazard by remember { mutableStateOf<RoadHazardType?>(null) }

            fun submitChosenHazard(hazard: RoadHazardType, subOpt: HazardSubOption? = null) {
                val pt = reportAnchorPoint ?: droppedReportPoint
                if (pt != null) {
                    reports = CommunityHazardRepository.submitReport(
                        context = context,
                        hazardType = hazard,
                        latitude = pt.first,
                        longitude = pt.second,
                        subOption = subOpt,
                        bearingDegrees = reportAnchorBearing,
                    )
                    scope.launch {
                        SupabaseCommunityReportRepository.sync(context).onSuccess {
                            reports = CommunityHazardRepository.readActiveReports(context)
                        }
                    }
                    droppedReportPoint = null
                    reportAnchorPoint = null
                    reportAnchorBearing = null
                    val titleShown = subOpt?.fullTitleMs ?: hazard.titleMs
                    message = "Laporan '$titleShown' direkodkan"
                    if (navigating) {
                        context.startService(
                            Intent(context, NavigationTrackingService::class.java)
                                .setAction(NavigationTrackingService.ACTION_CHECK_HAZARD_REROUTE)
                        )
                    }
                } else {
                    message = "Menunggu isyarat GPS atau tekan lama pada peta dahulu"
                }
                expandedHazard = null
                reportMenu = false
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        expandedHazard = null
                        reportMenu = false
                    },
            ) {
                val barsBottomOffset = if (guidanceSnapshot.mandatoryRerouteNotice != null) 442.dp else 154.dp
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 16.dp, bottom = barsBottomOffset),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    RoadHazardType.orderedForMenu.forEach { hazard ->
                        val bgCol = Color(android.graphics.Color.parseColor(hazard.pastelSurfaceHex))
                        val borderCol = Color(android.graphics.Color.parseColor(hazard.pastelBorderHex))
                        val badgeCol = Color(android.graphics.Color.parseColor(hazard.badgeColorHex))
                        val subs = hazard.subOptions
                        val isExpanded = expandedHazard == hazard

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            if (isExpanded && subs.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFFFFFDF7),
                                    border = BorderStroke(1.6.dp, borderCol),
                                    shadowElevation = 10.dp,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        subs.forEach { sub ->
                                            val subCol = Color(android.graphics.Color.parseColor(sub.badgeColorHex))
                                            Surface(
                                                onClick = { submitChosenHazard(hazard, sub) },
                                                shape = RoundedCornerShape(11.dp),
                                                color = bgCol,
                                                border = BorderStroke(1.2.dp, subCol.copy(alpha = 0.78f)),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                ) {
                                                    HazardSubOptionMiniIcon(sub = sub, tint = subCol)
                                                    Text(
                                                        text = sub.shortTitleMs,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = subCol,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Surface(
                                onClick = {
                                    if (subs.isNotEmpty()) {
                                        expandedHazard = if (isExpanded) null else hazard
                                    } else {
                                        submitChosenHazard(hazard, null)
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = bgCol,
                                border = BorderStroke(1.7.dp, borderCol),
                                shadowElevation = 9.dp,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                ) {
                                    HazardBadgeIcon(hazard = hazard, tintColor = badgeCol)
                                    Text(
                                        text = hazard.titleMs,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF0F172A),
                                    )
                                    if (subs.isNotEmpty()) {
                                        Text(
                                            text = if (isExpanded) "‹" else "›",
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = borderCol,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // [OVERLAY 3] AMARAN TANDA SERU MERAH BESAR (!) SELAMA 3 SAAT APABILA TRAFFIC JAM BESAR DI HADAPAN SEMASA CRUISING >= 80 KM/J
        guidanceSnapshot.highSpeedJamAlert?.let { jamAlert ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xFFD50000).copy(alpha = 0.95f),
                    border = BorderStroke(3.dp, Color.White),
                    shadowElevation = 18.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(46.dp),
                            color = Color.White,
                            modifier = Modifier.size(92.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "!",
                                    fontSize = 68.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFD50000),
                                )
                            }
                        }
                        Text(
                            text = "AWAS! TRAFFIC JAM BESAR DI HADAPAN",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                        )
                        Text(
                            text = "${jamAlert.distanceAheadMeters} m di hadapan | Kelajuan ${jamAlert.currentSpeedKmh} km/j",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFF59D),
                        )
                        Text(
                            text = "Sila perlahankan kenderaan anda sekarang",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        // [OVERLAY 4] NOTIFIKASI RE-ROUTE WAJIB (cth: Jalan Tutup / Tanah Runtuh / Banjir) + PILIHAN LALUAN ALTERNATIF SEPERTI MENU MULA
        if (navigating) {
            guidanceSnapshot.mandatoryRerouteNotice?.let { notice ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .heightIn(max = 370.dp),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    tonalElevation = 10.dp,
                    shadowElevation = 14.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = notice.reasonTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFB71C1C),
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { GuidanceState.dismissRerouteNotice() }) {
                                Text(if (notice.isAdvisoryOnlyForHabitual) "Kekal Laluan Kebiasaan" else "Kekal Laluan Ini")
                            }
                        }
                        Text(
                            text = notice.reasonDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        val fastestAltSec = notice.alternativeRoutes.minOfOrNull { it.effectiveDurationSeconds } ?: 0.0
                        notice.alternativeRoutes.forEachIndexed { idx, altPlan ->
                            val isApplied = idx == notice.appliedRouteIndex
                            val deltaMins = ((altPlan.effectiveDurationSeconds - fastestAltSec) / 60.0).toInt()
                            val deltaBadge = if (deltaMins <= 0) "Terpantas" else "+$deltaMins min"
                            Card(
                                onClick = {
                                    routeAlternatives = notice.alternativeRoutes
                                    selectedRouteIndex = idx
                                    GuidanceState.selectRerouteAlternative(altPlan)
                                },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isApplied) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                    },
                                ),
                                border = if (isApplied) BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${altPlan.routeBadge}${if (altPlan.summaryRoad.isNotBlank()) " | ${altPlan.summaryRoad}" else ""}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = "${formatDuration(altPlan.effectiveDurationSeconds)} | ${formatDistance(altPlan.distanceMeters)} ($deltaBadge)",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Text(
                                        text = if (isApplied) "Aktif" else "Pilih Laluan",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // [OVERLAY 5] KAD KECIL & CENTRE PENGESAHAN KETIBAAN ("Anda sudah tiba di lokasi": Belum Lagi | Tamat)
        guidanceSnapshot.arrivalConfirmationPrompt?.let { arrivalPrompt ->
            ArrivalConfirmationOverlayCard(
                prompt = arrivalPrompt,
                onConfirmYes = {
                    NavigationTrackingService.completeActiveJourneyAndBuildSynopsis(
                        context = context,
                        musafirModeId = musafirMode.id,
                    )
                    verifiedUnplottedRoads = UnplottedRoadLearner.loadAllVerifiedCommunityRoads(context)
                    favouritePlaces = FavouritePlacesRepository.readAll(context)
                    habitualRoutesVersion++
                },
                onNotYet = {
                    NavigationTrackingService.snoozeArrivalKeepCounting(context)
                    message = "Belum Lagi — kiraan laluan diteruskan sehingga anda klik Tamat"
                },
            )
        }

        // [OVERLAY 6] PAPARAN BESAR SINOPSIS PERJALANAN SELEPAS KLIK "YA"
        guidanceSnapshot.completedTripSynopsis?.let { tripReport ->
            val endPt = guidanceSnapshot.route?.destination
            TripSynopsisFullModal(
                synopsis = tripReport,
                formatDistanceFn = { meters -> formatDistance(meters) },
                onSaveDestinationToFavourites = if (endPt != null) {
                    {
                        favouritePlaces = FavouritePlacesRepository.addOrUpdate(
                            context = context,
                            title = tripReport.destinationName,
                            addressLine = "",
                            latitude = endPt.latitude,
                            longitude = endPt.longitude,
                        )
                        message = "Disimpan ke Lokasi Kesukaan: '${tripReport.destinationName}'"
                    }
                } else null,
                onClose = {
                    GuidanceState.dismissTripSynopsis()
                    returnToMainMenu()
                },
            )
        }

        // [OVERLAY 7] DIALOG EDIT ALAMAT LOKASI PANTAS ("Home", "Office", "Tempat Kebiasaan")
        editingQuickTag?.let { tagToEdit ->
            QuickTagAddressEditorDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                autoCollapseTrigger = mapPanCollapseTrigger,
                onHeightChangedDp = { h -> activeBottomSheetHeightDp = h },
                initialTag = tagToEdit,
                currentGpsLocation = location,
                currentSelectedDestination = destination,
                currentSelectedAddress = selectedPlaceInfo?.fullAddress.orEmpty(),
                onDismiss = { editingQuickTag = null },
                onSave = { slot, customName, addr, lat, lon ->
                    quickTags = QuickTagRepository.saveTag(
                        context = context,
                        slot = slot,
                        customLabel = customName,
                        addressLine = addr,
                        latitude = lat,
                        longitude = lon,
                    )
                    tempatKebiasaanList = QuickTagRepository.readAllTempatKebiasaan(context)
                    editingQuickTag = null
                    message = "Lokasi '${customName.ifBlank { slot.defaultTitle }}' telah disimpan"
                },
                onClear = { slot ->
                    quickTags = QuickTagRepository.clearTag(context, slot)
                    tempatKebiasaanList = QuickTagRepository.readAllTempatKebiasaan(context)
                    editingQuickTag = null
                    message = "Lokasi '${slot.defaultTitle}' telah dikosongkan"
                },
            )
        }

        if (showAndroidAutoDialog) {
            AndroidAutoReadinessDialog(
                onDismiss = { showAndroidAutoDialog = false },
            )
        }

        if (showSpeedLimitCorrectionDialog) {
            val pt = guidanceSnapshot.currentLocation ?: location?.let { RoutePoint(it.latitude, it.longitude) }
            SpeedLimitCorrectionDialog(
                currentLimitKmh = guidanceSnapshot.currentSpeedLimitKmh,
                roadLabel = guidanceSnapshot.currentSpeedLimitRoadLabel,
                onSelectCorrectedLimit = { newLimit ->
                    showSpeedLimitCorrectionDialog = false
                    if (pt != null) {
                        MalaysiaSafetyAlertRepository.saveCommunitySpeedLimitOverride(
                            context = context,
                            point = pt,
                            roadLabel = guidanceSnapshot.currentSpeedLimitRoadLabel,
                            limitKmh = newLimit,
                        )
                        RoadSpeedLimitRepository.invalidateCacheAt(pt)
                        GuidanceState.publish(
                            GuidanceState.snapshot.copy(
                                currentSpeedLimitKmh = newLimit,
                                currentSpeedLimitVerified = true,
                                currentSpeedLimitEstimated = false,
                            )
                        )
                        message = "Had laju jalan ini dikemas kini kepada $newLimit km/j (boleh disumbang ke repo GitHub)."
                    }
                },
                onDismiss = { showSpeedLimitCorrectionDialog = false },
            )
        }

        if (showPrayerScheduleDialog) {
            JakimFullPrayerScheduleDialog(
                summary = currentPrayerSummary,
                onDismiss = { showPrayerScheduleDialog = false },
            )
        }

        if (showTempatKebiasaanDialog) {
            TempatKebiasaanMultiListDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                autoCollapseTrigger = mapPanCollapseTrigger,
                onHeightChangedDp = { h -> activeBottomSheetHeightDp = h },
                items = tempatKebiasaanList,
                originPoint = location?.let { RoutePoint(it.latitude, it.longitude) },
                onSelectPlace = { tk ->
                    showTempatKebiasaanDialog = false
                    previewDestinationOnMap(
                        title = tk.label,
                        lat = tk.latitude,
                        lon = tk.longitude,
                        initialCategory = "Tempat Kebiasaan",
                        initialAddress = tk.addressLine,
                    )
                },
                onRequestAddNew = {
                    showTempatKebiasaanDialog = false
                    editingQuickTag = SavedQuickTag(
                        slot = QuickTagSlot.FAVORITE,
                        customLabel = destination?.name ?: "",
                        addressLine = selectedPlaceInfo?.fullAddress.orEmpty(),
                        latitude = destination?.latitude,
                        longitude = destination?.longitude,
                    )
                },
                onDeletePlace = { id ->
                    tempatKebiasaanList = QuickTagRepository.removeTempatKebiasaan(context, id)
                    quickTags = QuickTagRepository.readAll(context)
                },
                onDismiss = { showTempatKebiasaanDialog = false },
            )
        }

        if (showSavePinTargetDialog && destination != null) {
            val pinDest = destination!!
            val pinTitle = selectedPlaceInfo?.title ?: pinDest.name
            val pinAddr = selectedPlaceInfo?.fullAddress.orEmpty()
            SavePinDestinationTargetDialog(
                initialTitle = pinTitle,
                addressLine = pinAddr,
                onSaveToKesukaan = { chosenName ->
                    favouritePlaces = FavouritePlacesRepository.addOrUpdate(
                        context = context,
                        title = chosenName,
                        addressLine = pinAddr,
                        latitude = pinDest.latitude,
                        longitude = pinDest.longitude,
                    )
                    destination = pinDest.copy(name = chosenName)
                    showSavePinTargetDialog = false
                    message = "Disimpan ke Lokasi Kesukaan: '$chosenName'"
                },
                onSaveToTempatKebiasaan = { chosenName ->
                    tempatKebiasaanList = QuickTagRepository.addOrUpdateTempatKebiasaan(
                        context = context,
                        label = chosenName,
                        addressLine = pinAddr,
                        latitude = pinDest.latitude,
                        longitude = pinDest.longitude,
                    )
                    quickTags = QuickTagRepository.readAll(context)
                    destination = pinDest.copy(name = chosenName)
                    showSavePinTargetDialog = false
                    message = "Ditambah ke Tempat Kebiasaan: '$chosenName'"
                },
                onSaveToHome = { chosenName ->
                    quickTags = QuickTagRepository.saveTag(context, QuickTagSlot.HOME, chosenName, pinAddr, pinDest.latitude, pinDest.longitude)
                    showSavePinTargetDialog = false
                    message = "Rumah (Home) dikemas kini ke '$chosenName'"
                },
                onSaveToOffice = { chosenName ->
                    quickTags = QuickTagRepository.saveTag(context, QuickTagSlot.OFFICE, chosenName, pinAddr, pinDest.latitude, pinDest.longitude)
                    showSavePinTargetDialog = false
                    message = "Pejabat (Office) dikemas kini ke '$chosenName'"
                },
                onSaveToPrivate = { chosenName, pCat ->
                    privatePlaces = PrivatePlacesRepository.addOrUpdate(
                        context = context,
                        title = chosenName,
                        note = "",
                        addressLine = pinAddr,
                        latitude = pinDest.latitude,
                        longitude = pinDest.longitude,
                        category = pCat,
                    )
                    showSavePinTargetDialog = false
                    message = "Disimpan secara peribadi (peranti sahaja): '$chosenName'"
                },
                onContributePrayerPoiToOsm = { chosenName ->
                    showSavePinTargetDialog = false
                    contributePoiTarget = Triple(pinDest.latitude, pinDest.longitude, chosenName to pinAddr)
                },
                onDismiss = { showSavePinTargetDialog = false },
            )
        }

        if (showFavouritesDialog) {
            val candDest = destination
            val candLoc = location
            val canSave = candDest != null || candLoc != null
            val defaultName = candDest?.name ?: "Lokasi Rutin Saya"
            FavouritePlacesManagerDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                autoCollapseTrigger = mapPanCollapseTrigger,
                onHeightChangedDp = { h -> activeBottomSheetHeightDp = h },
                favourites = favouritePlaces,
                originPoint = location?.let { RoutePoint(it.latitude, it.longitude) },
                canSaveCurrentPinOrGps = canSave,
                currentCandidateTitle = defaultName,
                onSelectFavourite = { fav ->
                    showFavouritesDialog = false
                    previewDestinationOnMap(
                        title = fav.title,
                        lat = fav.latitude,
                        lon = fav.longitude,
                        initialCategory = "Kesukaan (${fav.category.labelMs})",
                        initialAddress = fav.addressLine,
                    )
                },
                onSaveCurrentWithCustomTitle = { customTitle, cat ->
                    val lat = candDest?.latitude ?: candLoc?.latitude
                    val lon = candDest?.longitude ?: candLoc?.longitude
                    if (lat != null && lon != null) {
                        favouritePlaces = FavouritePlacesRepository.addOrUpdate(
                            context = context,
                            title = customTitle.ifBlank { defaultName },
                            addressLine = selectedPlaceInfo?.fullAddress.orEmpty(),
                            latitude = lat,
                            longitude = lon,
                            category = cat,
                        )
                        message = "Lokasi Kesukaan disimpan!"
                    }
                },
                onDeleteFavourite = { id ->
                    favouritePlaces = FavouritePlacesRepository.removeById(context, id)
                },
                onDismiss = { showFavouritesDialog = false },
            )
        }

        if (showPrivatePlacesDialog) {
            val candDest = destination
            val candLoc = location
            val canSave = candDest != null || candLoc != null
            val defaultName = candDest?.name ?: "Lokasi Peribadi"
            PrivatePlacesManagerDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                autoCollapseTrigger = mapPanCollapseTrigger,
                onHeightChangedDp = { h -> activeBottomSheetHeightDp = h },
                places = privatePlaces,
                originPoint = location?.let { RoutePoint(it.latitude, it.longitude) },
                showOnMap = showPrivatePinsOnMap,
                onToggleShowOnMap = { enabled ->
                    showPrivatePinsOnMap = enabled
                    PrivatePlacesRepository.setShowOnMapEnabled(context, enabled)
                },
                canSaveCurrentPinOrGps = canSave,
                currentCandidateTitle = defaultName,
                currentCandidateAddress = selectedPlaceInfo?.fullAddress.orEmpty(),
                onSelectPrivatePlace = { priv ->
                    showPrivatePlacesDialog = false
                    previewDestinationOnMap(
                        title = priv.title,
                        lat = priv.latitude,
                        lon = priv.longitude,
                        initialCategory = "Peribadi (${priv.category.labelMs})",
                        initialAddress = priv.note.ifBlank { priv.addressLine },
                        fetchMoreDetails = false,
                    )
                },
                onSaveCurrentAsPrivate = { customTitle, noteText, cat ->
                    val lat = candDest?.latitude ?: candLoc?.latitude
                    val lon = candDest?.longitude ?: candLoc?.longitude
                    if (lat != null && lon != null) {
                        privatePlaces = PrivatePlacesRepository.addOrUpdate(
                            context = context,
                            title = customTitle,
                            note = noteText,
                            addressLine = selectedPlaceInfo?.fullAddress.orEmpty(),
                            latitude = lat,
                            longitude = lon,
                            category = cat,
                        )
                        message = "Lokasi Peribadi '$customTitle' disimpan pada peranti!"
                    }
                },
                onDeletePrivatePlace = { id ->
                    privatePlaces = PrivatePlacesRepository.removeById(context, id)
                },
                onDismiss = { showPrivatePlacesDialog = false },
            )
        }

        contributePoiTarget?.let { (pLat, pLon, nameAndAddr) ->
            ContributeOsmPrayerPoiDialog(
                latitude = pLat,
                longitude = pLon,
                initialName = nameAndAddr.first,
                initialAddress = nameAndAddr.second,
                isSatelliteActive = guidanceSnapshot.mapTheme == MapVisualTheme.SATELLITE,
                onSwitchToSatelliteAndPickPin = {
                    GuidanceState.setMapTheme(MapVisualTheme.SATELLITE, context)
                    manualPinDropMode = true
                    destination = null
                    message = "Mod Satelit + Pin Manual aktif: Ketik bangunan R&R / Pejabat / Surau pada imej satelit!"
                },
                onSubmittedSuccess = { saved, okMsg ->
                    message = okMsg
                    val activeLoc = location
                    if (activeLoc != null) {
                        scope.launch {
                            runCatching { mosqueRepo.findNearby(activeLoc, forceRefresh = false) }
                                .onSuccess { mosqueList = it }
                        }
                    }
                    if (destination != null &&
                        kotlin.math.abs(destination!!.latitude - saved.latitude) < 0.0005 &&
                        kotlin.math.abs(destination!!.longitude - saved.longitude) < 0.0005
                    ) {
                        destination = destination!!.copy(name = saved.name)
                        selectedPlaceInfo = selectedPlaceInfo?.copy(
                            title = saved.name,
                            categoryLabel = saved.kind.labelMs,
                        )
                    }
                },
                onDismiss = { contributePoiTarget = null },
            )
        }

        availableGitHubRelease?.let { rel ->
            GitHubUpdatePromptDialog(
                release = rel,
                onDownloadAutomatically = {
                    availableGitHubRelease = null
                    GitHubReleaseUpdater.startAutomaticApkDownload(context, rel)
                        .onSuccess { msg -> message = msg }
                        .onFailure { err -> message = "Muat turun gagal: ${err.localizedMessage}" }
                },
                onBackupSettingsFirst = {
                    saveBackupLauncher.launch(SettingsBackupManager.defaultBackupFileName())
                },
                onDismiss = {
                    GitHubReleaseUpdater.markTagDismissed(context, rel.tagName)
                    availableGitHubRelease = null
                },
            )
        }

        // [OVERLAY 8] MENU UTAMA SISTEMATIK ("Ikon Tiga Line Mini" di penjuru atas kiri: Tetapan | Perjalanan | Perihal aplikasi)
        if (showMainHamburgerMenu) {
            SystematicMiniMenuDrawer(
                screenAlwaysOn = screenAlwaysOnEnabled,
                onToggleScreenAlwaysOn = { nextOn ->
                    screenAlwaysOnEnabled = nextOn
                    prefs.edit().putBoolean("screen_always_on", nextOn).apply()
                },
                liveTrafficOn = guidanceSnapshot.liveTrafficOverlayOn,
                onToggleLiveTraffic = { nextTraffic ->
                    GoogleLiveTrafficRepository.setEnabled(context, nextTraffic)
                },
                uiDarkMode = guidanceSnapshot.uiDarkMode,
                onSelectUiDarkMode = { chosenDark ->
                    GuidanceState.setUiDarkMode(chosenDark, context)
                },
                mapTheme = guidanceSnapshot.mapTheme,
                onSelectMapTheme = { chosenTheme ->
                    GuidanceState.setMapTheme(chosenTheme, context)
                },
                routeProfile = guidanceSnapshot.routeProfile,
                onSelectRouteProfile = { chosenProf ->
                    GuidanceState.setRouteProfile(chosenProf, context)
                    destination?.let { activeDest -> confirmAndPlanRoutes(activeDest) }
                },
                onOpenFavouritesDialog = {
                    favouritePlaces = FavouritePlacesRepository.readAll(context)
                    showFavouritesDialog = true
                },
                onOpenPrivatePlacesDialog = {
                    privatePlaces = PrivatePlacesRepository.readAll(context)
                    showPrivatePlacesDialog = true
                },
                onOpenContributeOsmPoi = {
                    val targetPt = droppedReportPoint
                        ?: destination?.let { it.latitude to it.longitude }
                        ?: location?.let { it.latitude to it.longitude }
                    if (targetPt != null) {
                        contributePoiTarget = Triple(
                            targetPt.first,
                            targetPt.second,
                            (destination?.name ?: "") to selectedPlaceInfo?.fullAddress.orEmpty(),
                        )
                    } else {
                        message = "Menunggu isyarat GPS atau pilih titik di peta terlebih dahulu."
                    }
                },
                onEnableSatellitePinDrop = {
                    GuidanceState.setMapTheme(MapVisualTheme.SATELLITE, context)
                    manualPinDropMode = true
                    destination = null
                    message = "Mod Satelit + Pin Manual aktif: Ketik lokasi Surau / R&R / Pejabat atas imej satelit."
                },
                onOpenPrayerScheduleDialog = {
                    showPrayerScheduleDialog = true
                },
                onOpenAndroidAutoSetup = {
                    showAndroidAutoDialog = true
                },
                musafirMode = musafirMode,
                musafirDistanceKm = musafirDistanceKm,
                manualMusafirOverride = manualMusafirOverride,
                musafirOptInEnabled = musafirOptInEnabled,
                onUpdateMusafirConfig = { updatedMode, updatedKm, updatedManual, updatedOptIn ->
                    updateMusafirPreference(
                        newMode = updatedMode,
                        newManualOverride = updatedManual,
                        newThresholdKm = updatedKm,
                        newOptInForEligible = updatedOptIn,
                    )
                },
                doaSettings = doaSettings,
                onUpdateDoaSettings = { updatedDoa ->
                    DoaKenderaanManager.saveSettings(context, updatedDoa)
                    doaSettings = updatedDoa
                },
                audioMode = guidanceSnapshot.audioMode,
                onUpdateAudioMode = { updatedAudio ->
                    GuidanceState.setAudioMode(updatedAudio, context)
                },
                showMosqueIconUnderSearch = showMosqueIconUnderSearch,
                onToggleShowMosqueIconUnderSearch = { showIcon ->
                    showMosqueIconUnderSearch = showIcon
                    prefs.edit().putBoolean("show_nearby_mosque_icon_under_search", showIcon).apply()
                    if (!showIcon && mosqueOnlyFilter) {
                        mosqueOnlyFilter = false
                        suggestions = emptyList()
                        showSuggestions = false
                    }
                },
                onQuickTriggerNearbyMosques = {
                    mosqueOnlyFilter = true
                    suppressSuggestionFetch = false
                    val local = buildNearbyMosqueSuggestions(query)
                    if (local.isNotEmpty()) {
                        suggestions = local
                        lastSearchResults = local
                        showSuggestions = true
                    }
                },
                currentGpsLocation = location,
                onRequestSaveBackupFile = {
                    saveBackupLauncher.launch(SettingsBackupManager.defaultBackupFileName())
                },
                onRequestRestoreBackupFile = {
                    restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onFoundGitHubRelease = { found ->
                    showMainHamburgerMenu = false
                    availableGitHubRelease = found
                },
                onStatusBannerMessage = { statusMsg ->
                    message = statusMsg
                },
                onDismiss = { showMainHamburgerMenu = false },
            )
        }
    }
}

@Composable
private fun HazardBadgeIcon(
    hazard: RoadHazardType,
    tintColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = tintColor,
        modifier = Modifier.size(30.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(18.dp)) {
                val w = size.width
                val h = size.height
                val st = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                when (hazard) {
                    RoadHazardType.ACCIDENT -> {
                        drawLine(Color.White, Offset(w * 0.20f, h * 0.22f), Offset(w * 0.80f, h * 0.78f), strokeWidth = 2.3.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.80f, h * 0.22f), Offset(w * 0.20f, h * 0.78f), strokeWidth = 2.3.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(Color.White, radius = w * 0.41f, style = st)
                    }
                    RoadHazardType.VEHICLE_ON_SHOULDER -> {
                        val car = Path().apply {
                            moveTo(w * 0.16f, h * 0.56f)
                            lineTo(w * 0.26f, h * 0.36f)
                            lineTo(w * 0.74f, h * 0.36f)
                            lineTo(w * 0.84f, h * 0.56f)
                            lineTo(w * 0.84f, h * 0.76f)
                            lineTo(w * 0.16f, h * 0.76f)
                            close()
                        }
                        drawPath(car, Color.White, style = st)
                        drawLine(Color.White, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.90f, h * 0.12f), strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.22f, h * 0.22f), Offset(w * 0.10f, h * 0.12f), strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
                    }
                    RoadHazardType.ROAD_HAZARD_OBSTACLE -> {
                        val tri = Path().apply {
                            moveTo(w * 0.50f, h * 0.12f)
                            lineTo(w * 0.88f, h * 0.84f)
                            lineTo(w * 0.12f, h * 0.84f)
                            close()
                        }
                        drawPath(tri, Color.White, style = st)
                        drawLine(Color.White, Offset(w * 0.50f, h * 0.38f), Offset(w * 0.50f, h * 0.60f), strokeWidth = 2.1.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(Color.White, radius = 1.4.dp.toPx(), center = Offset(w * 0.50f, h * 0.73f))
                    }
                    RoadHazardType.POLICE_SPEED_TRAP -> {
                        val shield = Path().apply {
                            moveTo(w * 0.50f, h * 0.10f)
                            lineTo(w * 0.86f, h * 0.25f)
                            lineTo(w * 0.80f, h * 0.62f)
                            lineTo(w * 0.50f, h * 0.90f)
                            lineTo(w * 0.20f, h * 0.62f)
                            lineTo(w * 0.14f, h * 0.25f)
                            close()
                        }
                        drawPath(shield, Color.White, style = st)
                        drawCircle(Color.White, radius = 2.3.dp.toPx(), center = Offset(w * 0.50f, h * 0.48f))
                    }
                    RoadHazardType.ROAD_CLOSED -> {
                        drawCircle(Color.White, radius = w * 0.41f, style = st)
                        drawLine(Color.White, Offset(w * 0.22f, h * 0.50f), Offset(w * 0.78f, h * 0.50f), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    }
                    RoadHazardType.NATURAL_DISASTER -> {
                        val slope = Path().apply {
                            moveTo(w * 0.14f, h * 0.54f)
                            lineTo(w * 0.36f, h * 0.18f)
                            lineTo(w * 0.60f, h * 0.54f)
                        }
                        drawPath(slope, Color.White, style = st)
                        for (rowY in listOf(0.68f, 0.84f)) {
                            val wave = Path().apply {
                                moveTo(w * 0.12f, h * rowY)
                                cubicTo(w * 0.32f, h * (rowY - 0.12f), w * 0.52f, h * (rowY + 0.12f), w * 0.88f, h * rowY)
                            }
                            drawPath(wave, Color.White, style = st)
                        }
                    }
                    RoadHazardType.ROAD_WORKS -> {
                        val cone = Path().apply {
                            moveTo(w * 0.50f, h * 0.15f)
                            lineTo(w * 0.78f, h * 0.82f)
                            lineTo(w * 0.22f, h * 0.82f)
                            close()
                        }
                        drawPath(cone, Color.White, style = st)
                        drawLine(Color.White, Offset(w * 0.36f, h * 0.60f), Offset(w * 0.64f, h * 0.60f), strokeWidth = 2.dp.toPx())
                    }
                }
            }
        }
    }
}

@Composable
private fun HazardSubOptionMiniIcon(
    sub: HazardSubOption,
    tint: Color,
) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val st = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (sub) {
            HazardSubOption.POTHOLE -> {
                val p = Path().apply {
                    moveTo(w * 0.10f, h * 0.54f)
                    lineTo(w * 0.30f, h * 0.78f)
                    lineTo(w * 0.52f, h * 0.62f)
                    lineTo(w * 0.72f, h * 0.80f)
                    lineTo(w * 0.90f, h * 0.54f)
                }
                drawPath(p, tint, style = st)
            }
            HazardSubOption.OBJECT -> {
                drawCircle(tint, radius = w * 0.38f, style = st)
                drawCircle(tint, radius = w * 0.14f, style = st)
            }
            HazardSubOption.ANIMAL -> {
                drawCircle(tint, radius = w * 0.22f, center = Offset(w * 0.50f, h * 0.64f))
                for (cx in listOf(0.24f, 0.42f, 0.58f, 0.76f)) {
                    drawCircle(tint, radius = w * 0.09f, center = Offset(w * cx, h * 0.32f))
                }
            }
            HazardSubOption.POLICE_VISIBLE -> {
                drawArc(tint, startAngle = 195f, sweepAngle = 150f, useCenter = false, style = st)
                drawArc(tint, startAngle = 15f, sweepAngle = 150f, useCenter = false, style = st)
                drawCircle(tint, radius = w * 0.15f, center = Offset(w * 0.50f, h * 0.50f))
            }
            HazardSubOption.POLICE_HIDDEN -> {
                drawArc(tint, startAngle = 195f, sweepAngle = 150f, useCenter = false, style = st)
                drawLine(tint, Offset(w * 0.16f, h * 0.84f), Offset(w * 0.84f, h * 0.16f), strokeWidth = 2.0.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(tint, radius = w * 0.13f, center = Offset(w * 0.50f, h * 0.50f), style = st)
            }
        }
    }
}

@Composable
private fun AndroidAutoReadinessDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf(CarAutoReadiness.inspect(context)) }

    // Semak semula status secara langsung setiap kali pengguna kembali dari skrin Tetapan / King Installer
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = CarAutoReadiness.inspect(context)
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Pengaktifan Penuh Android Auto Malaysia",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                softWrap = true,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (status.isReadyForCar) Color(0xFFECFDF5) else Color(0xFFFFFBEB),
                    border = BorderStroke(
                        1.4.dp,
                        if (status.isReadyForCar) Color(0xFF10B981) else Color(0xFFF59E0B),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (status.isReadyForCar) {
                                "STATUS: SEDIA UNTUK SKRIN KERETA ANDROID AUTO"
                            } else {
                                "STATUS: PERLU PENDAFTARAN PEMASANG PLAY STORE"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (status.isReadyForCar) Color(0xFF065F46) else Color(0xFFB45309),
                            softWrap = true,
                        )
                        val gmsStatus = when {
                            status.playServicesIsSystem -> "Sistem Rasmi (OK)"
                            status.playServicesInstalled -> "Sandboxed"
                            else -> "Tiada"
                        }
                        val autoStatus = if (status.androidAutoInstalled) "Dipasang (OK)" else "Tidak ditemui"
                        val bgLocStatus = if (status.backgroundLocationGranted) "Sepanjang Masa (OK)" else "Perlu 'Allow all the time'"
                        val batStatus = if (status.batteryUnrestricted) "Tiada Sekatan (OK)" else "Perlu 'Unrestricted'"
                        val instPkg = status.installingPackage ?: "sideload biasa"
                        val initPkg = status.initiatingPackage ?: "sideload biasa"

                        Text(text = "1. Google Play Services: $gmsStatus", style = MaterialTheme.typography.bodySmall, softWrap = true)
                        Text(text = "2. Aplikasi Android Auto: $autoStatus", style = MaterialTheme.typography.bodySmall, softWrap = true)
                        Text(text = "3. GPS Latar Belakang: $bgLocStatus", style = MaterialTheme.typography.bodySmall, softWrap = true)
                        Text(text = "4. Optimasi Bateri: $batStatus", style = MaterialTheme.typography.bodySmall, softWrap = true)
                        Text(text = "5. Pemasang (Installer): $instPkg / $initPkg", style = MaterialTheme.typography.bodySmall, softWrap = true)
                    }
                }

                Text(
                    text = "Panduan Pantas Pengguna Malaysia (Proton / Perodua / Honda / Toyota / Player Android):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF065F46),
                    softWrap = true,
                )
                Text(
                    text = "- Langkah A: Benarkan Bateri 'Tiada Sekatan' & Lokasi 'Sepanjang Masa' supaya peta kereta terus bergerak apabila skrin telefon terkunci.",
                    style = MaterialTheme.typography.bodySmall,
                    softWrap = true,
                )
                Text(
                    text = "- Langkah B: Android Auto menyembunyikan aplikasi navigasi luar Play Store melainkan dipasang melalui King Installer dengan kod pakej 'com.android.vending'. Tekan butang Kongsi APK di bawah (kod 'com.android.vending' disalin automatik ke clipboard anda!).",
                    style = MaterialTheme.typography.bodySmall,
                    softWrap = true,
                )
                Text(
                    text = "- Langkah C: Dalam Tetapan Android Auto -> ketik Version 10 kali -> Developer settings -> aktifkan 'Unknown sources' & set Application Mode ke 'Developer', kemudian Force Stop Android Auto sekali.",
                    style = MaterialTheme.typography.bodySmall,
                    softWrap = true,
                )

                if (!status.batteryUnrestricted) {
                    FilledTonalButton(
                        onClick = { CarAutoReadiness.requestUnrestrictedBattery(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("1. Benarkan Bateri Tanpa Sekatan (Wajib Kereta)", softWrap = true)
                    }
                }

                if (!status.backgroundLocationGranted) {
                    FilledTonalButton(
                        onClick = { CarAutoReadiness.openAppDetailsSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("2. Set Lokasi 'Allow All The Time'", softWrap = true)
                    }
                }

                Button(
                    onClick = { CarAutoReadiness.shareInstalledApkForKingInstaller(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Kongsi APK ke King Installer (Salin com.android.vending)",
                        fontWeight = FontWeight.Bold,
                        softWrap = true,
                    )
                }

                if (!status.kingInstallerPresent) {
                    OutlinedButton(
                        onClick = { CarAutoReadiness.openKingInstallerDownloadPage(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Muat Turun King Installer (GitHub Rasmi)", softWrap = true)
                    }
                }

                OutlinedButton(
                    onClick = { CarAutoReadiness.openAndroidAutoSettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Buka Tetapan Android Auto Telefon", softWrap = true)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Selesai", fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
private fun QuickTagAddressEditorDialog(
    initialTag: SavedQuickTag,
    currentGpsLocation: Location?,
    currentSelectedDestination: NavigationDestination?,
    currentSelectedAddress: String,
    onDismiss: () -> Unit,
    onSave: (QuickTagSlot, String, String, Double, Double) -> Unit,
    onClear: (QuickTagSlot) -> Unit,
    autoCollapseTrigger: Int = 0,
    onHeightChangedDp: ((androidx.compose.ui.unit.Dp) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var labelText by remember(initialTag) { mutableStateOf(initialTag.customLabel) }
    var searchAddressText by remember(initialTag) { mutableStateOf(initialTag.addressLine) }
    var pickedLat by remember(initialTag) { mutableStateOf(initialTag.latitude) }
    var pickedLon by remember(initialTag) { mutableStateOf(initialTag.longitude) }
    var searchResults by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    ResizableMapBottomSheet(
        title = "Tetapkan ${initialTag.slot.defaultTitle}",
        modifier = modifier,
        initialPreset = SheetSnapPreset.HALF,
        peekHeightDp = 148.dp,
        autoCollapseTrigger = autoCollapseTrigger,
        onHeightChangedDp = onHeightChangedDp,
        onDismiss = onDismiss,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
                OutlinedTextField(
                    value = labelText,
                    onValueChange = { labelText = it },
                    label = { Text("Nama Paparan Lokasi", softWrap = true) },
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = searchAddressText,
                    onValueChange = { next ->
                        searchAddressText = next
                        if (next.trim().length >= 3) {
                            scope.launch {
                                delay(350)
                                isSearching = true
                                searchResults = runCatching {
                                    withContext(Dispatchers.IO) {
                                        fetchAutocompleteSuggestions(next.trim(), currentGpsLocation)
                                    }
                                }.getOrDefault(emptyList()).take(5)
                                isSearching = false
                            }
                        } else {
                            searchResults = emptyList()
                        }
                    },
                    label = { Text("Cari atau Edit Alamat Malaysia", softWrap = true) },
                    placeholder = { Text(initialTag.slot.hintAddress, softWrap = true) },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isSearching) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                searchResults.forEach { cand ->
                    Surface(
                        onClick = {
                            searchAddressText = cand.fullAddress ?: cand.subtitle.ifBlank { cand.title }
                            if (labelText == initialTag.slot.defaultTitle || labelText.isBlank()) {
                                labelText = cand.title
                            }
                            pickedLat = cand.latitude
                            pickedLon = cand.longitude
                            searchResults = emptyList()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(cand.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, softWrap = true)
                            val qtDist = cand.distanceMeters?.let { formatDistance(it) }
                            val qtSub = listOfNotNull(qtDist, cand.subtitle.takeIf { it.isNotBlank() }).joinToString(" | ")
                            if (qtSub.isNotBlank()) {
                                Text(qtSub, style = MaterialTheme.typography.labelSmall, softWrap = true)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (currentGpsLocation != null) {
                        OutlinedButton(
                            onClick = {
                                pickedLat = currentGpsLocation.latitude
                                pickedLon = currentGpsLocation.longitude
                                if (searchAddressText.isBlank()) {
                                    searchAddressText = String.format(
                                        Locale.US,
                                        "Lokasi GPS Semasa (%.5f, %.5f)",
                                        currentGpsLocation.latitude,
                                        currentGpsLocation.longitude,
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Guna GPS Semasa", style = MaterialTheme.typography.labelSmall, softWrap = true)
                        }
                    }
                    if (currentSelectedDestination != null) {
                        OutlinedButton(
                            onClick = {
                                pickedLat = currentSelectedDestination.latitude
                                pickedLon = currentSelectedDestination.longitude
                                labelText = currentSelectedDestination.name
                                searchAddressText = currentSelectedAddress.ifBlank { currentSelectedDestination.name }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Guna Pin Peta", style = MaterialTheme.typography.labelSmall, softWrap = true)
                        }
                    }
                }

                if (pickedLat != null && pickedLon != null) {
                    Text(
                        text = String.format(Locale.US, "Koordinat tersimpan: %.5f, %.5f", pickedLat, pickedLon),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF059669),
                        fontWeight = FontWeight.SemiBold,
                        softWrap = true,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (initialTag.isConfigured) {
                        OutlinedButton(
                            onClick = { onClear(initialTag.slot) },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        ) {
                            Text("Padam", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.42f),
                    ) {
                        Text("Batal", softWrap = true)
                    }
                    Button(
                        enabled = pickedLat != null && pickedLon != null,
                        onClick = {
                            val lat = pickedLat ?: return@Button
                            val lon = pickedLon ?: return@Button
                            onSave(
                                initialTag.slot,
                                labelText.ifBlank { initialTag.slot.defaultTitle },
                                searchAddressText,
                                lat,
                                lon,
                            )
                        },
                        modifier = Modifier.weight(0.58f),
                    ) {
                        Text("Simpan Alamat", fontWeight = FontWeight.Bold, softWrap = true)
                    }
                }
            }
        }
}

@Composable
private fun PrayerInterceptTextOverlay(
    overlay: LivePrayerOverlayModel?,
    now: ZonedDateTime,
    isDarkMap: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val halo = Shadow(
        color = if (isDarkMap) Color(0xFF020617) else Color.White,
        offset = Offset.Zero,
        blurRadius = 11f,
    )

    if (overlay == null) {
        Row(
            modifier = Modifier.padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = AppVectorIcons.moonStar,
                contentDescription = null,
                tint = Color(0xFF065F46),
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "Mengira waktu solat & lokasi masjid...",
                color = Color(0xFF065F46),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = halo,
                ),
                softWrap = true,
            )
        }
        return
    }

    val remainingSeconds = overlay.targetDateTime?.let {
        Duration.between(now, it).seconds.coerceAtLeast(0L)
    } ?: 0L

    val hours = remainingSeconds / 3600L
    val minutes = (remainingSeconds % 3600L) / 60L
    val seconds = remainingSeconds % 60L
    val etaHms = String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)

    val statusColor = when {
        remainingSeconds <= 900L -> if (isDarkMap) Color(0xFFFCA5A5) else Color(0xFFB71C1C)
        remainingSeconds <= 2100L -> if (isDarkMap) Color(0xFFFDE68A) else Color(0xFFB45309)
        else -> if (isDarkMap) Color(0xFF6EE7B7) else Color(0xFF065F46)
    }
    val mosqueLineColor = if (isDarkMap) Color(0xFF93C5FD) else Color(0xFF1E3A8A)

    Column(
        modifier = Modifier
            .padding(top = 2.dp)
            .let { base -> if (onClick != null) base.clickable { onClick() } else base },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Baris 1: Icon Bulan Bintang : Waktu solat sasaran (mengikut Jamak Takdim / Takhir / Biasa)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = AppVectorIcons.moonStar,
                contentDescription = "Waktu solat seterusnya",
                tint = statusColor,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = ": ${overlay.titleLine}",
                color = statusColor,
                fontSize = 12.5.sp,
                lineHeight = 15.sp,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = halo,
                ),
                softWrap = true,
            )
        }

        // Baris 2: Icon Jam : ETA masa dalam format H:mm:ss solat sasaran
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = AppVectorIcons.clock,
                contentDescription = "ETA solat seterusnya",
                tint = statusColor,
                modifier = Modifier.size(15.dp),
            )
            val badgePart = overlay.modeBadge?.let { " ($it)" }.orEmpty()
            Text(
                text = ": $etaHms$badgePart",
                color = statusColor,
                fontSize = 12.2.sp,
                lineHeight = 15.sp,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = halo,
                ),
                softWrap = true,
            )
        }

        // Baris 3: Icon Masjid : Nama Lokasi Masjid Singgah Solat atau Masjid berdekatan ketika masuk waktu
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = AppVectorIcons.mosque,
                contentDescription = "Masjid sepanjang perjalanan",
                tint = mosqueLineColor,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(15.dp),
            )
            Text(
                text = ": ${overlay.mosqueLine}",
                color = mosqueLineColor,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = halo,
                ),
                softWrap = true,
            )
        }
    }
}

private suspend fun computePrayerInterceptForecast(
    driverOrigin: RoutePoint,
    target: NavigationDestination,
    plan: RoutePlan?,
    liveRemainingSeconds: Long,
    nowZdt: ZonedDateTime,
    zones: List<JakimZone>,
    zoneResolver: JakimZoneResolver,
    prayerRepo: JakimPrayerTimesRepository,
    mosqueRepo: NearbyPrayerPlacesRepository,
): PrayerInterceptForecast? {
    val targetPt = RoutePoint(target.latitude, target.longitude)
    val date = nowZdt.toLocalDate()

    suspend fun resolveUpcomingAt(pt: RoutePoint): Triple<JakimZone, String, ZonedDateTime>? {
        val z = withContext(Dispatchers.Default) {
            zoneResolver.findZone(pt.latitude, pt.longitude, zones)
        } ?: zones.firstOrNull() ?: return null
        val todayDay = runCatching { prayerRepo.today(z, date).day }.getOrNull() ?: return null
        val tomorrowDay = runCatching { prayerRepo.today(z, date.plusDays(1)).day }.getOrNull()
        val next = PrayerScheduleHelper.nextPrayerTime(todayDay, tomorrowDay, date, nowZdt) ?: return null
        return Triple(z, next.first, next.second)
    }

    val originPrayer = resolveUpcomingAt(driverOrigin) ?: return null
    val initialSecondsUntilPrayer = Duration.between(nowZdt, originPrayer.third).seconds.coerceAtLeast(0L)

    val nearestGeomIdx = if (plan != null && plan.geometry.isNotEmpty()) {
        plan.geometry.indices.minByOrNull { idx -> haversineMeters(driverOrigin, plan.geometry[idx]) } ?: 0
    } else 0

    val remainingRouteMeters = if (plan != null && plan.geometry.size >= 2) {
        remainingPolylineDistance(driverOrigin, plan.geometry, nearestGeomIdx)
    } else {
        (haversineMeters(driverOrigin, targetPt) * 1.32f).toDouble()
    }

    val totalTravelSeconds = when {
        liveRemainingSeconds > 0L -> liveRemainingSeconds
        plan != null && plan.distanceMeters > 1.0 ->
            (plan.durationSeconds * (remainingRouteMeters / plan.distanceMeters)).toLong().coerceAtLeast(1L)
        plan != null && plan.durationSeconds > 0.0 -> plan.durationSeconds.toLong()
        else -> (remainingRouteMeters / 19.5).toLong().coerceAtLeast(1L)
    }

    val destPrayer = resolveUpcomingAt(targetPt) ?: originPrayer
    val destSecondsUntilPrayer = Duration.between(nowZdt, destPrayer.third).seconds.coerceAtLeast(0L)

    val arrivesBeforePrayer = initialSecondsUntilPrayer >= totalTravelSeconds &&
        destSecondsUntilPrayer >= totalTravelSeconds

    val finalZone: JakimZone
    val finalPrayerName: String
    val finalPrayerTime: ZonedDateTime
    val finalInterceptPoint: RoutePoint
    val areaLabel: String

    if (arrivesBeforePrayer) {
        finalZone = destPrayer.first
        finalPrayerName = destPrayer.second
        finalPrayerTime = destPrayer.third
        finalInterceptPoint = targetPt
        areaLabel = target.name
    } else {
        val firstPassPoint = interpolatePointAlongRoute(
            driverOrigin = driverOrigin,
            targetPt = targetPt,
            plan = plan,
            nearestGeomIdx = nearestGeomIdx,
            remainingMeters = remainingRouteMeters,
            secondsIntoDrive = initialSecondsUntilPrayer,
            totalTravelSeconds = totalTravelSeconds,
        )
        val midPrayer = resolveUpcomingAt(firstPassPoint) ?: originPrayer
        val midSecondsUntilPrayer = Duration.between(nowZdt, midPrayer.third).seconds.coerceAtLeast(0L)

        if (midSecondsUntilPrayer >= totalTravelSeconds) {
            finalZone = destPrayer.first
            finalPrayerName = destPrayer.second
            finalPrayerTime = destPrayer.third
            finalInterceptPoint = targetPt
            areaLabel = target.name
        } else {
            finalZone = midPrayer.first
            finalPrayerName = midPrayer.second
            finalPrayerTime = midPrayer.third
            finalInterceptPoint = interpolatePointAlongRoute(
                driverOrigin = driverOrigin,
                targetPt = targetPt,
                plan = plan,
                nearestGeomIdx = nearestGeomIdx,
                remainingMeters = remainingRouteMeters,
                secondsIntoDrive = midSecondsUntilPrayer,
                totalTravelSeconds = totalTravelSeconds,
            )
            val fallbackRoad = findNearestStepRoad(plan, finalInterceptPoint)
            areaLabel = withContext(Dispatchers.IO) {
                resolveReverseAreaName(finalInterceptPoint.latitude, finalInterceptPoint.longitude)
            } ?: fallbackRoad ?: finalZone.name
        }
    }

    val minsLeft = Duration.between(nowZdt, finalPrayerTime).toMinutes().coerceAtLeast(0L)

    var mosques = mosqueRepo.findAroundPoint(
        latitude = finalInterceptPoint.latitude,
        longitude = finalInterceptPoint.longitude,
        radiusMeters = 8_000,
        limit = 3,
    )
    if (mosques.size < 2) {
        val wider = mosqueRepo.findAroundPoint(
            latitude = finalInterceptPoint.latitude,
            longitude = finalInterceptPoint.longitude,
            radiusMeters = 16_000,
            limit = 3,
        )
        if (wider.size > mosques.size) mosques = wider
    }

    return PrayerInterceptForecast(
        prayerName = finalPrayerName,
        prayerClock = TimeFormat12h.format(finalPrayerTime),
        prayerDateTime = finalPrayerTime,
        zoneCode = finalZone.code,
        minutesUntilPrayer = minsLeft,
        arrivesBeforePrayer = finalInterceptPoint == targetPt && minsLeft * 60L >= totalTravelSeconds - 30L,
        estimatedAreaLabel = areaLabel,
        interceptPoint = finalInterceptPoint,
        nearbyMosques = mosques.take(3),
        loading = false,
    )
}

private fun remainingPolylineDistance(
    here: RoutePoint,
    geometry: List<RoutePoint>,
    nearestIdx: Int,
): Double {
    if (geometry.isEmpty()) return 0.0
    val start = nearestIdx.coerceIn(geometry.indices)
    var total = haversineMeters(here, geometry[start]).toDouble()
    for (i in start until geometry.lastIndex) {
        total += haversineMeters(geometry[i], geometry[i + 1]).toDouble()
    }
    return total
}

private fun interpolatePointAlongRoute(
    driverOrigin: RoutePoint,
    targetPt: RoutePoint,
    plan: RoutePlan?,
    nearestGeomIdx: Int,
    remainingMeters: Double,
    secondsIntoDrive: Long,
    totalTravelSeconds: Long,
): RoutePoint {
    if (secondsIntoDrive <= 0L) return driverOrigin
    if (totalTravelSeconds <= 0L || secondsIntoDrive >= totalTravelSeconds) return targetPt

    val fraction = (secondsIntoDrive.toDouble() / totalTravelSeconds.toDouble()).coerceIn(0.0, 1.0)
    val geometry = plan?.geometry
    if (geometry.isNullOrEmpty() || geometry.size < 2) {
        return RoutePoint(
            latitude = driverOrigin.latitude + (targetPt.latitude - driverOrigin.latitude) * fraction,
            longitude = driverOrigin.longitude + (targetPt.longitude - driverOrigin.longitude) * fraction,
        )
    }

    val steps = plan.steps
    if (steps.size >= 2 && nearestGeomIdx <= 2) {
        val totalStepSec = steps.sumOf { it.durationSeconds }
        if (totalStepSec > 1.0) {
            val targetStepSec = totalStepSec * fraction
            var accSec = 0.0
            for (i in 0 until steps.lastIndex) {
                val segDur = steps[i].durationSeconds.coerceAtLeast(0.0)
                if (accSec + segDur >= targetStepSec && segDur > 0.0) {
                    val localFrac = ((targetStepSec - accSec) / segDur).coerceIn(0.0, 1.0)
                    val a = steps[i].point
                    val b = steps[i + 1].point
                    val approx = RoutePoint(
                        latitude = a.latitude + (b.latitude - a.latitude) * localFrac,
                        longitude = a.longitude + (b.longitude - a.longitude) * localFrac,
                    )
                    return geometry.minByOrNull { pt -> haversineMeters(approx, pt) } ?: approx
                }
                accSec += segDur
            }
        }
    }

    val targetDistMeters = remainingMeters * fraction
    val startIdx = nearestGeomIdx.coerceIn(geometry.indices)
    var walked = 0.0
    var prevPt = driverOrigin
    for (i in startIdx..geometry.lastIndex) {
        val nextPt = geometry[i]
        val segLen = haversineMeters(prevPt, nextPt).toDouble()
        if (walked + segLen >= targetDistMeters && segLen > 0.1) {
            val segFrac = ((targetDistMeters - walked) / segLen).coerceIn(0.0, 1.0)
            return RoutePoint(
                latitude = prevPt.latitude + (nextPt.latitude - prevPt.latitude) * segFrac,
                longitude = prevPt.longitude + (nextPt.longitude - prevPt.longitude) * segFrac,
            )
        }
        walked += segLen
        prevPt = nextPt
    }
    return geometry.last()
}

private fun findNearestStepRoad(plan: RoutePlan?, pt: RoutePoint): String? {
    val steps = plan?.steps?.filter { it.road.isNotBlank() } ?: return null
    return steps.minByOrNull { haversineMeters(it.point, pt) }?.road
}

private fun resolveReverseAreaName(lat: Double, lon: Double): String? {
    val cacheKey = String.format(Locale.US, "%.2f,%.2f", lat, lon)
    reverseAreaCache[cacheKey]?.let { return it }

    val url = String.format(
        Locale.US,
        "https://nominatim.openstreetmap.org/reverse?lat=%.5f&lon=%.5f&zoom=13&format=json&addressdetails=1",
        lat,
        lon,
    )
    val body = requestNominatimJson(url) ?: return null
    val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
    val addr = obj.optJSONObject("address") ?: return null

    val primary = listOf("town", "suburb", "city_district", "municipality", "village", "city", "county")
        .map { addr.optString(it).trim() }
        .firstOrNull { it.isNotEmpty() }
    val state = addr.optString("state").trim()

    val label = when {
        !primary.isNullOrBlank() && state.isNotBlank() && !primary.equals(state, ignoreCase = true) ->
            "$primary, ${shortenStateName(state)}"
        !primary.isNullOrBlank() -> primary
        obj.optString("name").isNotBlank() -> obj.optString("name").trim()
        else -> null
    }
    if (!label.isNullOrBlank()) {
        if (reverseAreaCache.size > 64) reverseAreaCache.clear()
        reverseAreaCache[cacheKey] = label
    }
    return label
}

private fun shortenStateName(state: String): String = when {
    state.contains("Negeri Sembilan", ignoreCase = true) -> "N. Sembilan"
    state.contains("Kuala Lumpur", ignoreCase = true) -> "KL"
    state.contains("Pulau Pinang", ignoreCase = true) || state.contains("Penang", ignoreCase = true) -> "P. Pinang"
    state.contains("Terengganu", ignoreCase = true) -> "Terengganu"
    else -> state.replace("Wilayah Persekutuan ", "", ignoreCase = true).trim()
}

private fun fetchOpenMapPlaceDetails(
    fallbackTitle: String,
    lat: Double,
    lon: Double,
    osmType: String?,
    osmId: Long?,
): SelectedPlaceInfo? {
    val osmPrefix = when (osmType?.lowercase()) {
        "node", "n" -> "N"
        "way", "w" -> "W"
        "relation", "r" -> "R"
        else -> null
    }

    var baseInfo: SelectedPlaceInfo? = null
    if (osmPrefix != null && osmId != null && osmId > 0L) {
        val lookupUrl = "https://nominatim.openstreetmap.org/lookup?osm_ids=$osmPrefix$osmId&format=json&addressdetails=1&extratags=1&namedetails=1"
        requestNominatimJson(lookupUrl)?.let { body ->
            val arr = runCatching { JSONArray(body) }.getOrNull()
            if (arr != null && arr.length() > 0) {
                baseInfo = parseNominatimPlaceDetail(arr.getJSONObject(0), fallbackTitle, lat, lon)
            }
        }
    }

    if (baseInfo == null) {
        val reverseUrl = String.format(
            Locale.US,
            "https://nominatim.openstreetmap.org/reverse?lat=%.6f&lon=%.6f&zoom=18&format=json&addressdetails=1&extratags=1&namedetails=1",
            lat,
            lon,
        )
        requestNominatimJson(reverseUrl)?.let { body ->
            val obj = runCatching { JSONObject(body) }.getOrNull()
            if (obj != null && !obj.has("error")) {
                baseInfo = parseNominatimPlaceDetail(obj, fallbackTitle, lat, lon)
            }
        }
    }

    val effectiveType = baseInfo?.osmType ?: osmType
    val effectiveId = baseInfo?.osmId ?: osmId
    val overpassTags = runCatching { fetchOverpassElementTags(effectiveType, effectiveId, lat, lon) }.getOrNull()

    return if (overpassTags != null) {
        mergeWithOverpassTags(
            base = baseInfo ?: SelectedPlaceInfo(
                title = fallbackTitle,
                categoryLabel = "Lokasi Peta",
                fullAddress = "",
                latitude = lat,
                longitude = lon,
                osmType = effectiveType,
                osmId = effectiveId,
            ),
            tags = overpassTags,
        )
    } else {
        baseInfo
    }
}

private fun fetchOverpassElementTags(
    osmType: String?,
    osmId: Long?,
    lat: Double,
    lon: Double,
): JSONObject? {
    val cleanType = osmType?.lowercase()?.takeIf { it in listOf("node", "way", "relation") }
    val query = if (cleanType != null && osmId != null && osmId > 0L) {
        "[out:json][timeout:8];$cleanType($osmId);out tags;"
    } else {
        String.format(Locale.US, "[out:json][timeout:8];nwr(around:30,%.6f,%.6f)['name'];out tags 1;", lat, lon)
    }
    val conn = URL("https://overpass-api.de/api/interpreter").openConnection() as HttpURLConnection
    conn.requestMethod = "POST"
    conn.connectTimeout = 6000
    conn.readTimeout = 8000
    conn.doOutput = true
    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
    conn.setRequestProperty("Accept", "application/json")
    conn.setRequestProperty("User-Agent", "LaluMana/4.0.0 Android")
    return try {
        val body = "data=" + URLEncoder.encode(query, Charsets.UTF_8.name())
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return null
        val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val elements = JSONObject(json).optJSONArray("elements") ?: return null
        if (elements.length() == 0) null else elements.getJSONObject(0).optJSONObject("tags")
    } finally {
        conn.disconnect()
    }
}

private fun mergeWithOverpassTags(base: SelectedPlaceInfo, tags: JSONObject): SelectedPlaceInfo {
    val operator = tags.optString("operator").trim()
    val brand = tags.optString("brand").trim()
    val altName = tags.optString("alt_name").trim()
    val opLabel = listOfNotNull(
        brand.takeIf { it.isNotEmpty() && !it.equals(base.title, ignoreCase = true) }?.let { "Jenama: $it" },
        operator.takeIf { it.isNotEmpty() && !it.equals(brand, ignoreCase = true) }?.let { "Pengendali: $it" },
        altName.takeIf { it.isNotEmpty() && brand.isEmpty() && operator.isEmpty() }?.let { "Juga dikenali: $it" },
    ).joinToString(" | ").ifBlank { base.operatorOrBrand }

    val levelParts = buildList {
        tags.optString("level").trim().takeIf { it.isNotEmpty() }?.let { add("Aras $it") }
        tags.optString("building:levels").trim().takeIf { it.isNotEmpty() }?.let { add("$it tingkat") }
        tags.optString("capacity").trim().takeIf { it.isNotEmpty() }?.let { add("Kapasiti $it") }
    }.joinToString(" | ").ifBlank { base.levelInfo }

    val facilities = extractFacilitiesSummary(tags).ifBlank { base.facilitiesSummary }
    val hours = base.openingHours ?: tags.optString("opening_hours").takeIf { it.isNotBlank() }
    val phone = base.phone
        ?: tags.optString("phone").takeIf { it.isNotBlank() }
        ?: tags.optString("contact:phone").takeIf { it.isNotBlank() }
    val website = base.website
        ?: tags.optString("website").takeIf { it.isNotBlank() }
        ?: tags.optString("contact:website").takeIf { it.isNotBlank() }
    val desc = base.descriptionNote
        ?: tags.optString("description:ms").takeIf { it.isNotBlank() }
        ?: tags.optString("description").takeIf { it.isNotBlank() }

    return base.copy(
        operatorOrBrand = opLabel,
        levelInfo = levelParts,
        facilitiesSummary = facilities,
        openingHours = hours,
        phone = phone,
        website = website,
        descriptionNote = desc,
    )
}

private fun extractFacilitiesSummary(tags: JSONObject?): String {
    if (tags == null) return ""
    val items = buildList {
        if (tags.optString("diet:halal") in listOf("yes", "only")) add("Halal")
        if (tags.optString("wudu") == "yes") add("Tempat wuduk")
        if (tags.optString("air_conditioning") == "yes") add("Berhawa dingin")
        if (tags.optString("wheelchair") in listOf("yes", "limited")) add("Mesra OKU")
        if (tags.optString("internet_access") in listOf("wlan", "yes", "wifi")) add("Wi-Fi")
        if (tags.optString("toilets") == "yes" || tags.optString("toilets:wheelchair") == "yes") add("Tandas")
        if (tags.optString("parking").isNotBlank() && tags.optString("parking") != "no") add("Parkir")
        if (tags.optString("fee") == "no") add("Akses percuma")
        tags.optString("denomination").takeIf { it.isNotBlank() }?.let {
            add(it.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) })
        }
    }
    return items.distinct().joinToString(" | ")
}

private fun requestNominatimJson(url: String): String? {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 7000
    conn.readTimeout = 7000
    conn.setRequestProperty("Accept", "application/json")
    conn.setRequestProperty("Accept-Language", "ms,en")
    conn.setRequestProperty("User-Agent", "LaluMana/4.0.0 Android")
    return try {
        if (conn.responseCode !in 200..299) null
        else conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally {
        conn.disconnect()
    }
}

private fun parseNominatimPlaceDetail(
    item: JSONObject,
    fallbackTitle: String,
    lat: Double,
    lon: Double,
): SelectedPlaceInfo {
    val namedetails = item.optJSONObject("namedetails")
    val resolvedName = namedetails?.optString("name:ms")?.takeIf { it.isNotBlank() }
        ?: item.optString("name").takeIf { it.isNotBlank() }
        ?: namedetails?.optString("name")?.takeIf { it.isNotBlank() }
        ?: fallbackTitle

    val display = item.optString("display_name", "")
    val fullAddress = display.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals(resolvedName, ignoreCase = true) }
        .joinToString(", ")

    val osmClass = item.optString("class", item.optString("category", ""))
    val osmValue = item.optString("type", "")
    val categoryLabel = formatOsmCategory(osmClass, osmValue, resolvedName)

    val extratags = item.optJSONObject("extratags")
    val openingHours = extratags?.optString("opening_hours")?.takeIf { it.isNotBlank() }
    val phone = (extratags?.optString("phone")?.takeIf { it.isNotBlank() }
        ?: extratags?.optString("contact:phone")?.takeIf { it.isNotBlank() })
    val website = (extratags?.optString("website")?.takeIf { it.isNotBlank() }
        ?: extratags?.optString("contact:website")?.takeIf { it.isNotBlank() })

    val operator = extratags?.optString("operator")?.trim().orEmpty()
    val brand = extratags?.optString("brand")?.trim().orEmpty()
    val opOrBrand = listOfNotNull(
        brand.takeIf { it.isNotEmpty() && !it.equals(resolvedName, ignoreCase = true) }?.let { "Jenama: $it" },
        operator.takeIf { it.isNotEmpty() && !it.equals(brand, ignoreCase = true) }?.let { "Pengendali: $it" },
    ).joinToString(" | ").takeIf { it.isNotBlank() }

    val levelParts = buildList {
        extratags?.optString("level")?.trim()?.takeIf { it.isNotEmpty() }?.let { add("Aras $it") }
        extratags?.optString("building:levels")?.trim()?.takeIf { it.isNotEmpty() }?.let { add("$it tingkat") }
        extratags?.optString("capacity")?.trim()?.takeIf { it.isNotEmpty() }?.let { add("Kapasiti $it") }
    }.joinToString(" | ").takeIf { it.isNotBlank() }

    val facilities = extractFacilitiesSummary(extratags).takeIf { it.isNotBlank() }
    val desc = (extratags?.optString("description:ms")?.takeIf { it.isNotBlank() }
        ?: extratags?.optString("description")?.takeIf { it.isNotBlank() })

    val rawOsmType = item.optString("osm_type").lowercase().takeIf { it in listOf("node", "way", "relation") }
    val rawOsmId = item.optLong("osm_id", 0L).takeIf { it > 0L }

    return SelectedPlaceInfo(
        title = resolvedName,
        categoryLabel = categoryLabel,
        fullAddress = fullAddress,
        latitude = lat,
        longitude = lon,
        osmType = rawOsmType,
        osmId = rawOsmId,
        operatorOrBrand = opOrBrand,
        facilitiesSummary = facilities,
        levelInfo = levelParts,
        openingHours = openingHours,
        phone = phone,
        website = website,
        descriptionNote = desc,
        loadingDetails = false,
    )
}

private fun formatOsmCategory(osmClass: String, osmValue: String, title: String): String {
    val c = osmClass.lowercase()
    val v = osmValue.lowercase()
    if (v == "place_of_worship" || title.contains("masjid", ignoreCase = true) || title.contains("surau", ignoreCase = true)) {
        return "Masjid / Tempat Ibadat"
    }
    return when {
        v in listOf("mall", "department_store", "supermarket") -> "Pusat Beli-Belah"
        c == "shop" -> "Kedai / Perniagaan"
        v in listOf("hotel", "motel", "guest_house", "hostel") -> "Hotel / Penginapan"
        c == "tourism" -> "Tarikan Pelancong"
        v in listOf("hospital", "clinic", "doctors", "pharmacy") -> "Hospital / Kesihatan"
        v in listOf("school", "university", "college", "kindergarten") -> "Institusi Pendidikan"
        v in listOf("restaurant", "cafe", "fast_food", "food_court") -> "Makan & Minum"
        v in listOf("fuel", "charging_station") -> "Stesen Minyak / Pengecas"
        v in listOf("station", "halt", "subway_entrance", "bus_station") || c == "railway" -> "Stesen Pengangkutan"
        c == "aeroway" || v == "aerodrome" -> "Lapangan Terbang"
        c == "leisure" || v == "park" -> "Taman & Rekreasi"
        c == "office" || v == "commercial" -> "Pejabat / Komersial"
        c == "building" -> "Bangunan"
        c == "highway" -> "Jalan Raya"
        v in listOf("suburb", "neighbourhood", "residential", "city", "town", "village") -> "Kawasan / Petempatan"
        v.isNotBlank() -> v.replace('_', ' ').replaceFirstChar { it.titlecase(Locale.getDefault()) }
        else -> "Lokasi Peta"
    }
}

private suspend fun fetchAutocompleteSuggestions(
    query: String,
    origin: Location?,
    maxRadiusMeters: Double? = null,
): List<PlaceSuggestion> = coroutineScope {
    val originPt = origin?.let { RoutePoint(it.latitude, it.longitude) }
    val tokens = SearchPrecisionRanker.tokenizeQuery(query)

    val offlineMosqueHits = MalaysiaOfflineMapManager.searchOfflineMosquesByText(
        context = LaluManaAppHolder.appContext,
        query = query,
        origin = originPt,
        limit = 10,
    ).map { m ->
        PlaceSuggestion(
            id = "offm_${m.id}",
            title = m.name,
            subtitle = "Masjid / Surau Offline OSM Malaysia",
            latitude = m.latitude,
            longitude = m.longitude,
            distanceMeters = if (originPt != null) m.distanceMeters.toDouble() else null,
            isMosque = true,
            categoryLabel = "Masjid / Surau Offline OSM",
            fullAddress = "${m.name}, Malaysia",
        )
    }

    val offlineFallback = MalaysiaOfflineGazetteer.search(query, originPt, limit = 8).map { (place, distM) ->
        PlaceSuggestion(
            id = "off_${place.name.hashCode()}",
            title = place.name,
            subtitle = place.stateArea,
            latitude = place.latitude,
            longitude = place.longitude,
            distanceMeters = distM,
            isMosque = place.isMosque,
            categoryLabel = if (place.isMosque) "Masjid Utama Malaysia" else "Bandar / Lokasi Malaysia",
            fullAddress = "${place.name}, ${place.stateArea}, Malaysia",
        )
    }

    val favMatches = FavouritePlacesRepository.searchFavourites(LaluManaAppHolder.appContext, query, originPt, limit = 6).map { (fav, distM) ->
        PlaceSuggestion(
            id = fav.id,
            title = fav.title,
            subtitle = "Kesukaan (${fav.category.labelMs})",
            latitude = fav.latitude,
            longitude = fav.longitude,
            distanceMeters = distM,
            isMosque = fav.category == FavouriteCategory.MOSQUE,
            categoryLabel = "Lokasi Kesukaan",
            fullAddress = fav.addressLine,
        )
    }

    val privateMatches = PrivatePlacesRepository.searchPrivate(LaluManaAppHolder.appContext, query, originPt, limit = 5).map { (priv, distM) ->
        PlaceSuggestion(
            id = priv.id,
            title = priv.title,
            subtitle = listOfNotNull("Peribadi (${priv.category.labelMs})", priv.note.takeIf { it.isNotBlank() }).joinToString(" | "),
            latitude = priv.latitude,
            longitude = priv.longitude,
            distanceMeters = distM,
            isMosque = false,
            categoryLabel = "Lokasi Peribadi",
            fullAddress = priv.addressLine,
        )
    }

    val overpassPoiDeferred = async {
        runCatching { SearchPrecisionRanker.fetchNearbyOverpassPoisIfApplicable(query, originPt, limit = 22, maxRadiusMeters = maxRadiusMeters) }
            .getOrDefault(emptyList())
            .map { hit ->
                PlaceSuggestion(
                    id = hit.id,
                    title = hit.title,
                    subtitle = hit.subtitle,
                    latitude = hit.latitude,
                    longitude = hit.longitude,
                    distanceMeters = hit.distanceMeters,
                    isMosque = hit.isMosque,
                    osmType = hit.osmType,
                    osmId = hit.osmId,
                    categoryLabel = hit.categoryLabel,
                    fullAddress = hit.fullAddress,
                )
            }
    }

    val googleDeferred = async {
        runCatching { GoogleHybridSearchEngine.searchMalaysiaHybrid(LaluManaAppHolder.appContext, query, originPt, limit = 10, maxRadiusMeters = maxRadiusMeters) }
            .getOrDefault(emptyList())
            .map { g ->
                PlaceSuggestion(
                    id = g.id,
                    title = g.title,
                    subtitle = g.subtitle,
                    latitude = g.latitude,
                    longitude = g.longitude,
                    distanceMeters = g.distanceMeters,
                    isMosque = g.isMosque,
                    categoryLabel = g.sourceBadge,
                    fullAddress = g.fullAddress,
                )
            }
    }

    val nominatimDeferred = async {
        val exact = runCatching { queryNominatimSuggestions(query, origin, strictLocalOnly = maxRadiusMeters != null) }.getOrDefault(emptyList())
        if (exact.size >= 4 || tokens.size < 2) {
            exact
        } else {
            val partials = ArrayList<PlaceSuggestion>()
            for (tok in tokens.filter { it.length >= 3 }.take(3)) {
                partials.addAll(runCatching { queryNominatimSuggestions(tok, origin, strictLocalOnly = maxRadiusMeters != null) }.getOrDefault(emptyList()))
            }
            exact + partials
        }
    }

    val photonDeferred = async {
        val exact = runCatching { queryPhotonSuggestions(query, origin) }.getOrDefault(emptyList())
        if (exact.size >= 4 || tokens.size < 2) {
            exact
        } else {
            val partials = ArrayList<PlaceSuggestion>()
            for (tok in tokens.filter { it.length >= 3 }.take(3)) {
                partials.addAll(runCatching { queryPhotonSuggestions(tok, origin) }.getOrDefault(emptyList()))
            }
            exact + partials
        }
    }

    val allCombined = mergeSuggestions(
        primary = overpassPoiDeferred.await() + privateMatches + favMatches + offlineMosqueHits,
        secondary = googleDeferred.await() + nominatimDeferred.await() + photonDeferred.await() + offlineFallback,
        maxPool = 60,
    )
    rankSuggestionsByNearestGeolocation(allCombined, originPt, query, maxRadiusMeters = maxRadiusMeters).take(16)
}

private fun rankSuggestionsByNearestGeolocation(
    items: List<PlaceSuggestion>,
    origin: RoutePoint?,
    queryText: String,
    maxRadiusMeters: Double? = null,
): List<PlaceSuggestion> {
    if (items.isEmpty()) return items
    val withUpdatedDist = items.map { item ->
        val computedDist = origin?.let {
            haversineMeters(it, RoutePoint(item.latitude, item.longitude)).toDouble()
        } ?: item.distanceMeters
        item.copy(distanceMeters = computedDist)
    }
    return SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
        items = withUpdatedDist,
        origin = origin,
        rawQuery = queryText,
        extractTitle = { it.title },
        extractSubtitle = { it.subtitle },
        extractAddress = { it.fullAddress.orEmpty() },
        extractCategory = { it.categoryLabel.orEmpty() },
        extractPoint = { RoutePoint(it.latitude, it.longitude) },
        maxRadiusMeters = maxRadiusMeters,
    ).take(16)
}

private fun queryNominatimSuggestions(
    query: String,
    origin: Location?,
    strictLocalOnly: Boolean = false,
): List<PlaceSuggestion> {
    if (origin != null) {
        val localBounded = queryNominatimUrl(query, origin, boundedLocal = true)
        if (strictLocalOnly || localBounded.size >= 4) return localBounded
        return localBounded + queryNominatimUrl(query, origin, boundedLocal = false)
    }
    return queryNominatimUrl(query, null, boundedLocal = false)
}

private fun queryNominatimUrl(query: String, origin: Location?, boundedLocal: Boolean): List<PlaceSuggestion> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val bboxParam = if (origin != null) {
        val span = if (boundedLocal) 0.27 else 0.75
        val minLon = (origin.longitude - span).coerceAtLeast(99.5)
        val maxLon = (origin.longitude + span).coerceAtMost(119.5)
        val minLat = (origin.latitude - span).coerceAtLeast(0.8)
        val maxLat = (origin.latitude + span).coerceAtMost(7.5)
        val boundedFlag = if (boundedLocal) "&bounded=1" else ""
        String.format(Locale.US, "&viewbox=%.4f,%.4f,%.4f,%.4f%s", minLon, maxLat, maxLon, minLat, boundedFlag)
    } else ""
    val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&addressdetails=1&extratags=1&limit=14&countrycodes=my$bboxParam"
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 7000
    connection.readTimeout = 7000
    connection.setRequestProperty("Accept", "application/json")
    connection.setRequestProperty("Accept-Language", "ms,en")
    connection.setRequestProperty("User-Agent", "LaluMana/4.0.0 Android")
    return try {
        if (connection.responseCode !in 200..299) return emptyList()
        val arr = JSONArray(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val lat = item.optString("lat").toDoubleOrNull() ?: continue
                val lon = item.optString("lon").toDoubleOrNull() ?: continue
                val display = item.optString("display_name", query)
                val segments = display.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val rawName = item.optString("name").trim()
                val title = when {
                    rawName.isNotEmpty() -> rawName
                    segments.size >= 2 && segments[0].all { it.isDigit() || it == '/' || it == '-' } ->
                        "${segments[0]}, ${segments[1]}"
                    segments.isNotEmpty() -> segments[0]
                    else -> query
                }
                val subtitle = segments
                    .filterNot { it.equals(title, ignoreCase = true) || it.equals("Malaysia", ignoreCase = true) }
                    .filterNot { it.length == 5 && it.all(Char::isDigit) }
                    .take(3)
                    .joinToString(", ")
                val fullAddr = segments
                    .filterNot { it.equals(title, ignoreCase = true) }
                    .joinToString(", ")
                val dist = origin?.let {
                    haversineMeters(RoutePoint(it.latitude, it.longitude), RoutePoint(lat, lon)).toDouble()
                }
                val osmClass = item.optString("class")
                val osmValue = item.optString("type")
                val isMosque = osmValue.equals("place_of_worship", ignoreCase = true) ||
                    title.contains("masjid", ignoreCase = true) ||
                    title.contains("surau", ignoreCase = true)
                val osmType = item.optString("osm_type").lowercase().takeIf { it in listOf("node", "way", "relation") }
                val osmId = item.optLong("osm_id", 0L).takeIf { it > 0L }
                val extratags = item.optJSONObject("extratags")

                add(
                    PlaceSuggestion(
                        id = "nom_${item.optLong("place_id", i.toLong())}",
                        title = title,
                        subtitle = subtitle,
                        latitude = lat,
                        longitude = lon,
                        distanceMeters = dist,
                        isMosque = isMosque,
                        osmType = osmType,
                        osmId = osmId,
                        categoryLabel = formatOsmCategory(osmClass, osmValue, title),
                        fullAddress = fullAddr,
                        openingHours = extratags?.optString("opening_hours")?.takeIf { it.isNotBlank() },
                        phone = extratags?.optString("phone")?.takeIf { it.isNotBlank() }
                            ?: extratags?.optString("contact:phone")?.takeIf { it.isNotBlank() },
                        website = extratags?.optString("website")?.takeIf { it.isNotBlank() }
                            ?: extratags?.optString("contact:website")?.takeIf { it.isNotBlank() },
                    )
                )
            }
        }
    } finally {
        connection.disconnect()
    }
}

private fun queryPhotonSuggestions(query: String, origin: Location?): List<PlaceSuggestion> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val bias = origin?.let {
        String.format(Locale.US, "&lat=%.5f&lon=%.5f", it.latitude, it.longitude)
    }.orEmpty()
    val url = "https://photon.komoot.io/api/?q=$encoded&limit=8&bbox=99.5,0.8,119.5,7.5$bias"
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 6000
    connection.readTimeout = 6000
    connection.setRequestProperty("Accept", "application/json")
    connection.setRequestProperty("User-Agent", "LaluMana/4.0.0 Android")
    return try {
        if (connection.responseCode !in 200..299) return emptyList()
        val root = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        val features = root.optJSONArray("features") ?: return emptyList()
        buildList {
            for (i in 0 until features.length()) {
                val feat = features.getJSONObject(i)
                val coords = feat.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                if (coords.length() < 2) continue
                val lon = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue

                val props = feat.optJSONObject("properties") ?: continue
                val countryCode = props.optString("countrycode")
                if (countryCode.isNotEmpty() && !countryCode.equals("MY", ignoreCase = true)) continue

                val name = props.optString("name").trim()
                val house = props.optString("housenumber").trim()
                val street = props.optString("street").trim()
                val postcode = props.optString("postcode").trim()
                val district = props.optString("district").trim().ifEmpty { props.optString("locality").trim() }
                val city = props.optString("city").trim()
                val state = props.optString("state").trim()

                val streetLabel = listOf(house, street).filter { it.isNotEmpty() }.joinToString(" ")
                val title = name.ifEmpty { streetLabel.ifEmpty { district.ifEmpty { city } } }
                if (title.isEmpty()) continue

                val subtitleParts = listOf(streetLabel, district, city, state)
                    .filter { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
                    .distinct()
                    .take(3)
                val fullAddressParts = listOf(streetLabel, district, postcode, city, state)
                    .filter { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
                    .distinct()
                val dist = origin?.let {
                    haversineMeters(RoutePoint(it.latitude, it.longitude), RoutePoint(lat, lon)).toDouble()
                }
                val osmKey = props.optString("osm_key")
                val osmVal = props.optString("osm_value")
                val osmTypeFull = when (props.optString("osm_type").uppercase()) {
                    "N" -> "node"
                    "W" -> "way"
                    "R" -> "relation"
                    else -> null
                }
                val osmId = props.optLong("osm_id", 0L).takeIf { it > 0L }
                val isMosque = osmVal.equals("place_of_worship", ignoreCase = true) ||
                    title.contains("masjid", ignoreCase = true) ||
                    title.contains("surau", ignoreCase = true)
                add(
                    PlaceSuggestion(
                        id = "pho_${osmId ?: i}_$i",
                        title = title,
                        subtitle = subtitleParts.joinToString(", "),
                        latitude = lat,
                        longitude = lon,
                        distanceMeters = dist,
                        isMosque = isMosque,
                        osmType = osmTypeFull,
                        osmId = osmId,
                        categoryLabel = formatOsmCategory(osmKey, osmVal, title),
                        fullAddress = fullAddressParts.joinToString(", "),
                    )
                )
            }
        }
    } finally {
        connection.disconnect()
    }
}

private fun mergeSuggestions(
    primary: List<PlaceSuggestion>,
    secondary: List<PlaceSuggestion>,
    maxPool: Int = 48,
): List<PlaceSuggestion> {
    val result = ArrayList<PlaceSuggestion>(maxPool)
    for (candidate in (primary + secondary)) {
        if (candidate.title.trim().equals("Malaysia", ignoreCase = true)) continue
        val isDuplicate = result.any { existing ->
            existing.title.equals(candidate.title, ignoreCase = true) &&
                haversineMeters(
                    RoutePoint(existing.latitude, existing.longitude),
                    RoutePoint(candidate.latitude, candidate.longitude),
                ) < 220f
        }
        if (!isDuplicate) {
            result.add(candidate)
            if (result.size >= maxPool) break
        }
    }
    return result
}



private fun haversineMeters(a: RoutePoint, b: RoutePoint): Float {
    val radius = 6_371_000.0
    val lat1 = Math.toRadians(a.latitude)
    val lat2 = Math.toRadians(b.latitude)
    val deltaLat = lat2 - lat1
    val deltaLon = Math.toRadians(b.longitude - a.longitude)
    val h = kotlin.math.sin(deltaLat / 2) * kotlin.math.sin(deltaLat / 2) +
        kotlin.math.cos(lat1) * kotlin.math.cos(lat2) * kotlin.math.sin(deltaLon / 2) * kotlin.math.sin(deltaLon / 2)
    return (2 * radius * kotlin.math.asin(kotlin.math.sqrt(h))).toFloat()
}

private fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.toInt()} m" else "%.1f km".format(meters / 1000.0)

private fun formatDuration(seconds: Double): String {
    val minutes = (seconds / 60).toInt().coerceAtLeast(1)
    return if (minutes < 60) "$minutes min" else "${minutes / 60} hr ${minutes % 60} min"
}

private fun hasLocation(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

private fun lastLocation(context: Context): Location? = runCatching {
    if (!hasLocation(context)) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
    listOf("gps", "network", "passive").mapNotNull(manager::getLastKnownLocation).maxByOrNull { it.time }
}.getOrNull()
