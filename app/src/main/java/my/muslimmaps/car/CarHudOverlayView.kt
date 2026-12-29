package my.muslimmaps.car

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.GuidanceSnapshot
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.prayer.LivePrayerOverlayModel
import my.muslimmaps.prayer.PrayerScheduleHelper
import my.muslimmaps.qibla.QiblaBearing
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lapisan HUD visual untuk Android Auto (VirtualDisplay Presentation) yang memadankan identiti
 * LaluMana? di telefon: Kompas Kiblat, Info Waktu Solat & Masjid, Doa Kenderaan, Speedometer,
 * Amaran Kesesakan (!) dan status "Signal GPS tidak dapat dikesan" di dalam kawasan selamat visibleArea.
 */
internal class CarHudOverlayView(
    context: Context,
    private val densityScale: Float,
) : FrameLayout(context) {

    private val safeAreaContainer = FrameLayout(context)
    private val qiblaView = QiblaCompassHudView(context, densityScale)

    private val prayerCard = LinearLayout(context)
    private val prayerTitleText = TextView(context)
    private val prayerCountdownText = TextView(context)
    private val prayerMosqueText = TextView(context)

    private val doaCard = LinearLayout(context)
    private val doaHeaderText = TextView(context)
    private val doaArabicText = TextView(context)
    private val doaMeaningText = TextView(context)

    private val statusBannerText = TextView(context)
    private val weatherPillText = TextView(context)
    private val rnrPillText = TextView(context)
    private val speedCard = LinearLayout(context)
    private val speedLimitSignBox = LinearLayout(context)
    private val speedValueText = TextView(context)
    private val speedUnitText = TextView(context)
    private val idleQuotePill = TextView(context)

    private val jamAlertCard = LinearLayout(context)
    private val jamBangText = TextView(context)
    private val jamTitleText = TextView(context)
    private val jamDetailText = TextView(context)

    private val arrivalCenterCard = LinearLayout(context)
    private val arrivalCenterTitleText = TextView(context)
    private val arrivalCenterDestText = TextView(context)
    private val arrivalCenterHintText = TextView(context)

    private var currentPrayerModel: LivePrayerOverlayModel? = null
    private var currentSnapshot: GuidanceSnapshot = GuidanceSnapshot()
    private var currentLocationPoint: RoutePoint? = null

    init {
        isClickable = false
        isFocusable = false
        clipChildren = false
        clipToPadding = false

        addView(
            safeAreaContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )

        // 1. Blok Atas Kiri: Kompas Kiblat + Kad Waktu Solat + Kad Doa Kenderaan
        val topLeftColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(6)
            setPadding(p, p, p, p)
        }

        val qiblaPrayerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }

        qiblaPrayerRow.addView(
            qiblaView,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            },
        )

        prayerCard.apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg(
                fillColor = Color.argb(222, 16, 26, 36),
                strokeColor = Color.argb(200, 16, 185, 129),
                radiusPx = dpF(12f),
                strokePx = dp(1),
            )
            setPadding(dp(9), dp(6), dp(9), dp(6))
            maxWidth(prayerTitleText)
            maxWidth(prayerCountdownText)
            maxWidth(prayerMosqueText)
            prayerTitleText.apply {
                setTextColor(Color.rgb(167, 243, 208))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(11.5f))
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            prayerCountdownText.apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(11f))
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            prayerMosqueText.apply {
                setTextColor(Color.rgb(191, 219, 254))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(10.5f))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(prayerTitleText)
            addView(prayerCountdownText)
            addView(prayerMosqueText)
            visibility = GONE
        }
        qiblaPrayerRow.addView(
            prayerCard,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT),
        )
        topLeftColumn.addView(qiblaPrayerRow)

        weatherPillText.apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(10f))
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = pillBg(
                fillColor = Color.argb(198, 15, 23, 42),
                strokeColor = Color.argb(70, 255, 255, 255),
                radiusPx = dpF(10f),
                strokePx = dp(1),
            )
            setPadding(dp(8), dp(4), dp(8), dp(4))
            visibility = GONE
        }
        topLeftColumn.addView(
            weatherPillText,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            },
        )

        rnrPillText.apply {
            setTextColor(Color.rgb(209, 250, 229))
            setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(10f))
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = pillBg(
                fillColor = Color.argb(215, 6, 78, 59),
                strokeColor = Color.rgb(52, 211, 153),
                radiusPx = dpF(10f),
                strokePx = dp(1),
            )
            setPadding(dp(8), dp(4), dp(8), dp(4))
            visibility = GONE
        }
        topLeftColumn.addView(
            rnrPillText,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            },
        )

        doaCard.apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg(
                fillColor = Color.argb(236, 6, 78, 59),
                strokeColor = Color.rgb(52, 211, 153),
                radiusPx = dpF(12f),
                strokePx = dp(1),
            )
            setPadding(dp(10), dp(7), dp(10), dp(7))
            doaHeaderText.apply {
                text = "Doa Menaiki Kenderaan"
                setTextColor(Color.rgb(253, 230, 138))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(11f))
                typeface = Typeface.DEFAULT_BOLD
            }
            doaArabicText.apply {
                text = DoaKenderaanManager.ARABIC_TEXT
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(13f))
                typeface = Typeface.DEFAULT_BOLD
            }
            doaMeaningText.apply {
                text = DoaKenderaanManager.MALAY_MEANING
                setTextColor(Color.rgb(209, 250, 229))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(10f))
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(doaHeaderText)
            addView(doaArabicText)
            addView(doaMeaningText)
            visibility = GONE
        }
        topLeftColumn.addView(
            doaCard,
            LinearLayout.LayoutParams(dp(245), LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            },
        )

        safeAreaContainer.addView(
            topLeftColumn,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START),
        )

        // 2. Sepanduk Status Atas Tengah: GPS Terputus / Kiraan Semula Senyap
        statusBannerText.apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(12f))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(6), dp(12), dp(6))
            gravity = Gravity.CENTER
            visibility = GONE
        }
        safeAreaContainer.addView(
            statusBannerText,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                topMargin = dp(6)
            },
        )

        // 3. Lencana Berkembar HAD LAJU (Papan Tanda Putih-Merah) + Speedometer Digital KM/h (Bawah Kiri)
        speedCard.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg(
                fillColor = Color.argb(236, 17, 24, 39),
                strokeColor = Color.rgb(52, 211, 153),
                radiusPx = dpF(14f),
                strokePx = dp(2),
            )
            setPadding(dp(6), dp(5), dp(10), dp(5))

            val limitBox = speedLimitSignBox.apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = pillBg(
                    fillColor = Color.WHITE,
                    strokeColor = Color.rgb(211, 47, 47),
                    radiusPx = dpF(9f),
                    strokePx = dp(2),
                )
                setPadding(dp(5), dp(2), dp(5), dp(2))
                val limitHeader = TextView(context).apply {
                    text = "HAD LAJU"
                    setTextColor(Color.rgb(31, 41, 55))
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(7.2f))
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                }
                speedUnitText.apply {
                    text = "60"
                    setTextColor(Color.rgb(183, 28, 28))
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(14f))
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                }
                addView(limitHeader)
                addView(speedUnitText)
            }

            val actualCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), 0, dp(2), 0)
                speedValueText.apply {
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(19f))
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    text = "0"
                }
                val kmhCaption = TextView(context).apply {
                    text = "KM/h"
                    setTextColor(Color.rgb(167, 243, 208))
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(9f))
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                }
                addView(speedValueText)
                addView(kmhCaption)
            }

            addView(limitBox)
            addView(actualCol)
            visibility = GONE
        }
        safeAreaContainer.addView(
            speedCard,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
                marginStart = dp(8)
                bottomMargin = dp(8)
            },
        )

        // 4. Petikan Ikonik Bawah Skrin semasa mod menunggu
        idleQuotePill.apply {
            text = "LaluMana?  |  \"Ijazah terbaik datangnya dari jalanan\""
            setTextColor(Color.rgb(209, 250, 229))
            setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(10.5f))
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            background = pillBg(
                fillColor = Color.argb(205, 6, 78, 59),
                strokeColor = Color.argb(180, 52, 211, 153),
                radiusPx = dpF(14f),
                strokePx = dp(1),
            )
            setPadding(dp(11), dp(4), dp(11), dp(4))
        }
        safeAreaContainer.addView(
            idleQuotePill,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(8)
            },
        )

        // 5. Kad Amaran Kesesakan Lebuh Raya (!) di Tengah Skrin
        jamAlertCard.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = pillBg(
                fillColor = Color.argb(242, 213, 0, 0),
                strokeColor = Color.WHITE,
                radiusPx = dpF(18f),
                strokePx = dp(2),
            )
            setPadding(dp(18), dp(12), dp(18), dp(12))
            jamBangText.apply {
                text = "!"
                setTextColor(Color.rgb(213, 0, 0))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(28f))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.WHITE)
                }
            }
            jamTitleText.apply {
                text = "AWAS! TRAFFIC JAM BESAR DI HADAPAN"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(13f))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            jamDetailText.apply {
                setTextColor(Color.rgb(255, 245, 157))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(11.5f))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            addView(jamBangText, LinearLayout.LayoutParams(dp(46), dp(46)).apply { bottomMargin = dp(4) })
            addView(jamTitleText)
            addView(jamDetailText)
            visibility = GONE
        }
        safeAreaContainer.addView(
            jamAlertCard,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER),
        )

        // 6. Kad Kecil & Centre Ketibaan ("Anda sudah tiba di lokasi") Berbingkai Pastel
        arrivalCenterCard.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = pillBg(
                fillColor = Color.argb(246, 255, 253, 247), // #FFFDF7 Warm Cream Pastel
                strokeColor = Color.rgb(51, 65, 85),        // #334155 Crisp Slate Frame
                radiusPx = dpF(16f),
                strokePx = dp(2),
            )
            setPadding(dp(14), dp(10), dp(14), dp(10))

            arrivalCenterTitleText.apply {
                text = "Anda sudah tiba di lokasi"
                setTextColor(Color.rgb(15, 23, 42))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(12.5f))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxLines = 1
            }
            arrivalCenterDestText.apply {
                setTextColor(Color.rgb(71, 85, 105))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(11f))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxWidth = dp(235)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            arrivalCenterHintText.apply {
                text = "▶ Belum Lagi (Teruskan)   •   ✕ Tamat (Sinopsis)"
                setTextColor(Color.rgb(3, 105, 161))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, dpF(10f))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(4), dp(8), dp(2))
            }
            addView(arrivalCenterTitleText)
            addView(arrivalCenterDestText)
            addView(arrivalCenterHintText)
            visibility = GONE
        }
        safeAreaContainer.addView(
            arrivalCenterCard,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER),
        )
    }

    fun startSensors() {
        qiblaView.start()
    }

    fun stopSensors() {
        qiblaView.stop()
    }

    fun updateSafeArea(area: Rect?, surfaceWidth: Int, surfaceHeight: Int) {
        val lp = safeAreaContainer.layoutParams as? LayoutParams ?: return
        val minLeftPad = dp(44)
        val minRightPad = dp(24)
        val minVertPad = dp(16)
        if (area != null && surfaceWidth > 0 && surfaceHeight > 0) {
            lp.leftMargin = area.left.coerceAtLeast(minLeftPad)
            lp.topMargin = area.top.coerceAtLeast(minVertPad)
            lp.rightMargin = (surfaceWidth - area.right).coerceAtLeast(minRightPad)
            lp.bottomMargin = (surfaceHeight - area.bottom).coerceAtLeast(minVertPad)
            val compact = area.height() < dp(240)
            doaCard.visibility = if (compact) GONE else doaCard.visibility
        } else {
            lp.setMargins(minLeftPad, minVertPad, minRightPad, minVertPad)
        }
        safeAreaContainer.layoutParams = lp
    }

    fun render(
        snapshot: GuidanceSnapshot,
        locationPoint: RoutePoint?,
        prayerModel: LivePrayerOverlayModel?,
    ) {
        currentSnapshot = snapshot
        currentLocationPoint = locationPoint
        currentPrayerModel = prayerModel

        qiblaView.setLocation(locationPoint)
        refreshPrayerCountdown()

        my.muslimmaps.safety.CorridorWeatherChecker.refreshNonBlockingIfNeeded(
            here = locationPoint,
            routeGeometry = snapshot.route?.geometry.orEmpty(),
            destinationPoint = if (snapshot.active) snapshot.route?.destination else null,
        )
        val weatherLabel = my.muslimmaps.safety.CorridorWeatherChecker.weatherBannerText(snapshot.active)
        if (!weatherLabel.isNullOrBlank()) {
            weatherPillText.text = weatherLabel
            weatherPillText.visibility = VISIBLE
        } else {
            weatherPillText.visibility = GONE
        }

        val rnrBanner = if (snapshot.active) snapshot.upcomingHighwayRnr else null
        if (rnrBanner != null) {
            rnrPillText.text = "🛣️ ${rnrBanner.stop.name} · ${rnrBanner.formattedDistanceLabel()} (${rnrBanner.facilityBadge})"
            rnrPillText.visibility = VISIBLE
        } else {
            rnrPillText.visibility = GONE
        }

        doaCard.visibility = if (snapshot.active && snapshot.doaBannerActive) VISIBLE else GONE

        when {
            snapshot.gpsSignalLost -> {
                statusBannerText.text = "Signal GPS tidak dapat dikesan"
                statusBannerText.background = pillBg(
                    fillColor = Color.argb(240, 180, 83, 9),
                    strokeColor = Color.rgb(253, 230, 138),
                    radiusPx = dpF(12f),
                    strokePx = dp(1),
                )
                statusBannerText.visibility = VISIBLE
            }
            snapshot.suddenDecelerationAlert != null -> {
                val da = snapshot.suddenDecelerationAlert
                statusBannerText.text = "AWAS ${da.distanceAheadMeters}m: ${da.zoneTitle} - Kurangkan ke ${da.targetSpeedKmh} km/j"
                statusBannerText.background = pillBg(
                    fillColor = Color.argb(242, 180, 83, 9),
                    strokeColor = Color.rgb(254, 240, 138),
                    radiusPx = dpF(12f),
                    strokePx = dp(2),
                )
                statusBannerText.visibility = VISIBLE
            }
            snapshot.approachingSafetyAlert != null -> {
                val sa = snapshot.approachingSafetyAlert
                val lim = sa.alert.speedLimitKmh?.let { " ($it km/j)" }.orEmpty()
                statusBannerText.text = "AWAS ${sa.distanceAheadMeters}m: ${sa.alert.title}$lim"
                statusBannerText.background = pillBg(
                    fillColor = Color.argb(242, 185, 28, 28),
                    strokeColor = Color.rgb(254, 202, 202),
                    radiusPx = dpF(12f),
                    strokePx = dp(2),
                )
                statusBannerText.visibility = VISIBLE
            }
            snapshot.activeSlowZoneBadge != null -> {
                statusBannerText.text = snapshot.activeSlowZoneBadge
                statusBannerText.background = pillBg(
                    fillColor = Color.argb(236, 153, 27, 27),
                    strokeColor = Color.rgb(254, 202, 202),
                    radiusPx = dpF(12f),
                    strokePx = dp(1),
                )
                statusBannerText.visibility = VISIBLE
            }
            snapshot.silentRerouteBanner != null -> {
                statusBannerText.text = snapshot.silentRerouteBanner
                statusBannerText.background = pillBg(
                    fillColor = Color.argb(235, 6, 95, 70),
                    strokeColor = Color.rgb(110, 231, 183),
                    radiusPx = dpF(12f),
                    strokePx = dp(1),
                )
                statusBannerText.visibility = VISIBLE
            }
            snapshot.active && snapshot.route != null && snapshot.distanceToNextMeters in 1f..650f -> {
                val curStep = snapshot.route.steps.getOrNull(snapshot.stepIndex)
                val m = curStep?.maneuver?.lowercase(Locale.US).orEmpty()
                val inst = curStep?.instruction?.lowercase(Locale.US).orEmpty()
                val laneText = when {
                    "uturn" in m || "u-turn" in inst -> "[ ·  ·  ↺ ] Lorong Paling Kanan (${snapshot.distanceToNextMeters.toInt()} m)"
                    "roundabout" in m || "roundabout" in inst -> "[ ↰  ⬆  · ] Masuk Bulatan (${snapshot.distanceToNextMeters.toInt()} m)"
                    "right" in m || "turn right" in inst -> "[ ·  ·  ↱ ] Lorong Kanan (${snapshot.distanceToNextMeters.toInt()} m)"
                    "left" in m || "turn left" in inst -> "[ ↰  ·  · ] Lorong Kiri (${snapshot.distanceToNextMeters.toInt()} m)"
                    else -> null
                }
                if (laneText != null) {
                    statusBannerText.text = laneText
                    statusBannerText.background = pillBg(
                        fillColor = Color.argb(235, 21, 128, 61),
                        strokeColor = Color.rgb(134, 239, 172),
                        radiusPx = dpF(12f),
                        strokePx = dp(1),
                    )
                    statusBannerText.visibility = VISIBLE
                } else {
                    statusBannerText.visibility = GONE
                }
            }
            else -> statusBannerText.visibility = GONE
        }

        if (snapshot.active) {
            speedCard.visibility = VISIBLE
            idleQuotePill.visibility = GONE
            val kmh = snapshot.currentSpeedKmh.toInt().coerceAtLeast(0)
            val verified = snapshot.currentSpeedLimitVerified && snapshot.currentSpeedLimitKmh >= 15
            val limit = if (verified) snapshot.currentSpeedLimitKmh.coerceIn(15, 130) else 0
            val over = verified && (snapshot.isOverSpeedLimit || (kmh - limit >= 5))
            speedLimitSignBox.visibility = if (verified) VISIBLE else GONE
            if (verified) {
                speedUnitText.text = limit.toString()
            }
            speedValueText.text = kmh.toString()
            speedValueText.setTextColor(if (over) Color.rgb(255, 82, 82) else Color.WHITE)
            speedCard.background = pillBg(
                fillColor = if (over) Color.argb(242, 127, 29, 29) else Color.argb(236, 17, 24, 39),
                strokeColor = if (over) Color.rgb(255, 82, 82) else Color.rgb(52, 211, 153),
                radiusPx = dpF(14f),
                strokePx = dp(2),
            )
        } else {
            speedCard.visibility = GONE
            idleQuotePill.visibility = VISIBLE
        }

        val jam = snapshot.highSpeedJamAlert
        if (jam != null) {
            jamDetailText.text = "${jam.distanceAheadMeters} m di hadapan | ${jam.currentSpeedKmh} km/j - Perlahankan"
            jamAlertCard.visibility = VISIBLE
        } else {
            jamAlertCard.visibility = GONE
        }

        val arrivalPrompt = snapshot.arrivalConfirmationPrompt
        if (snapshot.active && arrivalPrompt != null && jam == null) {
            arrivalCenterDestText.text = arrivalPrompt.destinationName
            arrivalCenterCard.visibility = VISIBLE
        } else {
            arrivalCenterCard.visibility = GONE
        }
    }

    fun refreshPrayerCountdown() {
        val model = currentPrayerModel
        if (model == null) {
            prayerCard.visibility = GONE
            return
        }
        prayerCard.visibility = VISIBLE
        prayerTitleText.text = model.titleLine

        val now = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE)
        val remSec = model.targetDateTime?.let {
            Duration.between(now, it).seconds.coerceAtLeast(0L)
        } ?: 0L
        val h = remSec / 3600L
        val m = (remSec % 3600L) / 60L
        val s = remSec % 60L
        val hms = String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        val badgePart = model.modeBadge?.let { " ($it)" }.orEmpty()
        prayerCountdownText.text = "$hms$badgePart"
        prayerCountdownText.setTextColor(
            when {
                remSec <= 900L -> Color.rgb(254, 202, 202)
                remSec <= 2100L -> Color.rgb(253, 230, 138)
                else -> Color.WHITE
            }
        )
        prayerMosqueText.text = model.mosqueLine
    }

    private fun maxWidth(tv: TextView) {
        tv.maxWidth = dp(200)
    }

    private fun pillBg(fillColor: Int, strokeColor: Int, radiusPx: Float, strokePx: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            setStroke(strokePx, strokeColor)
        }

    private fun dp(v: Int): Int = (v * densityScale).toInt().coerceAtLeast(1)
    private fun dpF(v: Float): Float = v * densityScale

    private class QiblaCompassHudView(
        context: Context,
        private val densityScale: Float,
    ) : LinearLayout(context) {
        private var locationPt: RoutePoint? = null
        private var smoothedHeading: Double? = null
        private var sensorManager: SensorManager? = null
        private var listenerRegistered = false

        private val dialView = DialCanvasView(context)
        private val labelView = TextView(context)

        private var sinAcc = 0.0
        private var cosAcc = 0.0
        private var initialized = false

        private val sensorListener = object : SensorEventListener {
            private val rotation = FloatArray(9)
            private val orientation = FloatArray(3)

            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                SensorManager.getOrientation(rotation, orientation)
                val magnetic = Math.toDegrees(orientation[0].toDouble())
                val decl = locationPt?.let {
                    GeomagneticField(
                        it.latitude.toFloat(),
                        it.longitude.toFloat(),
                        10f,
                        System.currentTimeMillis(),
                    ).declination.toDouble()
                } ?: 0.0
                val raw = ((magnetic + decl) % 360.0 + 360.0) % 360.0
                val rad = Math.toRadians(raw)
                if (!initialized) {
                    sinAcc = sin(rad)
                    cosAcc = cos(rad)
                    initialized = true
                } else {
                    sinAcc = sinAcc * 0.82 + sin(rad) * 0.18
                    cosAcc = cosAcc * 0.82 + cos(rad) * 0.18
                }
                smoothedHeading = ((Math.toDegrees(atan2(sinAcc, cosAcc)) % 360.0) + 360.0) % 360.0
                updateVisualState()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        init {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val dialPx = (44f * densityScale).toInt().coerceAtLeast(32)
            addView(dialView, LayoutParams(dialPx, dialPx))

            labelView.apply {
                text = "Kiblat ..."
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 9.5f * densityScale)
                typeface = Typeface.DEFAULT_BOLD
                setPadding((6 * densityScale).toInt(), (1 * densityScale).toInt(), (6 * densityScale).toInt(), (1 * densityScale).toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 8f * densityScale
                    setColor(Color.argb(210, 22, 32, 42))
                }
            }
            addView(
                labelView,
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = (2 * densityScale).toInt()
                },
            )
        }

        fun start() {
            if (listenerRegistered) return
            runCatching {
                val mgr = context.getSystemService(SensorManager::class.java) ?: return
                sensorManager = mgr
                val sensor = mgr.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
                listenerRegistered = mgr.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }

        fun stop() {
            if (!listenerRegistered) return
            runCatching { sensorManager?.unregisterListener(sensorListener) }
            listenerRegistered = false
        }

        fun setLocation(pt: RoutePoint?) {
            locationPt = pt
            updateVisualState()
        }

        private fun updateVisualState() {
            val pt = locationPt
            val qibla = pt?.let { QiblaBearing.from(it.latitude, it.longitude) }
            val hdg = smoothedHeading
            val rel = when {
                qibla != null && hdg != null -> {
                    val norm = ((qibla - hdg) % 360.0 + 360.0) % 360.0
                    if (norm > 180.0) norm - 360.0 else norm
                }
                qibla != null -> qibla
                else -> null
            }
            val aligned = rel != null && hdg != null && abs(rel) <= 6.0
            dialView.updateAngles(hdg?.toFloat() ?: 0f, rel?.toFloat(), aligned)
            labelView.text = if (qibla != null) "Kiblat ${qibla.toInt()}\u00B0" else "Kiblat ..."
            labelView.setTextColor(if (aligned) Color.rgb(0, 230, 118) else Color.WHITE)
        }

        private inner class DialCanvasView(context: Context) : View(context) {
            private var northDeg: Float = 0f
            private var relQiblaDeg: Float? = null
            private var aligned: Boolean = false

            private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 22, 32, 42)
                style = Paint.Style.FILL
            }
            private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
            }
            private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            private val shaftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(0, 230, 118)
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 213, 79)
                style = Paint.Style.FILL
            }
            private val arrowPath = Path()

            fun updateAngles(northHeading: Float, relativeQibla: Float?, isAligned: Boolean) {
                northDeg = northHeading
                relQiblaDeg = relativeQibla
                aligned = isAligned
                invalidate()
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                val cx = w / 2f
                val cy = h / 2f
                val r = (minOf(w, h) / 2f) - (2f * densityScale)
                if (r <= 4f) return

                canvas.drawCircle(cx, cy, r, bgPaint)
                ringPaint.color = if (aligned) Color.rgb(0, 230, 118) else Color.argb(200, 255, 255, 255)
                ringPaint.strokeWidth = (if (aligned) 2.2f else 1.3f) * densityScale
                canvas.drawCircle(cx, cy, r, ringPaint)

                canvas.save()
                canvas.rotate(-northDeg, cx, cy)
                for (deg in listOf(0f, 90f, 180f, 270f)) {
                    canvas.save()
                    canvas.rotate(deg, cx, cy)
                    tickPaint.color = if (deg == 0f) Color.rgb(255, 82, 82) else Color.argb(95, 255, 255, 255)
                    tickPaint.strokeWidth = (if (deg == 0f) 2.2f else 1.2f) * densityScale
                    canvas.drawLine(cx, cy - r + 3.5f * densityScale, cx, cy - r + 7f * densityScale, tickPaint)
                    canvas.restore()
                }
                canvas.restore()

                relQiblaDeg?.let { rel ->
                    canvas.save()
                    canvas.rotate(rel, cx, cy)
                    val tipY = cy - r + 6f * densityScale
                    val tailY = cy + r - 9f * densityScale
                    val halfW = 4.2f * densityScale
                    shaftPaint.strokeWidth = 2.4f * densityScale
                    canvas.drawLine(cx, tailY, cx, tipY + 5f * densityScale, shaftPaint)

                    arrowPath.reset()
                    arrowPath.moveTo(cx, tipY)
                    arrowPath.lineTo(cx - halfW, tipY + 8f * densityScale)
                    arrowPath.lineTo(cx + halfW, tipY + 8f * densityScale)
                    arrowPath.close()
                    headPaint.color = if (aligned) Color.rgb(255, 213, 79) else Color.rgb(0, 230, 118)
                    canvas.drawPath(arrowPath, headPaint)
                    canvas.restore()
                }

                canvas.drawCircle(cx, cy, 2.3f * densityScale, centerPaint)
            }
        }
    }
}
