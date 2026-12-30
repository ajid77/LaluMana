package my.muslimmaps.navigation

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.muslimmaps.analytics.TripAnalyticsJournal
import my.muslimmaps.diagnostics.DiagnosticLogRecorder
import my.muslimmaps.highway.MalaysiaExpresswayRnrRepository
import my.muslimmaps.highway.UpcomingHighwayRnrBanner
import my.muslimmaps.prayer.PrayerScheduleHelper
import my.muslimmaps.report.CommunityHazardRepository
import my.muslimmaps.report.CommunityRoadReport
import my.muslimmaps.safety.CorridorWeatherChecker
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
import my.muslimmaps.safety.SafetyVerificationPrompt
import my.muslimmaps.safety.WeatherSeverity
import my.muslimmaps.traffic.GoogleLiveTrafficRepository
import java.util.Locale

class NavigationTrackingService : Service() {
    private lateinit var client: FusedLocationProviderClient
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var pendingDoaRecitation = false
    private var doaInProgress = false
    private var pitstopVisited = false
    private var carSessionHolding = false

    private var lastSpokenStep = -1
    private var offRouteCount = 0
    private var offRouteFirstElapsedMs = 0L
    private var isRerouting = false
    private var activeRerouteJob: Job? = null
    private val spokenSafetyAlertIds = HashSet<String>()
    private val spokenSafetyStage2Ids = HashSet<String>()
    private var lastDecelAlertSpokenElapsedMs = 0L
    private var lastSlowZoneVoiceLabel: String? = null
    private val promptedSafetyVerifyIds = HashSet<String>()
    private var lastRerouteMillis = 0L
    private var lastOffRouteRerouteElapsedMs = 0L
    private var lastTrafficRecheckMillis = 0L
    private var lastJamDetourSuggestedMillis = 0L
    private var isRecheckingTraffic = false
    private var cachedRouteRef: RoutePlan? = null
    private var stepGeometryIndices: IntArray = IntArray(0)
    private var lastMatchedSegmentIndex: Int = 0

    private var lastValidGpsElapsedMs: Long = 0L
    private var gpsSignalLostNotified: Boolean = false
    private var gpsWatchdogJob: Job? = null

    private var lastBearingDeg: Float? = null
    private var lastSpeedMps: Float = 0f
    private var lastHighSpeedJamAlertElapsedMs: Long = 0L
    private val handledBlockingHazardIds = HashSet<String>()
    private val spokenApproachingHazardIds = HashSet<String>()

    private var tripInitialized = false
    private var tripStartElapsedMs: Long = 0L
    private var lastTelemetryFixElapsedMs: Long = 0L
    private var lastTelemetryPoint: RoutePoint? = null
    private var accumulatedDistanceMeters: Double = 0.0
    private var accumulatedMovingMs: Long = 0L
    private var maxRecordedSpeedKmh: Double = 0.0
    private var currentStopStartElapsedMs: Long? = null
    private var currentStopQualifiedOneMin: Boolean = false
    private var completedTrafficJamStopsCount: Int = 0
    private var overspeedStartElapsedMs: Long? = null
    private var currentOverspeedCounted: Boolean = false
    private var speedLimitExceedCount: Int = 0
    private var worstOverspeedDeltaKmh: Double = 0.0
    private var worstOverspeedSummary: String? = null
    private var lastOverspeedVoiceElapsedMs: Long = 0L
    private val encounteredIncidentIds = HashSet<String>()
    private val encounteredIncidentCounts = LinkedHashMap<String, Int>()
    private var arrivalPromptSnoozedUntilElapsedMs: Long = 0L

    private var spokenDestinationWeatherAdvisory = false
    private val spokenClosingPrayerWindows = HashSet<String>()
    private var lastPrayerVoiceEvalElapsedMs: Long = 0L
    private var prayerVoiceEvalBusy = false
    private var lastRnrScanElapsedMs: Long = 0L
    private var cachedUpcomingRnr: UpcomingHighwayRnrBanner? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val navAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    override fun onCreate() {
        super.onCreate()
        client = LocationServices.getFusedLocationProviderClient(this)
        audioManager = getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(navAudioAttributes)
                .setAcceptsDelayedFocusGain(false)
                .build()
        }
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.UK
                tts?.setAudioAttributes(navAudioAttributes)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        handleUtteranceFinished(utteranceId)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        handleUtteranceFinished(utteranceId)
                    }
                })
                ttsReady = true
                if (pendingDoaRecitation) {
                    pendingDoaRecitation = false
                    playDoaMenaikiKenderaan()
                }
            }
        }
        createNotificationChannel()
    }

    private fun resetTripTelemetry() {
        val nowEl = SystemClock.elapsedRealtime()
        tripInitialized = true
        tripStartElapsedMs = nowEl
        lastTelemetryFixElapsedMs = nowEl
        lastTelemetryPoint = null
        accumulatedDistanceMeters = 0.0
        accumulatedMovingMs = 0L
        maxRecordedSpeedKmh = 0.0
        currentStopStartElapsedMs = null
        currentStopQualifiedOneMin = false
        completedTrafficJamStopsCount = 0
        overspeedStartElapsedMs = null
        currentOverspeedCounted = false
        speedLimitExceedCount = 0
        worstOverspeedDeltaKmh = 0.0
        worstOverspeedSummary = null
        lastOverspeedVoiceElapsedMs = 0L
        encounteredIncidentIds.clear()
        encounteredIncidentCounts.clear()
        arrivalPromptSnoozedUntilElapsedMs = 0L
        resetLiveTelemetryMirror(nowEl)
    }

    private fun handleUtteranceFinished(utteranceId: String?) {
        if (utteranceId == DOA_UTTERANCE_ID) {
            doaInProgress = false
            DoaKenderaanManager.releaseMusicPausingFocus()
            serviceScope.launch {
                tts?.language = Locale.UK
                tts?.setPitch(1.0f)
                tts?.setSpeechRate(1.0f)
                GuidanceState.setDoaBannerActive(false)
            }
        }
        if (!doaInProgress) {
            abandonNavAudioFocus()
        }
    }

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HOLD_FOR_CAR -> {
                carSessionHolding = true
                val noteText = if (GuidanceState.snapshot.active) "Following your route" else "Android Auto disambungkan"
                safePromoteToForeground(notification(noteText))
                return START_STICKY
            }
            ACTION_RELEASE_CAR -> {
                carSessionHolding = false
                if (!GuidanceState.snapshot.active) {
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_STOP_NAVIGATION -> {
                gpsWatchdogJob?.cancel()
                gpsSignalLostNotified = false
                tripInitialized = false
                UnplottedRoadLearner.flushActiveOffMapTraceIfValid(applicationContext)
                DoaKenderaanManager.stopActivePlayback()
                GuidanceState.stop()
                if (carSessionHolding) {
                    updateForegroundNotification("Android Auto disambungkan")
                } else {
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_SNOOZE_ARRIVAL -> {
                val untilMs = SystemClock.elapsedRealtime() + BELUM_LAGI_SNOOZE_MS
                arrivalPromptSnoozedUntilElapsedMs = untilMs
                liveSnoozedUntilElapsedMs = untilMs
                liveBelumLagiActive = true
                GuidanceState.dismissArrivalPromptKeepDriving()
                return START_NOT_STICKY
            }
            ACTION_FORCE_ARRIVAL_PROMPT -> {
                val cur = GuidanceState.snapshot
                val r = cur.route
                if (cur.active && r != null) {
                    GuidanceState.promptArrivalConfirmation(
                        ArrivalConfirmationPrompt(
                            destinationName = r.destinationName,
                            preparedSynopsis = buildCurrentTripSynopsis(r),
                        )
                    )
                }
                return START_NOT_STICKY
            }
            ACTION_SKIP_DOA -> {
                pendingDoaRecitation = false
                DoaKenderaanManager.stopActivePlayback()
                if (doaInProgress) {
                    doaInProgress = false
                    tts?.stop()
                    tts?.language = Locale.UK
                    tts?.setPitch(1.0f)
                    tts?.setSpeechRate(1.0f)
                    abandonNavAudioFocus()
                }
                GuidanceState.setDoaBannerActive(false)
                return START_NOT_STICKY
            }
            ACTION_CHECK_HAZARD_REROUTE -> {
                val cur = GuidanceState.snapshot
                val activeRoute = cur.route
                val loc = cur.currentLocation
                if (cur.active && activeRoute != null && loc != null) {
                    recordNearbyIncidentsForSynopsis(loc, activeRoute)
                    if (!isRerouting) {
                        checkMandatoryHazardAheadAndReroute(loc, activeRoute, 0)
                    }
                }
                return START_NOT_STICKY
            }
            ACTION_ADD_PITSTOP -> {
                val stopName = intent.getStringExtra(EXTRA_PITSTOP_NAME).orEmpty().trim()
                val lat = intent.getDoubleExtra(EXTRA_PITSTOP_LAT, Double.NaN)
                val lon = intent.getDoubleExtra(EXTRA_PITSTOP_LON, Double.NaN)
                val note = intent.getStringExtra(EXTRA_PITSTOP_NOTE).orEmpty().trim()
                if (stopName.isNotEmpty() && lat.isFinite() && lon.isFinite()) {
                    applyPitstopDetourToActiveRoute(
                        stopName = stopName,
                        stopPoint = RoutePoint(lat, lon),
                        facilityNote = note,
                    )
                }
                return START_NOT_STICKY
            }
        }

        if (!safePromoteToForeground(notification("Following your route"))) {
            return START_NOT_STICKY
        }

        val isFreshNavigationStart = intent?.hasExtra(EXTRA_PLAY_DOA) == true
        if (isFreshNavigationStart || !tripInitialized) {
            resetTripTelemetry()
            pitstopVisited = false
            offRouteCount = 0
            offRouteFirstElapsedMs = 0L
            lastMatchedSegmentIndex = 0
            lastValidGpsElapsedMs = SystemClock.elapsedRealtime()
            gpsSignalLostNotified = false
            GuidanceState.setGpsSignalLost(false)
            handledBlockingHazardIds.clear()
            spokenApproachingHazardIds.clear()
            spokenDestinationWeatherAdvisory = false
            spokenClosingPrayerWindows.clear()
            lastPrayerVoiceEvalElapsedMs = 0L
            lastRnrScanElapsedMs = 0L
            cachedUpcomingRnr = null
            GuidanceState.snapshot.route?.let { initialRoute ->
                GuidanceState.snapshot.currentLocation?.let { startPt ->
                    recordNearbyIncidentsForSynopsis(startPt, initialRoute)
                }
            }
        }
        startGpsSignalWatchdog()

        val shouldPlayDoa = intent?.getBooleanExtra(EXTRA_PLAY_DOA, false) == true
        if (shouldPlayDoa) {
            playDoaMenaikiKenderaan()
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(500L)
            .setMinUpdateDistanceMeters(0f)
            .build()

        try {
            client.lastLocation.addOnSuccessListener { fix ->
                if (fix != null) processLocationFix(fix)
            }
            client.requestLocationUpdates(request, callback, mainLooper)
        } catch (_: SecurityException) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /**
     * Bacaan Doa Menaiki Kenderaan TETAP dimainkan tanpa mengira mod Notifikasi Audio
     * (sama ada Notifikasi Penuh, Amaran sahaja, mahupun Senyap).
     */
    private fun playDoaMenaikiKenderaan() {
        doaInProgress = true
        GuidanceState.setDoaBannerActive(true)
        requestNavAudioFocus()
        val chosenQari = DoaKenderaanManager.readSettings(applicationContext).qari
        DoaKenderaanManager.playAuthenticMaleQariOrFallback(
            context = applicationContext,
            qari = chosenQari,
            audioAttributes = navAudioAttributes,
            fallbackTts = if (ttsReady) tts else null,
            onComplete = {
                doaInProgress = false
                abandonNavAudioFocus()
                GuidanceState.setDoaBannerActive(false)
            },
        )
    }

    private fun startGpsSignalWatchdog() {
        if (lastValidGpsElapsedMs == 0L) {
            lastValidGpsElapsedMs = SystemClock.elapsedRealtime()
        }
        if (gpsWatchdogJob?.isActive == true) return
        gpsWatchdogJob = serviceScope.launch {
            while (isActive) {
                delay(1_000L)
                val snap = GuidanceState.snapshot
                if (!snap.active) continue
                val elapsedSinceGps = SystemClock.elapsedRealtime() - lastValidGpsElapsedMs
                if (elapsedSinceGps >= GPS_LOST_GRACE_MS && !gpsSignalLostNotified) {
                    gpsSignalLostNotified = true
                    offRouteCount = 0
                    offRouteFirstElapsedMs = 0L
                    GuidanceState.setGpsSignalLost(true)
                    DiagnosticLogRecorder.recordWarning(
                        applicationContext,
                        "GPS",
                        "Isyarat GPS hilang >= 15s semasa navigasi aktif",
                    )
                    updateForegroundNotification("Signal GPS tidak dapat dikesan")
                    if (!doaInProgress && !pendingDoaRecitation) {
                        speakGpsLostAlert()
                    }
                }
            }
        }
    }

    private fun speakGpsLostAlert() {
        speakInstruction("Isyarat GPS tidak dapat dikesan.", "nav-gps-lost", isAlert = true)
    }

    private fun speakOverspeedAlert(limitKmh: Int) {
        speakInstruction(
            "Perlahankan kenderaan. Had laju kawasan $limitKmh kilometer sejam.",
            "nav-overspeed",
            isAlert = true,
        )
    }

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val fix = result.lastLocation ?: return
            processLocationFix(fix)
        }

        override fun onLocationAvailability(availability: LocationAvailability) {
            // Biarkan pemasa 15 saat mengesahkan kehilangan GPS terlebih dahulu supaya tidak mengganggu semasa terowong singkat
        }
    }

    private fun updateTripTelemetryOnFix(fix: Location, here: RoutePoint, route: RoutePlan) {
        val nowEl = SystemClock.elapsedRealtime()
        if (!tripInitialized) {
            resetTripTelemetry()
        }
        val dtMs = (nowEl - lastTelemetryFixElapsedMs).coerceIn(0L, 15_000L)
        lastTelemetryFixElapsedMs = nowEl

        var stepDistMeters = 0.0
        lastTelemetryPoint?.let { prev ->
            val d = GeoMath.distanceMeters(prev, here)
            if (d in 1.5..450.0) {
                stepDistMeters = d
                accumulatedDistanceMeters += d
            }
        }
        lastTelemetryPoint = here

        val derivedSpeedKmh = if (fix.hasSpeed()) {
            (fix.speed * 3.6).coerceAtLeast(0.0)
        } else if (dtMs >= 800L && stepDistMeters > 1.5) {
            (stepDistMeters / (dtMs / 1000.0)) * 3.6
        } else {
            0.0
        }

        if (derivedSpeedKmh in 0.0..260.0 && derivedSpeedKmh > maxRecordedSpeedKmh) {
            maxRecordedSpeedKmh = derivedSpeedKmh
        }

        val isStoppedZeroKmh = derivedSpeedKmh <= 1.8
        val isMovingAgain = derivedSpeedKmh >= 4.0

        if (!isStoppedZeroKmh) {
            accumulatedMovingMs += dtMs
        }

        if (isStoppedZeroKmh) {
            val stopStart = currentStopStartElapsedMs
            if (stopStart == null) {
                currentStopStartElapsedMs = nowEl
                currentStopQualifiedOneMin = false
            } else if (!currentStopQualifiedOneMin && (nowEl - stopStart) >= 60_000L) {
                currentStopQualifiedOneMin = true
            }
        } else if (isMovingAgain) {
            if (currentStopQualifiedOneMin) {
                completedTrafficJamStopsCount++
            }
            currentStopStartElapsedMs = null
            currentStopQualifiedOneMin = false
        }

        recordNearbyIncidentsForSynopsis(here, route)
        syncLiveTelemetryMirror(
            startMs = tripStartElapsedMs,
            lastPt = lastTelemetryPoint,
            distMeters = accumulatedDistanceMeters,
            movMs = accumulatedMovingMs,
            maxKmh = maxRecordedSpeedKmh,
            jamStops = completedTrafficJamStopsCount + (if (currentStopQualifiedOneMin) 1 else 0),
            overCount = speedLimitExceedCount,
            worstOver = worstOverspeedSummary,
            incidents = encounteredIncidentCounts,
        )
    }

    private data class AheadHazardMatch(
        val aheadMeters: Double,
        val crossTrackMeters: Double,
        val routeSegmentBearing: Float,
    )

    /**
     * Projek titik laporan ke poligaris laluan aktif dan sahkan:
     * 1) Jarak melintang (cross-track) <= maxCrossTrackMeters (elak jalan sebelah / service road),
     * 2) Kedudukan sepanjang laluan berada DI HADAPAN pemandu (bukan sudah dilepasi),
     * 3) Beza sudut arah laporan <= 45 darjah (laporan tanpa arah sah kecuali Bencana Alam tidak mencetuskan suara/lencongan).
     */
    private fun matchHazardAheadOnActiveCorridor(
        here: RoutePoint,
        route: RoutePlan,
        report: CommunityRoadReport,
        hintGeomIdx: Int = lastMatchedSegmentIndex,
        maxCrossTrackMeters: Double = 20.0,
    ): AheadHazardMatch? {
        val geometry = route.geometry
        if (geometry.size < 2) return null

        val driverSnap = GeoMath.snapToPolyline(here, geometry, hintGeomIdx) ?: return null
        val reportPt = RoutePoint(report.latitude, report.longitude)
        val hazardSnap = GeoMath.snapToPolyline(reportPt, geometry, driverSnap.segmentIndex) ?: return null

        if (hazardSnap.crossTrackMeters > maxCrossTrackMeters) return null

        val aheadMeters = driverSnap.remainingMeters - hazardSnap.remainingMeters
        if (aheadMeters < 12.0) return null

        val reportedBearing = report.bearingDegrees
        if (reportedBearing != null && reportedBearing.isFinite()) {
            val delta = kotlin.math.abs(
                GeoMath.shortestSignedAngleDelta(
                    hazardSnap.segmentBearingDegrees.toDouble(),
                    reportedBearing.toDouble(),
                )
            )
            if (delta > 45.0) return null
        } else if (report.hazardType != my.muslimmaps.report.RoadHazardType.NATURAL_DISASTER) {
            return null
        }

        return AheadHazardMatch(
            aheadMeters = aheadMeters,
            crossTrackMeters = hazardSnap.crossTrackMeters,
            routeSegmentBearing = hazardSnap.segmentBearingDegrees,
        )
    }

    private fun recordNearbyIncidentsForSynopsis(here: RoutePoint, route: RoutePlan) {
        val activeReports = CommunityHazardRepository.readActiveReports(applicationContext)
        for (rep in activeReports) {
            val maxCrossTrack = if (rep.hazardType == my.muslimmaps.report.RoadHazardType.NATURAL_DISASTER) 35.0 else 20.0
            val match = matchHazardAheadOnActiveCorridor(
                here = here,
                route = route,
                report = rep,
                hintGeomIdx = lastMatchedSegmentIndex,
                maxCrossTrackMeters = maxCrossTrack,
            ) ?: continue

            if (rep.id !in encounteredIncidentIds && match.aheadMeters <= 500.0) {
                encounteredIncidentIds += rep.id
                val title = rep.displayTitleMs
                encounteredIncidentCounts[title] = (encounteredIncidentCounts[title] ?: 0) + 1
            }

            if (rep.id !in spokenApproachingHazardIds && match.aheadMeters <= 420.0) {
                spokenApproachingHazardIds += rep.id
                if (!doaInProgress && !pendingDoaRecitation) {
                    speakInstruction(
                        text = "Perhatian! Laporan ${rep.displayTitleMs} di hadapan.",
                        utteranceId = "nav-hazard-${rep.id}",
                        isAlert = true,
                    )
                }
            }
        }
    }

    private fun buildCurrentTripSynopsis(route: RoutePlan): TripSynopsisReport {
        val nowEl = SystemClock.elapsedRealtime()
        val totalElapsedSec = ((nowEl - tripStartElapsedMs) / 1000L).coerceAtLeast(1L)
        val movingSec = (accumulatedMovingMs / 1000L).coerceAtLeast(
            if (accumulatedDistanceMeters > 25.0) 1L else 0L
        )
        val finalDistanceM = if (accumulatedDistanceMeters >= 30.0) {
            accumulatedDistanceMeters
        } else {
            (route.distanceMeters * GuidanceState.snapshot.traveledFraction.coerceIn(0.05f, 1f)).coerceAtLeast(accumulatedDistanceMeters)
        }
        val avgKmh = if (movingSec > 0L) {
            ((finalDistanceM / 1000.0) / (movingSec.toDouble() / 3600.0)).coerceIn(0.0, 220.0)
        } else 0.0
        val peakKmh = maxOf(maxRecordedSpeedKmh, avgKmh)

        val cmpEval = HabitualRouteManager.evaluateSynopsisRouteComparison(
            route = route,
            actualDurationSeconds = totalElapsedSec,
            actualDistanceMeters = finalDistanceM,
        )
        return TripSynopsisReport(
            destinationName = route.destinationName,
            totalDistanceMeters = finalDistanceM,
            movingDurationSeconds = movingSec,
            totalElapsedSeconds = totalElapsedSec,
            averageSpeedKmh = avgKmh,
            maxSpeedKmh = peakKmh,
            zeroSpeedStopsOverOneMinCount = completedTrafficJamStopsCount,
            speedLimitExceedCount = speedLimitExceedCount,
            worstOverspeedSummary = worstOverspeedSummary,
            incidentCountsByTitle = LinkedHashMap(encounteredIncidentCounts),
            usedManualCustomPattern = cmpEval.first,
            patternLearned = cmpEval.first || route.isHabitualRoutineRoute,
            chosenRouteLabel = cmpEval.second,
            routeComparisons = cmpEval.third,
        )
    }

    private fun processLocationFix(fix: Location) {
        val old = GuidanceState.snapshot
        val route = old.route ?: return
        if (!old.active || route.steps.isEmpty()) {
            if (!carSessionHolding) {
                stopSelf()
            }
            return
        }

        if (route !== cachedRouteRef) {
            cachedRouteRef = route
            lastSpokenStep = -1
            offRouteCount = 0
            offRouteFirstElapsedMs = 0L
            lastMatchedSegmentIndex = 0
            stepGeometryIndices = IntArray(route.steps.size) { idx ->
                val pt = route.steps[idx].point
                route.geometry.indices.minByOrNull { GeoMath.distanceMeters(pt, route.geometry[it]) } ?: 0
            }
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        GuidanceState.lastServiceLocationFixElapsedMs = nowElapsed
        val accuracyMeters = if (fix.hasAccuracy()) fix.accuracy else 15f
        val isReliableGpsFix = accuracyMeters <= 65f

        // Benarkan pemulihan walaupun bacaan masih sederhana (<= 120m) selepas keluar dari bawah flyover
        if (accuracyMeters <= 120f) {
            lastValidGpsElapsedMs = nowElapsed
            if (gpsSignalLostNotified) {
                gpsSignalLostNotified = false
                GuidanceState.setGpsSignalLost(false)
                DiagnosticLogRecorder.recordEvent(
                    applicationContext,
                    "GPS",
                    "Isyarat GPS pulih semula (ketepatan ${accuracyMeters.toInt()}m)",
                )
            }
        } else {
            // Elak kereta kuning melompat jauh ke tepi jalan semasa isyarat GPS sangat lemah (>120m)
            return
        }

        val rawHere = RoutePoint(fix.latitude, fix.longitude)
        if (isReliableGpsFix) {
            updateTripTelemetryOnFix(fix, rawHere, route)
            HabitualRouteManager.onDriveBreadcrumbFix(rawHere)
        }

        route.prayerStopPoint?.let { stopPt ->
            if (!pitstopVisited && GeoMath.distanceMeters(rawHere, stopPt) < 85.0) {
                pitstopVisited = true
            }
        }

        val speedMps = if (fix.hasSpeed()) fix.speed.coerceAtLeast(0f) else 0f
        val speedKmh = speedMps * 3.6f
        val headingHint = when {
            fix.hasBearing() && speedKmh >= 6.0f -> fix.bearing.toDouble()
            lastBearingDeg != null -> lastBearingDeg!!.toDouble()
            else -> null
        }

        val snap = GeoMath.lockToRoutePolyline(
            here = rawHere,
            headingDeg = headingHint,
            geometry = route.geometry,
            hintIndex = lastMatchedSegmentIndex,
            maxLockMeters = 95.0,
        ) ?: GeoMath.snapToPolyline(rawHere, route.geometry, lastMatchedSegmentIndex)
        val nearestGeometry = snap?.segmentIndex ?: if (route.geometry.isNotEmpty()) {
            route.geometry.indices.minByOrNull { GeoMath.distanceMeters(rawHere, route.geometry[it]) } ?: 0
        } else 0
        lastMatchedSegmentIndex = nearestGeometry

        val nowWallMs = System.currentTimeMillis()
        if (!isRerouting && nowWallMs - lastRerouteMillis > 12_000L) {
            checkMandatoryHazardAheadAndReroute(rawHere, route, nearestGeometry)
        }

        // Re-route Segera v1.4.0 sejurus kenderaan menukar arah (> 50 darjah menyimpang) atau keluar jalan (> 26m/36m)
        val crossTrackDist = snap?.crossTrackMeters ?: 0.0
        val offRouteThreshold = when {
            route.isHabitualRoutineRoute -> 75.0
            speedKmh > 65f -> 36.0
            else -> 26.0
        }
        val headingDivergenceDeg = if (snap != null && fix.hasBearing() && speedKmh >= 8.0f) {
            kotlin.math.abs(GeoMath.shortestSignedAngleDelta(snap.segmentBearingDegrees.toDouble(), fix.bearing.toDouble()))
        } else 0.0
        val turnedAwayFromRoute = headingDivergenceDeg >= 50.0 && (crossTrackDist >= 10.0 || speedKmh >= 14.0f)
        val goodFixForReroute = accuracyMeters <= 45f && !gpsSignalLostNotified && (nowElapsed - lastValidGpsElapsedMs < 5_000L)

        val inBelumLagiDestinationZone = liveBelumLagiActive && GeoMath.distanceMeters(rawHere, route.destination) <= 380.0
        if (goodFixForReroute && !inBelumLagiDestinationZone && (turnedAwayFromRoute || crossTrackDist > offRouteThreshold)) {
            if (offRouteCount == 0) offRouteFirstElapsedMs = nowElapsed
            offRouteCount++
            val fastConfirmed = (turnedAwayFromRoute && offRouteCount >= 2 && (nowElapsed - offRouteFirstElapsedMs) >= 1_200L) ||
                (offRouteCount >= 2 && (nowElapsed - offRouteFirstElapsedMs) >= OFF_ROUTE_CONFIRM_MS) ||
                crossTrackDist > 55.0
            if (fastConfirmed && (nowElapsed - lastOffRouteRerouteElapsedMs) >= OFF_ROUTE_COOLDOWN_MS) {
                triggerSilentOffRouteReroute(here = rawHere, oldRoute = route)
            }
        } else if (!turnedAwayFromRoute && crossTrackDist <= offRouteThreshold - 6.0) {
            offRouteCount = 0
            offRouteFirstElapsedMs = 0L
        }

        val displayPoint = if (snap != null && crossTrackDist <= 95.0 && accuracyMeters <= 120f) {
            snap.snappedPoint
        } else {
            rawHere
        }

        var step = old.stepIndex.coerceIn(0, route.steps.lastIndex)
        if (step == 0 && route.steps.size > 1 && route.steps[0].maneuver.equals("depart", ignoreCase = true)) {
            step = 1
        }
        while (step < route.steps.lastIndex && nearestGeometry >= stepGeometryIndices[step] + 2) {
            step++
        }

        val leftMeters = GeoMath.distanceMeters(displayPoint, route.steps[step].point).toFloat()
        val remainingMeters = when {
            snap != null -> snap.remainingMeters
            route.geometry.size >= 2 -> GeoMath.remainingPolylineMeters(displayPoint, route.geometry, nearestGeometry)
            else -> GeoMath.distanceMeters(displayPoint, route.destination)
        }

        val ratioDuration = if (route.distanceMeters > 1.0) {
            (route.effectiveDurationSeconds * (remainingMeters / route.distanceMeters)).toLong()
        } else 0L
        val remainingSeconds = if (fix.hasSpeed() && speedMps > 4.5f && ratioDuration > 0L) {
            val liveEta = (remainingMeters / speedMps.toDouble()).toLong()
            ((ratioDuration * 0.65) + (liveEta * 0.35)).toLong().coerceAtLeast(15L)
        } else {
            ratioDuration.coerceAtLeast((remainingMeters / 11.5).toLong())
        }

        // Kunci arah (bearing) selari dengan lorong jalan apabila berada di atas laluan aktif
        val rawBearing = when {
            turnedAwayFromRoute && fix.hasBearing() -> fix.bearing
            snap != null && crossTrackDist <= 65.0 -> {
                val segDeg = snap.segmentBearingDegrees
                if (fix.hasBearing() && speedMps > 3.5f) {
                    val diff = kotlin.math.abs(GeoMath.shortestSignedAngleDelta(segDeg.toDouble(), fix.bearing.toDouble()))
                    if (diff < 28.0) {
                        GeoMath.lerpAngleDegrees(segDeg.toDouble(), fix.bearing.toDouble(), 0.20).toFloat()
                    } else {
                        segDeg
                    }
                } else {
                    segDeg
                }
            }
            fix.hasBearing() && (!fix.hasSpeed() || speedMps > 2.2f) -> fix.bearing
            snap != null -> snap.segmentBearingDegrees
            else -> old.bearingDegrees
        }

        val prevBearing = lastBearingDeg ?: rawBearing
        val bearing = if (speedMps in 0.01f..1.8f && lastBearingDeg != null && crossTrackDist <= 65.0) {
            prevBearing
        } else {
            GeoMath.lerpAngleDegrees(prevBearing.toDouble(), rawBearing.toDouble(), 0.55).toFloat()
        }
        val deltaHeading = GeoMath.shortestSignedAngleDelta(prevBearing.toDouble(), bearing.toDouble()).toFloat()
        lastBearingDeg = bearing

        val decelMps2 = lastSpeedMps - speedMps
        val brakingNow = decelMps2 >= 1.35f || (speedKmh in 2f..22f && leftMeters < 65f)
        lastSpeedMps = speedMps
        val dynamicRoll = (deltaHeading * 0.45f).coerceIn(-12f, 12f)

        val traveledFrac = if (route.distanceMeters > 1.0) {
            (1.0 - (remainingMeters / route.distanceMeters)).toFloat().coerceIn(0f, 1f)
        } else 0f

        val activeStepRoad = route.steps.getOrNull(step)?.road.orEmpty()
        val isHighwayOrCruising = speedKmh >= HIGHWAY_CRUISING_THRESHOLD_KMH ||
            (speedKmh >= 72f && (activeStepRoad.startsWith("E") || activeStepRoad.contains("Lebuhraya", ignoreCase = true)))

        var updatedJamAlert = old.highSpeedJamAlert
        if (updatedJamAlert != null && nowElapsed >= updatedJamAlert.expiresAtElapsedMs) {
            updatedJamAlert = null
        }

        if (isHighwayOrCruising && nowElapsed - lastHighSpeedJamAlertElapsedMs > JAM_ALERT_COOLDOWN_MS) {
            val jamDistanceAhead = detectMajorJamAheadMeters(route, traveledFrac)
            if (jamDistanceAhead != null && jamDistanceAhead in 150..3500) {
                lastHighSpeedJamAlertElapsedMs = nowElapsed
                val alertObj = HighSpeedJamAlert(
                    id = nowWallMs,
                    distanceAheadMeters = jamDistanceAhead,
                    currentSpeedKmh = speedKmh.toInt(),
                    expiresAtElapsedMs = nowElapsed + 3_000L,
                )
                updatedJamAlert = alertObj
                if (!doaInProgress) {
                    speakInstruction(
                        "Awas! Kesesakan lalu lintas teruk di hadapan. Sila perlahankan kenderaan.",
                        "nav-jam-warning",
                        isAlert = true,
                    )
                }
                serviceScope.launch {
                    delay(3_050L)
                    if (GuidanceState.snapshot.highSpeedJamAlert?.id == alertObj.id) {
                        GuidanceState.triggerHighSpeedJamAlert(null)
                    }
                }
            }
        }

        UnplottedRoadLearner.recordDrivingSample(
            context = applicationContext,
            here = rawHere,
            speedKmh = speedKmh,
            accuracyMeters = accuracyMeters,
            crossTrackFromKnownRouteMeters = snap?.crossTrackMeters ?: 50.0,
        )
        val speedInfo = RoadSpeedLimitRepository.resolveSpeedLimitNonBlocking(displayPoint, activeStepRoad, bearing)
        val decelWarning = RoadSpeedLimitRepository.evaluateSuddenDecelerationAheadNonBlocking(
            here = rawHere,
            instantSpeedKmh = speedKmh,
            carBearingDeg = bearing,
            route = route,
            stepIndex = step,
        )
        if (decelWarning != null && !doaInProgress && nowElapsed - lastDecelAlertSpokenElapsedMs >= 55_000L) {
            lastDecelAlertSpokenElapsedMs = nowElapsed
            speakInstruction(
                "Perhatian! ${decelWarning.zoneTitle} ${decelWarning.distanceAheadMeters} meter di hadapan. Kurangkan kelajuan kepada ${decelWarning.targetSpeedKmh} kilometer sejam.",
                "nav-decel-500m",
                isAlert = true,
            )
        }
        val activeSlowLabel = speedInfo.slowZoneBadge
        if (activeSlowLabel != null && activeSlowLabel != lastSlowZoneVoiceLabel && speedKmh > (speedInfo.limitKmh + 5).coerceAtLeast(25) && !doaInProgress) {
            lastSlowZoneVoiceLabel = activeSlowLabel
            speakInstruction(
                "Memasuki zon perlahan. Had laju ${speedInfo.limitKmh} kilometer sejam.",
                "nav-slow-zone",
                isAlert = true,
            )
        }
        val (aheadSafetyBanner, verifyCandidate) = MalaysiaSafetyAlertRepository.scanRouteAhead(
            context = applicationContext,
            here = rawHere,
            carBearingDeg = bearing,
            routeGeometry = route.geometry,
            nearestGeomIdx = nearestGeometry,
            alreadyPromptedIds = promptedSafetyVerifyIds,
        )
        if (aheadSafetyBanner != null && !doaInProgress) {
            val alert = aheadSafetyBanner.alert
            val distM = aheadSafetyBanner.distanceAheadMeters
            val limit = alert.speedLimitKmh
            val isOverLimit = limit != null && speedKmh > limit.toFloat()
            if (distM <= 300 && isOverLimit && spokenSafetyStage2Ids.add(alert.id)) {
                runCatching {
                    val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 75)
                    tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 220)
                    serviceScope.launch {
                        delay(350L)
                        runCatching { tg.release() }
                    }
                }
                speakInstruction(
                    "Amaran! Kurangkan kelajuan, ${alert.category.titleMs} di hadapan, had laju $limit kilometer sejam.",
                    "nav-safety-s2-${alert.id}",
                    isAlert = true,
                )
            } else if (distM <= 800 && spokenSafetyAlertIds.add(alert.id)) {
                val limitText = limit?.let { ", had laju $it kilometer sejam" }.orEmpty()
                speakInstruction(
                    "Perhatian! ${alert.category.titleMs} $distM meter di hadapan$limitText.",
                    "nav-safety-s1-${alert.id}",
                    isAlert = true,
                )
            }
        }
        var activeVerifyPrompt = old.safetyVerificationPrompt
        if (activeVerifyPrompt != null && nowElapsed >= activeVerifyPrompt.expiresAtElapsedMs) {
            activeVerifyPrompt = null
        }
        if (verifyCandidate != null && activeVerifyPrompt == null) {
            promptedSafetyVerifyIds.add(verifyCandidate.id)
            activeVerifyPrompt = SafetyVerificationPrompt(
                alert = verifyCandidate,
                expiresAtElapsedMs = nowElapsed + 10_500L,
            )
        }
        val roadLimitKmh = if (speedInfo.isVerified) speedInfo.limitKmh else 0
        val exceedMargin = if (speedInfo.isVerified && roadLimitKmh > 0) speedKmh - roadLimitKmh.toFloat() else 0f
        val rawOverspeed = speedInfo.isVerified && roadLimitKmh > 0 && exceedMargin >= 5.0f

        var confirmedOverspeed = false
        if (rawOverspeed) {
            val osStart = overspeedStartElapsedMs
            if (osStart == null) {
                overspeedStartElapsedMs = nowElapsed
                currentOverspeedCounted = false
            } else if (nowElapsed - osStart >= 3_000L) {
                confirmedOverspeed = true
                if (!currentOverspeedCounted) {
                    currentOverspeedCounted = true
                    speedLimitExceedCount++
                    if (!doaInProgress && !pendingDoaRecitation && nowElapsed - lastOverspeedVoiceElapsedMs >= 45_000L) {
                        lastOverspeedVoiceElapsedMs = nowElapsed
                        speakOverspeedAlert(roadLimitKmh)
                    }
                }
                if (exceedMargin.toDouble() > worstOverspeedDeltaKmh) {
                    worstOverspeedDeltaKmh = exceedMargin.toDouble()
                    val cleanRoad = speedInfo.roadLabel.ifBlank { activeStepRoad.ifBlank { "Jalan Semasa" } }
                    worstOverspeedSummary = "${speedKmh.toInt()} km/j di $cleanRoad (Had $roadLimitKmh km/j)"
                }
            }
        } else if (exceedMargin <= 1.5f) {
            overspeedStartElapsedMs = null
            currentOverspeedCounted = false
        }

        if (nowElapsed - lastRnrScanElapsedMs >= 6_000L) {
            lastRnrScanElapsedMs = nowElapsed
            val alreadyHeadingToPitstop = route.isPrayerStopRoute && !pitstopVisited && route.prayerStopPoint != null
            cachedUpcomingRnr = if (alreadyHeadingToPitstop) {
                null
            } else {
                MalaysiaExpresswayRnrRepository.findUpcomingRnrOnActiveRoute(
                    context = applicationContext,
                    driverPt = displayPoint,
                    routeGeometry = route.geometry,
                    nearestGeomIdx = nearestGeometry,
                )
            }
        }

        if (!spokenDestinationWeatherAdvisory &&
            !doaInProgress &&
            !pendingDoaRecitation &&
            tripStartElapsedMs > 0L &&
            (nowElapsed - tripStartElapsedMs) >= 8_000L &&
            CorridorWeatherChecker.destinationWeatherSeverity == WeatherSeverity.HEAVY_STORM
        ) {
            spokenDestinationWeatherAdvisory = true
            speakInstruction(
                "Makluman cuaca. Hujan lebat atau ribut petir dikesan di kawasan destinasi anda. Sila pandu dengan berhati-hati.",
                "nav-dest-weather",
                isAlert = true,
            )
        }

        evaluateProactivePrayerVoiceReminderIfNeeded(
            nowElapsed = nowElapsed,
            driverPt = displayPoint,
            route = route,
            remainingDurationSeconds = remainingSeconds,
        )

        GuidanceState.publish(
            GuidanceState.snapshot.copy(
                stepIndex = step,
                currentLocation = displayPoint,
                distanceToNextMeters = leftMeters,
                bearingDegrees = bearing,
                carRollDegrees = dynamicRoll,
                isBraking = brakingNow,
                currentSpeedKmh = speedKmh,
                currentSpeedLimitKmh = roadLimitKmh,
                currentSpeedLimitVerified = speedInfo.isVerified,
                currentSpeedLimitEstimated = false,
                currentSpeedLimitRoadLabel = speedInfo.roadLabel,
                activeSlowZoneBadge = activeSlowLabel,
                suddenDecelerationAlert = decelWarning,
                approachingSafetyAlert = aheadSafetyBanner,
                upcomingHighwayRnr = cachedUpcomingRnr,
                safetyVerificationPrompt = activeVerifyPrompt,
                isOverSpeedLimit = confirmedOverspeed,
                remainingDistanceMeters = remainingMeters,
                remainingDurationSeconds = remainingSeconds,
                traveledFraction = traveledFrac,
                liveTrafficGrade = route.trafficGrade,
                highSpeedJamAlert = updatedJamAlert,
                gpsSignalLost = gpsSignalLostNotified,
            )
        )

        val trafficRecheckIntervalMs = 120_000L
        if (old.liveTrafficOverlayOn && !isRerouting && !isRecheckingTraffic &&
            remainingMeters > 1_500.0 && nowWallMs - lastTrafficRecheckMillis > trafficRecheckIntervalMs
        ) {
            isRecheckingTraffic = true
            lastTrafficRecheckMillis = nowWallMs
            serviceScope.launch {
                try {
                    val recheck = withContext(Dispatchers.IO) {
                        GoogleLiveTrafficRepository.recheckActiveRouteTrafficWithDetours(rawHere, route)
                    }
                    val upgraded = recheck?.upgradedPlan
                    val fasterDetours = if (
                        recheck != null &&
                        !route.isPrayerStopRoute &&
                        (upgraded?.trafficGrade == LiveTrafficGrade.HEAVY || (upgraded?.trafficDelaySeconds ?: 0.0) >= 360.0) &&
                        nowWallMs - lastJamDetourSuggestedMillis > 300_000L
                    ) {
                        recheck.candidateDetours
                    } else {
                        emptyList()
                    }

                    if (upgraded != null && GuidanceState.snapshot.active && GuidanceState.snapshot.route === route) {
                        cachedRouteRef = upgraded
                        GuidanceState.upgradeActiveRouteTraffic(upgraded)

                        val curRemSec = GuidanceState.snapshot.remainingDurationSeconds.toDouble()
                        val fastestAlt = fasterDetours.minByOrNull { it.effectiveDurationSeconds }
                        if (fastestAlt != null && curRemSec - fastestAlt.effectiveDurationSeconds >= 360.0 &&
                            GuidanceState.snapshot.mandatoryRerouteNotice == null
                        ) {
                            lastJamDetourSuggestedMillis = nowWallMs
                            val saveMins = ((curRemSec - fastestAlt.effectiveDurationSeconds) / 60.0).toInt()
                            GuidanceState.publishAdvisoryRerouteNotice(
                                MandatoryRerouteNotice(
                                    id = nowWallMs,
                                    reasonTitle = "Kesesakan Teruk Di Hadapan (Jimat ~$saveMins min)",
                                    reasonDetail = "Enjin trafik mengesan jalan alternatif lebih lancar yang menjimatkan kira-kira $saveMins minit:",
                                    alternativeRoutes = fasterDetours.take(3),
                                    appliedRouteIndex = -1,
                                    isAdvisoryOnlyForHabitual = true,
                                )
                            )
                            if (!doaInProgress) {
                                speakInstruction(
                                    "Kesesakan teruk di hadapan. Terdapat laluan alternatif yang menjimatkan $saveMins minit.",
                                    "nav-jam-detour",
                                    isAlert = true,
                                )
                            }
                        }
                    }
                } finally {
                    isRecheckingTraffic = false
                }
            }
        }

        if (!gpsSignalLostNotified) {
            updateForegroundNotification("${leftMeters.toInt()} m - ${route.steps[step].instruction}")
        }

        if (!doaInProgress && !pendingDoaRecitation && lastSpokenStep != step && leftMeters < 750f) {
            val roundedDist = ((leftMeters.toInt() / 10) * 10).coerceAtLeast(10)
            val laneHint = buildEarlyMalayLaneHint(route.steps[step].maneuver, route.steps[step].instruction)
            val spoken = if (laneHint != null) {
                "$roundedDist meter lagi, $laneHint"
            } else {
                "In $roundedDist metres, ${route.steps[step].instruction}"
            }
            speakInstruction(spoken, "nav-step-$step")
            lastSpokenStep = step
        }

        val effectiveSnoozeUntil = maxOf(arrivalPromptSnoozedUntilElapsedMs, liveSnoozedUntilElapsedMs)
        val arrivalRadiusM = if (liveBelumLagiActive) 55.0 else 42.0
        if (GeoMath.distanceMeters(rawHere, route.destination) < arrivalRadiusM &&
            GuidanceState.snapshot.arrivalConfirmationPrompt == null &&
            nowElapsed >= effectiveSnoozeUntil
        ) {
            speakInstruction(
                "Anda telah tiba di ${route.destinationName}. Sila sahkan ketibaan.",
                "nav-arrived-prompt",
                isAlert = true,
            )
            val synopsis = buildCurrentTripSynopsis(route)
            GuidanceState.promptArrivalConfirmation(
                ArrivalConfirmationPrompt(
                    destinationName = route.destinationName,
                    preparedSynopsis = synopsis,
                )
            )
        }
    }

    private fun detectMajorJamAheadMeters(route: RoutePlan, traveledFrac: Float): Int? {
        if (route.distanceMeters < 500.0) return null
        val heavySpan = route.trafficSpans.firstOrNull { span ->
            span.level >= 2 && span.endFraction > traveledFrac + 0.005f &&
                (span.endFraction - maxOf(span.startFraction, traveledFrac)) * route.distanceMeters >= 180.0
        }
        if (heavySpan != null) {
            val aheadFrac = (heavySpan.startFraction - traveledFrac).coerceAtLeast(0f)
            val distM = (aheadFrac * route.distanceMeters).toInt()
            if (distM <= 3500) return distM.coerceAtLeast(150)
        }
        return null
    }

    private fun checkMandatoryHazardAheadAndReroute(
        here: RoutePoint,
        route: RoutePlan,
        nearestGeomIdx: Int,
    ) {
        val activeReports = CommunityHazardRepository.readActiveReports(applicationContext)
        val blocking = activeReports.filter {
            it.hazardType.requiresMandatoryReroute && it.id !in handledBlockingHazardIds
        }
        if (blocking.isEmpty()) return

        for (report in blocking) {
            val hazardPt = RoutePoint(report.latitude, report.longitude)
            val maxCrossTrack = if (report.hazardType == my.muslimmaps.report.RoadHazardType.NATURAL_DISASTER) 35.0 else 22.0
            val match = matchHazardAheadOnActiveCorridor(
                here = here,
                route = route,
                report = report,
                hintGeomIdx = nearestGeomIdx,
                maxCrossTrackMeters = maxCrossTrack,
            )
            val aheadMeters = match?.aheadMeters
            if (aheadMeters != null && aheadMeters <= 12_000.0) {
                handledBlockingHazardIds += report.id
                val distLabel = if (aheadMeters < 1000) "${aheadMeters.toInt()} m" else "%.1f km".format(aheadMeters / 1000.0)
                val isHabitual = route.isHabitualRoutineRoute
                triggerMandatoryRerouteWithChoices(
                    here = here,
                    oldRoute = route,
                    reasonTitle = if (isHabitual) "Amaran Laluan Kebiasaan: ${report.hazardType.titleMs}" else "Lencongan Wajib: ${report.hazardType.titleMs}",
                    reasonDetail = if (isHabitual) {
                        "Laporan '${report.hazardType.titleMs}' dikesan $distLabel di hadapan Laluan Kebiasaan anda. Laluan kebiasaan anda DIKEKALKAN - sila pilih lencongan di bawah hanya jika anda mahu menukar jalan:"
                    } else {
                        "Laporan '${report.hazardType.titleMs}' dikesan $distLabel di hadapan laluan anda. Laluan baharu dipilih secara automatik, atau pilih laluan lain di bawah:"
                    },
                    avoidPoint = hazardPt,
                    advisoryOnlyKeepCurrentRoute = isHabitual,
                )
                break
            }
        }
    }

    /**
     * Pengiraan semula laluan secara senyap & lancar ala Waze (tanpa mengganggu pemandu dengan dialog besar),
     * dihadkan dengan sela masa minimum 45 saat dan hanya apabila GPS tepat.
     */
    private fun triggerSilentOffRouteReroute(
        here: RoutePoint,
        oldRoute: RoutePlan,
    ) {
        activeRerouteJob?.cancel()
        isRerouting = true
        val nowEl = SystemClock.elapsedRealtime()
        lastOffRouteRerouteElapsedMs = nowEl
        lastRerouteMillis = System.currentTimeMillis()
        val keepStop = if (oldRoute.isPrayerStopRoute && !pitstopVisited) oldRoute.prayerStopPoint else null
        GuidanceState.setSilentRerouteBanner("Mengira laluan baharu ikut arah terkini...")
        activeRerouteJob = serviceScope.launch {
            runCatching {
                val fetched = CarOsrmRouter.fetchRoute(
                    origin = here,
                    destination = NavigationDestination(
                        name = oldRoute.destinationName,
                        latitude = oldRoute.destination.latitude,
                        longitude = oldRoute.destination.longitude,
                    ),
                    preservePitstopPoint = keepStop,
                    preservePitstopName = oldRoute.prayerStopMosqueName,
                    preserveBadge = oldRoute.routeBadge,
                    preserveNote = oldRoute.prayerStopDetail,
                )
                if (GuidanceState.snapshot.liveTrafficOverlayOn && fetched.durationInTrafficSeconds == null) {
                    withContext(Dispatchers.IO) {
                        GoogleLiveTrafficRepository.enrichRoutesWithLiveTraffic(
                            origin = here,
                            destination = fetched.destination,
                            plans = listOf(fetched),
                        ).firstOrNull() ?: fetched
                    }
                } else {
                    fetched
                }
            }.onSuccess { newPlan ->
                if (GuidanceState.snapshot.active) {
                    GuidanceState.start(
                        plan = newPlan,
                        origin = here,
                        showDoaBanner = GuidanceState.snapshot.doaBannerActive,
                        keepRerouteNotice = null,
                        isMidDriveReroute = true,
                    )
                    GuidanceState.setSilentRerouteBanner("Laluan dikira semula")
                    serviceScope.launch {
                        delay(4_000L)
                        if (GuidanceState.snapshot.silentRerouteBanner == "Laluan dikira semula") {
                            GuidanceState.setSilentRerouteBanner(null)
                        }
                    }
                }
            }
            isRerouting = false
            offRouteCount = 0
            offRouteFirstElapsedMs = 0L
        }
    }

    private fun triggerMandatoryRerouteWithChoices(
        here: RoutePoint,
        oldRoute: RoutePlan,
        reasonTitle: String,
        reasonDetail: String,
        avoidPoint: RoutePoint?,
        advisoryOnlyKeepCurrentRoute: Boolean = false,
    ) {
        isRerouting = true
        lastRerouteMillis = System.currentTimeMillis()
        if (!doaInProgress) {
            val speech = if (advisoryOnlyKeepCurrentRoute) {
                "Caution. Road hazard reported ahead on your routine route. Detour options are listed for your consideration."
            } else {
                "Route updated due to road hazard ahead"
            }
            speakInstruction(speech, "nav-reroute", isAlert = true)
        }
        val keepStop = if (oldRoute.isPrayerStopRoute && !pitstopVisited) oldRoute.prayerStopPoint else null
        serviceScope.launch {
            runCatching {
                CarOsrmRouter.fetchRerouteAlternatives(
                    origin = here,
                    destination = NavigationDestination(
                        name = oldRoute.destinationName,
                        latitude = oldRoute.destination.latitude,
                        longitude = oldRoute.destination.longitude,
                    ),
                    avoidPoint = avoidPoint,
                    preservePitstopPoint = keepStop,
                    preservePitstopName = oldRoute.prayerStopMosqueName,
                    preserveBadge = oldRoute.routeBadge,
                    preserveNote = oldRoute.prayerStopDetail,
                )
            }.onSuccess { alternatives ->
                if (GuidanceState.snapshot.active && alternatives.isNotEmpty()) {
                    if (advisoryOnlyKeepCurrentRoute) {
                        val notice = MandatoryRerouteNotice(
                            id = System.currentTimeMillis(),
                            reasonTitle = reasonTitle,
                            reasonDetail = reasonDetail,
                            alternativeRoutes = alternatives,
                            appliedRouteIndex = -1,
                            isAdvisoryOnlyForHabitual = true,
                        )
                        GuidanceState.publishAdvisoryRerouteNotice(notice)
                    } else {
                        val primaryNew = alternatives.first()
                        val notice = MandatoryRerouteNotice(
                            id = System.currentTimeMillis(),
                            reasonTitle = reasonTitle,
                            reasonDetail = reasonDetail,
                            alternativeRoutes = alternatives,
                            appliedRouteIndex = 0,
                            isAdvisoryOnlyForHabitual = false,
                        )
                        GuidanceState.start(
                            plan = primaryNew,
                            origin = here,
                            showDoaBanner = GuidanceState.snapshot.doaBannerActive,
                            keepRerouteNotice = notice,
                            isMidDriveReroute = true,
                        )
                    }
                }
            }
            isRerouting = false
            offRouteCount = 0
        }
    }

    private fun selectFemaleMalayVoice(engine: TextToSpeech) {
        val msLocales = listOf(Locale.forLanguageTag("ms-MY"), Locale.forLanguageTag("ms"), Locale.forLanguageTag("id-ID"))
        val bestLocale = msLocales.firstOrNull { engine.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE }
        if (bestLocale != null) {
            engine.language = bestLocale
        }
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        val malayVoices = voices.filter { v ->
            val lang = v.locale?.language?.lowercase(Locale.US).orEmpty()
            lang == "ms" || lang == "zsm" || lang == "id"
        }
        val femaleVoice = malayVoices.firstOrNull { v ->
            val n = v.name.lowercase(Locale.US)
            "female" in n || "woman" in n || "mse" in n || "f00" in n || "msd" in n
        } ?: malayVoices.firstOrNull { !it.isNetworkConnectionRequired } ?: malayVoices.firstOrNull()
        if (femaleVoice != null) {
            runCatching { engine.voice = femaleVoice }
        }
    }

    private fun buildEarlyMalayLaneHint(maneuver: String, instruction: String): String? {
        val m = maneuver.lowercase(Locale.US)
        val inst = instruction.lowercase(Locale.US)
        return when {
            "uturn" in m || "u-turn" in inst -> "berada di lorong paling kanan untuk membuat pusingan U."
            "roundabout" in m || "roundabout" in inst -> "bersedia masuk ke bulatan dan ikut lorong yang betul."
            "right" in m || "turn right" in inst -> "berada di lorong kanan untuk membelok ke kanan."
            "left" in m || "turn left" in inst -> "berada di lorong kiri untuk membelok ke kiri."
            else -> null
        }
    }

    private fun speakInstruction(text: String, utteranceId: String, isAlert: Boolean = false) {
        if (!ttsReady) return
        val shouldSpeak = when (GuidanceState.snapshot.audioMode) {
            NavAudioMode.FULL -> true
            NavAudioMode.ALERTS_ONLY -> isAlert
            NavAudioMode.SILENT -> false
        }
        if (!shouldSpeak) return
        serviceScope.launch(Dispatchers.Main) {
            val engine = tts ?: return@launch
            runCatching {
                val isMalay = isAlert ||
                    utteranceId.startsWith("nav-safety-") ||
                    utteranceId == "nav-arrived-prompt" ||
                    text.startsWith("Perhatian!") ||
                    text.startsWith("Amaran!") ||
                    text.startsWith("Awas!") ||
                    text.startsWith("Isyarat") ||
                    text.startsWith("Perlahankan") ||
                    text.startsWith("Memasuki") ||
                    text.startsWith("Anda telah") ||
                    "meter lagi" in text
                if (isMalay) {
                    selectFemaleMalayVoice(engine)
                    engine.setPitch(1.05f)
                } else {
                    engine.language = Locale.UK
                    engine.setPitch(1.0f)
                }
                engine.setSpeechRate(1.0f)
                requestNavAudioFocus()
                val mode = if (doaInProgress) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
                engine.speak(text, mode, null, utteranceId)
            }
        }
    }

    private fun requestNavAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.requestAudioFocus(it) }
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }
    }

    private fun abandonNavAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(null)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        client.removeLocationUpdates(callback)
        DoaKenderaanManager.stopActivePlayback()
        abandonNavAudioFocus()
        tts?.stop()
        tts?.shutdown()
        tts = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Navigation", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun safePromoteToForeground(note: Notification): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, note)
        }
        true
    }.getOrElse {
        runCatching { stopSelf() }
        false
    }

    private fun updateForegroundNotification(text: String) {
        runCatching {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            manager.notify(NOTIFICATION_ID, notification(text))
        }
    }

    private fun notification(text: String): Notification {
        val stopIntent = Intent(this, NavigationTrackingService::class.java).apply {
            action = ACTION_STOP_NAVIGATION
        }
        val stopPending = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle("LaluMana? navigation")
            .setContentText(text)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
            .build()
    }

    private fun evaluateProactivePrayerVoiceReminderIfNeeded(
        nowElapsed: Long,
        driverPt: RoutePoint,
        route: RoutePlan,
        remainingDurationSeconds: Long,
    ) {
        if (doaInProgress || pendingDoaRecitation || prayerVoiceEvalBusy) return
        if (nowElapsed - lastPrayerVoiceEvalElapsedMs < 45_000L) return
        val alreadyHasPitstop = route.isPrayerStopRoute && !pitstopVisited && route.prayerStopPoint != null
        if (alreadyHasPitstop) return
        lastPrayerVoiceEvalElapsedMs = nowElapsed
        prayerVoiceEvalBusy = true
        val modeId = GuidanceState.snapshot.musafirModeId
        val remEtaMins = remainingDurationSeconds / 60L

        serviceScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) {
                    runCatching {
                        PrayerScheduleHelper.resolveForCoordinate(
                            applicationContext,
                            driverPt.latitude,
                            driverPt.longitude,
                        )
                    }.getOrNull()
                }
                val win = summary?.activeWindow
                val minsLeft = summary?.minutesUntilActiveEnd
                if (win != null && minsLeft != null && shouldAnnounceClosingPrayerWindow(
                        prayerName = win.name,
                        minutesLeft = minsLeft,
                        remainingEtaMinutes = remEtaMins,
                        musafirModeId = modeId,
                    )
                ) {
                    if (spokenClosingPrayerWindows.add(win.name) && !doaInProgress && !pendingDoaRecitation) {
                        speakInstruction(
                            "Peringatan mesra. Waktu ${win.name} berbaki $minsLeft minit lagi sebelum masuk ${win.endBoundaryName}. Anda boleh memilih masjid atau hentian R and R di hadapan untuk singgah solat.",
                            "nav-prayer-closing-${win.name}",
                            isAlert = true,
                        )
                    }
                }
            } finally {
                prayerVoiceEvalBusy = false
            }
        }
    }

    private fun applyPitstopDetourToActiveRoute(
        stopName: String,
        stopPoint: RoutePoint,
        facilityNote: String,
    ) {
        val snap = GuidanceState.snapshot
        val oldRoute = snap.route ?: return
        val here = snap.currentLocation ?: return
        if (!snap.active) return

        activeRerouteJob?.cancel()
        isRerouting = true
        pitstopVisited = false
        GuidanceState.setSilentRerouteBanner("Menambah singgahan ke $stopName...")
        activeRerouteJob = serviceScope.launch {
            runCatching {
                val fetched = CarOsrmRouter.fetchRoute(
                    origin = here,
                    destination = NavigationDestination(
                        name = oldRoute.destinationName,
                        latitude = oldRoute.destination.latitude,
                        longitude = oldRoute.destination.longitude,
                    ),
                    preservePitstopPoint = stopPoint,
                    preservePitstopName = stopName,
                    preserveBadge = "Singgah R&R / Solat",
                    preserveNote = facilityNote.ifBlank { "Singgahan perjalanan" },
                )
                if (GuidanceState.snapshot.liveTrafficOverlayOn && fetched.durationInTrafficSeconds == null) {
                    withContext(Dispatchers.IO) {
                        GoogleLiveTrafficRepository.enrichRoutesWithLiveTraffic(
                            origin = here,
                            destination = fetched.destination,
                            plans = listOf(fetched),
                        ).firstOrNull() ?: fetched
                    }
                } else {
                    fetched
                }
            }.onSuccess { newPlan ->
                if (GuidanceState.snapshot.active) {
                    cachedUpcomingRnr = null
                    GuidanceState.start(
                        plan = newPlan,
                        origin = here,
                        showDoaBanner = GuidanceState.snapshot.doaBannerActive,
                        keepRerouteNotice = null,
                        isMidDriveReroute = true,
                    )
                    val bannerMsg = "Singgahan ditambah: $stopName"
                    GuidanceState.setSilentRerouteBanner(bannerMsg)
                    if (!doaInProgress && !pendingDoaRecitation) {
                        speakInstruction(
                            "Singgahan ditambah ke $stopName sebelum meneruskan perjalanan ke destinasi.",
                            "nav-pitstop-added",
                            isAlert = false,
                        )
                    }
                    serviceScope.launch {
                        delay(5_000L)
                        if (GuidanceState.snapshot.silentRerouteBanner == bannerMsg) {
                            GuidanceState.setSilentRerouteBanner(null)
                        }
                    }
                }
            }.onFailure { err ->
                DiagnosticLogRecorder.recordError(
                    applicationContext,
                    "PITSTOP",
                    "Gagal menambah singgahan ke $stopName",
                    err,
                )
                GuidanceState.setSilentRerouteBanner("Gagal mengira laluan singgahan")
            }
            isRerouting = false
        }
    }

    companion object {
        private const val CHANNEL_ID = "lalumana_navigation"
        private const val NOTIFICATION_ID = 301
        private const val DOA_UTTERANCE_ID = "nav-doa-kenderaan"
        private const val HIGHWAY_CRUISING_THRESHOLD_KMH = 80f
        private const val JAM_ALERT_COOLDOWN_MS = 90_000L
        private const val GPS_LOST_GRACE_MS = 15_000L
        private const val OFF_ROUTE_CONFIRM_MS = 1_600L
        private const val OFF_ROUTE_COOLDOWN_MS = 5_500L
        private const val BELUM_LAGI_SNOOZE_MS = 90_000L
        const val ACTION_STOP_NAVIGATION = "my.muslimmaps.navigation.STOP"
        const val ACTION_HOLD_FOR_CAR = "my.muslimmaps.navigation.HOLD_FOR_CAR"
        const val ACTION_RELEASE_CAR = "my.muslimmaps.navigation.RELEASE_CAR"
        const val ACTION_SNOOZE_ARRIVAL = "my.muslimmaps.navigation.SNOOZE_ARRIVAL"
        const val ACTION_FORCE_ARRIVAL_PROMPT = "my.muslimmaps.navigation.FORCE_ARRIVAL_PROMPT"
        const val ACTION_SKIP_DOA = "my.muslimmaps.navigation.SKIP_DOA"
        const val ACTION_CHECK_HAZARD_REROUTE = "my.muslimmaps.navigation.CHECK_HAZARD"
        const val ACTION_ADD_PITSTOP = "my.muslimmaps.navigation.ADD_PITSTOP"
        const val EXTRA_PLAY_DOA = "my.muslimmaps.navigation.EXTRA_PLAY_DOA"
        const val EXTRA_PITSTOP_NAME = "my.muslimmaps.navigation.EXTRA_PITSTOP_NAME"
        const val EXTRA_PITSTOP_LAT = "my.muslimmaps.navigation.EXTRA_PITSTOP_LAT"
        const val EXTRA_PITSTOP_LON = "my.muslimmaps.navigation.EXTRA_PITSTOP_LON"
        const val EXTRA_PITSTOP_NOTE = "my.muslimmaps.navigation.EXTRA_PITSTOP_NOTE"

        internal fun shouldAnnounceClosingPrayerWindow(
            prayerName: String,
            minutesLeft: Long,
            remainingEtaMinutes: Long,
            musafirModeId: String,
        ): Boolean {
            if (minutesLeft !in 5L..30L) return false
            if (remainingEtaMinutes < (minutesLeft - 2L)) return false
            val isDeferredByJamakTakhir = musafirModeId.equals("JAMAK_TAKHIR", ignoreCase = true) &&
                (prayerName.equals("Zohor", ignoreCase = true) || prayerName.equals("Maghrib", ignoreCase = true))
            return !isDeferredByJamakTakhir
        }

        fun requestPitstopDetour(
            context: Context,
            stopName: String,
            latitude: Double,
            longitude: Double,
            facilityNote: String = "",
        ) {
            val appCtx = context.applicationContext
            runCatching {
                appCtx.startService(
                    Intent(appCtx, NavigationTrackingService::class.java)
                        .setAction(ACTION_ADD_PITSTOP)
                        .putExtra(EXTRA_PITSTOP_NAME, stopName)
                        .putExtra(EXTRA_PITSTOP_LAT, latitude)
                        .putExtra(EXTRA_PITSTOP_LON, longitude)
                        .putExtra(EXTRA_PITSTOP_NOTE, facilityNote),
                )
            }
        }

        private val liveLock = Any()
        @Volatile private var liveStartElapsedMs: Long = 0L
        @Volatile private var liveLastPoint: RoutePoint? = null
        @Volatile private var liveDistanceMeters: Double = 0.0
        @Volatile private var liveMovingMs: Long = 0L
        @Volatile private var liveMaxSpeedKmh: Double = 0.0
        @Volatile private var liveJamStopsCount: Int = 0
        @Volatile private var liveOverspeedCount: Int = 0
        @Volatile private var liveWorstOverspeedSummary: String? = null
        private var liveIncidentCounts: Map<String, Int> = emptyMap()

        @Volatile var liveSnoozedUntilElapsedMs: Long = 0L
            private set
        @Volatile var liveBelumLagiActive: Boolean = false
            private set

        internal fun resetLiveTelemetryMirror(nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
            synchronized(liveLock) {
                liveStartElapsedMs = nowElapsedMs
                liveLastPoint = null
                liveDistanceMeters = 0.0
                liveMovingMs = 0L
                liveMaxSpeedKmh = 0.0
                liveJamStopsCount = 0
                liveOverspeedCount = 0
                liveWorstOverspeedSummary = null
                liveIncidentCounts = emptyMap()
                liveSnoozedUntilElapsedMs = 0L
                liveBelumLagiActive = false
            }
        }

        internal fun syncLiveTelemetryMirror(
            startMs: Long,
            lastPt: RoutePoint?,
            distMeters: Double,
            movMs: Long,
            maxKmh: Double,
            jamStops: Int,
            overCount: Int,
            worstOver: String?,
            incidents: Map<String, Int> = emptyMap(),
        ) {
            synchronized(liveLock) {
                if (startMs > 0L) liveStartElapsedMs = startMs
                if (lastPt != null) liveLastPoint = lastPt
                if (distMeters >= liveDistanceMeters) liveDistanceMeters = distMeters
                if (movMs >= liveMovingMs) liveMovingMs = movMs
                if (maxKmh > liveMaxSpeedKmh) liveMaxSpeedKmh = maxKmh
                if (jamStops >= liveJamStopsCount) liveJamStopsCount = jamStops
                if (overCount >= liveOverspeedCount) liveOverspeedCount = overCount
                if (!worstOver.isNullOrBlank()) liveWorstOverspeedSummary = worstOver
                if (incidents.isNotEmpty()) liveIncidentCounts = LinkedHashMap(incidents)
            }
        }

        /**
         * Pilihan "Belum Lagi": menutup kad ketibaan kecil & meneruskan kiraan masa, jarak dan jejak laluan.
         */
        fun snoozeArrivalKeepCounting(context: Context) {
            val untilMs = SystemClock.elapsedRealtime() + BELUM_LAGI_SNOOZE_MS
            liveSnoozedUntilElapsedMs = untilMs
            liveBelumLagiActive = true
            GuidanceState.dismissArrivalPromptKeepDriving()
            runCatching {
                context.applicationContext.startService(
                    Intent(context.applicationContext, NavigationTrackingService::class.java)
                        .setAction(ACTION_SNOOZE_ARRIVAL)
                )
            }
        }

        /**
         * Pilihan "Tamat": mengira keseluruhan perjalanan (termasuk lanjutan selepas "Belum Lagi") tepat hingga
         * ke titik semasa, menjalankan pembelajaran corak laluan Smart Engine, merekod jurnal & memaparkan Sinopsis.
         */
        fun completeActiveJourneyAndBuildSynopsis(
            context: Context,
            musafirModeId: String = GuidanceState.snapshot.musafirModeId,
        ): TripSynopsisReport? {
            val appCtx = context.applicationContext
            val curSnap = GuidanceState.snapshot
            val route = curSnap.route ?: return null
            val nowEl = SystemClock.elapsedRealtime()

            val startMs: Long
            var distM: Double
            val movMs: Long
            val maxKmh: Double
            val jamCnt: Int
            val overCnt: Int
            val worstOver: String?
            val incMap: Map<String, Int>
            val prevPt: RoutePoint?

            synchronized(liveLock) {
                startMs = liveStartElapsedMs.takeIf { it > 0L }
                    ?: GuidanceState.lastNavigationStartElapsedMs.takeIf { it > 0L }
                    ?: nowEl
                distM = liveDistanceMeters
                movMs = liveMovingMs
                maxKmh = liveMaxSpeedKmh
                jamCnt = liveJamStopsCount
                overCnt = liveOverspeedCount
                worstOver = liveWorstOverspeedSummary
                incMap = LinkedHashMap(liveIncidentCounts)
                prevPt = liveLastPoint
            }

            curSnap.currentLocation?.let { endLoc ->
                if (prevPt != null) {
                    val tailMeters = GeoMath.distanceMeters(prevPt, endLoc)
                    if (tailMeters in 0.8..350.0) {
                        distM += tailMeters
                    }
                }
                HabitualRouteManager.onDriveBreadcrumbFix(endLoc)
            }

            val totalElapsedSec = ((nowEl - startMs) / 1000L).coerceAtLeast(1L)
            val finalDistanceM = when {
                distM >= 30.0 -> distM
                curSnap.arrivalConfirmationPrompt != null ->
                    maxOf(distM, curSnap.arrivalConfirmationPrompt.preparedSynopsis.totalDistanceMeters)
                else -> (route.distanceMeters * curSnap.traveledFraction.coerceIn(0.05f, 1f)).coerceAtLeast(distM)
            }
            val movingSec = (movMs / 1000L)
                .coerceAtLeast(if (finalDistanceM > 25.0) minOf(totalElapsedSec, 1L) else 0L)
                .let { rawMov ->
                    if (rawMov <= 1L && totalElapsedSec > 5L && finalDistanceM >= 50.0) totalElapsedSec else rawMov
                }

            val avgKmh = if (movingSec > 0L) {
                ((finalDistanceM / 1000.0) / (movingSec.toDouble() / 3600.0)).coerceIn(0.0, 220.0)
            } else 0.0
            val peakKmh = maxOf(maxKmh, avgKmh)

            // 1. Nilaikan perbandingan Laluan Anda vs Route A/B/C sebelum jejak breadcrumb dikosongkan
            val cmpEval = HabitualRouteManager.evaluateSynopsisRouteComparison(
                route = route,
                actualDurationSeconds = totalElapsedSec,
                actualDistanceMeters = finalDistanceM,
            )

            // 2. Periksa & pelajari corak laluan penuh yang telah diselesaikan pemandu hingga titik "Tamat"
            val learnedNow = runCatching {
                HabitualRouteManager.finalizeAndLearnDriveSession(appCtx, route)
            }.getOrDefault(false)
            runCatching { UnplottedRoadLearner.flushActiveOffMapTraceIfValid(appCtx) }

            val finalSynopsis = TripSynopsisReport(
                destinationName = route.destinationName,
                totalDistanceMeters = finalDistanceM,
                movingDurationSeconds = movingSec,
                totalElapsedSeconds = totalElapsedSec,
                averageSpeedKmh = avgKmh,
                maxSpeedKmh = peakKmh,
                zeroSpeedStopsOverOneMinCount = jamCnt,
                speedLimitExceedCount = overCnt,
                worstOverspeedSummary = worstOver,
                incidentCountsByTitle = incMap,
                usedManualCustomPattern = cmpEval.first,
                patternLearned = cmpEval.first || route.isHabitualRoutineRoute || learnedNow,
                chosenRouteLabel = cmpEval.second,
                routeComparisons = cmpEval.third,
            )

            runCatching {
                TripAnalyticsJournal.recordCompletedTrip(
                    context = appCtx,
                    synopsis = finalSynopsis,
                    musafirMode = musafirModeId,
                )
            }

            liveBelumLagiActive = false
            liveSnoozedUntilElapsedMs = 0L
            GuidanceState.confirmArrivalAndShowSynopsis(finalSynopsis)

            runCatching {
                appCtx.startService(
                    Intent(appCtx, NavigationTrackingService::class.java)
                        .setAction(ACTION_STOP_NAVIGATION)
                )
            }.onFailure {
                runCatching { appCtx.stopService(Intent(appCtx, NavigationTrackingService::class.java)) }
            }
            return finalSynopsis
        }
    }
}
