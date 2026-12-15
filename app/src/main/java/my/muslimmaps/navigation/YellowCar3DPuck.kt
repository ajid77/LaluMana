package my.muslimmaps.navigation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.LruCache
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Enjin Mesh 3D Kereta Kuning Interaktif untuk LaluMana? (diadaptasi daripada seni bina sumber terbuka Vela GPLv3 Puck3D):
 * - Melukis poligon 3D sebenar (painter's order depth sorting + pencahayaan matahari dinamik + bayang lantai).
 * - Kereta berdiri timbul di atas jalan 3D mengikut sudut condong kamera (cameraTilt) dan sudut pusingan relatif kamera (relativeHeading).
 * - Interaktif: badan kereta sedikit menyenget (body roll) apabila membelok tajam, lampu brek menyala merah terang apabila membrek/perlahan,
 *   dan pancaran lampu hadapan kelihatan lembut di hadapan kereta.
 */
internal object YellowCar3DPuck {

    private class Face(
        val pts: FloatArray,
        val color: Int,
        val isTaillight: Boolean,
        val nx: Float,
        val ny: Float,
        val nz: Float,
    )

    private class MeshBuilder {
        val faces = ArrayList<Face>()

        fun face(pts: List<FloatArray>, color: Int, center: FloatArray, isTaillight: Boolean = false) {
            val a = pts[0]
            val b = pts[1]
            val c = pts[2]
            var nx = (b[1] - a[1]) * (c[2] - a[2]) - (b[2] - a[2]) * (c[1] - a[1])
            var ny = (b[2] - a[2]) * (c[0] - a[0]) - (b[0] - a[0]) * (c[2] - a[2])
            var nz = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            if (len < 1e-6f) return
            nx /= len
            ny /= len
            nz /= len
            val mx = pts.map { it[0] }.average().toFloat()
            val my = pts.map { it[1] }.average().toFloat()
            val mz = pts.map { it[2] }.average().toFloat()
            if ((mx - center[0]) * nx + (my - center[1]) * ny + (mz - center[2]) * nz < 0f) {
                nx = -nx
                ny = -ny
                nz = -nz
            }
            val flat = FloatArray(pts.size * 3)
            pts.forEachIndexed { idx, p ->
                flat[idx * 3] = p[0]
                flat[idx * 3 + 1] = p[1]
                flat[idx * 3 + 2] = p[2]
            }
            faces += Face(flat, color, isTaillight, nx, ny, nz)
        }

        fun loft(
            a: List<FloatArray>,
            b: List<FloatArray>,
            color: Int,
            topColor: Int = color,
            capBottom: Boolean = true,
            isTaillight: Boolean = false,
        ) {
            val all = a + b
            val center = floatArrayOf(
                all.map { it[0] }.average().toFloat(),
                all.map { it[1] }.average().toFloat(),
                all.map { it[2] }.average().toFloat(),
            )
            for (i in a.indices) {
                val j = (i + 1) % a.size
                face(listOf(a[i], a[j], b[j], b[i]), color, center, isTaillight)
            }
            face(b, topColor, center, isTaillight)
            if (capBottom) face(a, color, center, isTaillight)
        }

        fun box(
            x0: Float,
            x1: Float,
            y0: Float,
            y1: Float,
            z0: Float,
            z1: Float,
            color: Int,
            isTaillight: Boolean = false,
        ) {
            val r0 = listOf(
                floatArrayOf(x0, y0, z0),
                floatArrayOf(x1, y0, z0),
                floatArrayOf(x1, y1, z0),
                floatArrayOf(x0, y1, z0),
            )
            val r1 = listOf(
                floatArrayOf(x0, y0, z1),
                floatArrayOf(x1, y0, z1),
                floatArrayOf(x1, y1, z1),
                floatArrayOf(x0, y1, z1),
            )
            loft(r0, r1, color, isTaillight = isTaillight)
        }
    }

    private fun ring(xy: List<Pair<Float, Float>>, z: Float): List<FloatArray> =
        xy.map { floatArrayOf(it.first, it.second, z) }

    private val meshFaces: List<Face> by lazy {
        val bodyYellow = Color.parseColor("#FFD400")
        val roofGold = Color.parseColor("#FFE54C")
        val bumperDark = Color.parseColor("#263238")
        val glassDark = Color.parseColor("#1E293B")
        val tireBlack = Color.parseColor("#18181B")
        val rimSilver = Color.parseColor("#E2E8F0")
        val headlampGlow = Color.parseColor("#FFFDE7")
        val tailRed = Color.parseColor("#D50000")

        MeshBuilder().apply {
            for (y in listOf(0.56f, -0.58f)) {
                box(-0.52f, -0.38f, y - 0.20f, y + 0.20f, 0.0f, 0.33f, tireBlack)
                box(0.38f, 0.52f, y - 0.20f, y + 0.20f, 0.0f, 0.33f, tireBlack)
                box(-0.53f, -0.50f, y - 0.11f, y + 0.11f, 0.09f, 0.25f, rimSilver)
                box(0.50f, 0.53f, y - 0.11f, y + 0.11f, 0.09f, 0.25f, rimSilver)
            }

            val skirt = listOf(
                -0.46f to -0.98f, 0.46f to -0.98f,
                0.46f to 0.80f, 0.37f to 1.01f,
                -0.37f to 1.01f, -0.46f to 0.80f,
            )
            loft(ring(skirt, 0.10f), ring(skirt, 0.20f), bumperDark)

            val lowerOutline = listOf(
                -0.47f to -0.97f, 0.47f to -0.97f,
                0.47f to 0.78f, 0.36f to 1.00f,
                -0.36f to 1.00f, -0.47f to 0.78f,
            )
            val beltOutline = listOf(
                -0.44f to -0.94f, 0.44f to -0.94f,
                0.44f to 0.75f, 0.33f to 0.96f,
                -0.33f to 0.96f, -0.44f to 0.75f,
            )
            loft(ring(lowerOutline, 0.20f), ring(beltOutline, 0.46f), bodyYellow, topColor = roofGold)

            box(-0.56f, -0.43f, 0.20f, 0.30f, 0.42f, 0.51f, bodyYellow)
            box(0.43f, 0.56f, 0.20f, 0.30f, 0.42f, 0.51f, bodyYellow)

            val cabBottom = ring(
                listOf(-0.40f to -0.66f, 0.40f to -0.66f, 0.40f to 0.30f, -0.40f to 0.30f),
                0.46f,
            )
            val cabTop = ring(
                listOf(-0.32f to -0.48f, 0.32f to -0.48f, 0.32f to 0.10f, -0.32f to 0.10f),
                0.78f,
            )
            loft(cabBottom, cabTop, glassDark, topColor = roofGold, capBottom = false)

            box(-0.41f, -0.34f, -0.94f, -0.85f, 0.46f, 0.55f, bumperDark)
            box(0.34f, 0.41f, -0.94f, -0.85f, 0.46f, 0.55f, bumperDark)
            box(-0.44f, 0.44f, -0.97f, -0.83f, 0.54f, 0.59f, bodyYellow)

            box(-0.35f, -0.16f, 0.96f, 1.01f, 0.29f, 0.39f, headlampGlow)
            box(0.16f, 0.35f, 0.96f, 1.01f, 0.29f, 0.39f, headlampGlow)
            box(-0.42f, -0.18f, -1.00f, -0.95f, 0.30f, 0.40f, tailRed, isTaillight = true)
            box(0.18f, 0.42f, -1.00f, -0.95f, 0.30f, 0.40f, tailRed, isTaillight = true)
        }.faces
    }

    private val meshRadius: Float by lazy {
        meshFaces.maxOf { f ->
            var m = 0f
            var i = 0
            while (i < f.pts.size) {
                m = max(m, sqrt(f.pts[i] * f.pts[i] + f.pts[i + 1] * f.pts[i + 1] + f.pts[i + 2] * f.pts[i + 2]))
                i += 3
            }
            m
        }.coerceAtLeast(1f)
    }

    private val footprintRadius: Float by lazy {
        meshFaces.maxOf { f ->
            var m = 0f
            var i = 0
            while (i < f.pts.size) {
                m = max(m, sqrt(f.pts[i] * f.pts[i] + f.pts[i + 1] * f.pts[i + 1]))
                i += 3
            }
            m
        }.coerceAtLeast(0.8f)
    }

    private val bitmapCache = LruCache<Int, Bitmap>(96)

    fun quantizeAngleKey(sizePx: Int, relativeHeadingDeg: Float, tiltDeg: Float, rollDeg: Float, braking: Boolean): Int {
        val sBucket = (sizePx / 8).coerceIn(8, 36)
        val hStep = (((relativeHeadingDeg % 360f) + 360f) % 360f / 3f).roundToInt() % 120
        val tStep = (tiltDeg.coerceIn(0f, 75f) / 2f).roundToInt()
        val rStep = (rollDeg.coerceIn(-14f, 14f) / 2f).roundToInt() + 10
        val bFlag = if (braking) 1 else 0
        return ((((sBucket * 128 + hStep) * 64 + tStep) * 32 + rStep) * 2) + bFlag
    }

    @Synchronized
    fun getOrRenderCachedBitmap(
        sizePx: Int = 152,
        relativeHeadingDeg: Float = 0f,
        tiltDeg: Float = 58f,
        rollDeg: Float = 0f,
        braking: Boolean = false,
    ): Pair<Int, Bitmap> {
        val key = quantizeAngleKey(sizePx, relativeHeadingDeg, tiltDeg, rollDeg, braking)
        val cached = bitmapCache.get(key)
        if (cached != null && !cached.isRecycled) return key to cached
        val fresh = renderBitmap(
            sizePx = sizePx,
            relativeHeadingDeg = relativeHeadingDeg,
            tiltDeg = tiltDeg,
            rollDeg = rollDeg,
            braking = braking,
        )
        bitmapCache.put(key, fresh)
        return key to fresh
    }

    fun renderBitmap(
        sizePx: Int = 152,
        relativeHeadingDeg: Float = 0f,
        tiltDeg: Float = 58f,
        rollDeg: Float = 0f,
        braking: Boolean = false,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx * 0.56f
        val scale = sizePx * 0.45f / meshRadius

        val psi = Math.toRadians(relativeHeadingDeg.toDouble())
        val theta = Math.toRadians(tiltDeg.coerceIn(0f, 78f).toDouble())
        val phi = Math.toRadians(rollDeg.coerceIn(-14f, 14f).toDouble())

        val cp = cos(psi).toFloat()
        val sp = sin(psi).toFloat()
        val ct = cos(theta).toFloat()
        val st = sin(theta).toFloat()
        val cr = cos(phi).toFloat()
        val sr = sin(phi).toFloat()

        val shadowR = footprintRadius * scale * 1.08f
        if (shadowR > 2f) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    shadowR,
                    intArrayOf(Color.argb(120, 0, 0, 0), Color.argb(48, 0, 0, 0), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.68f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.save()
            canvas.scale(1f, ct.coerceAtLeast(0.26f), cx, cy)
            canvas.drawCircle(cx, cy + 4f, shadowR, shadowPaint)

            val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(52, 255, 245, 157)
            }
            canvas.save()
            canvas.rotate(relativeHeadingDeg, cx, cy)
            val beamPath = Path().apply {
                moveTo(cx - shadowR * 0.28f, cy - shadowR * 0.65f)
                lineTo(cx - shadowR * 0.58f, cy - shadowR * 1.38f)
                lineTo(cx + shadowR * 0.58f, cy - shadowR * 1.38f)
                lineTo(cx + shadowR * 0.28f, cy - shadowR * 0.65f)
                close()
            }
            canvas.drawPath(beamPath, beamPaint)
            canvas.restore()
            canvas.restore()
        }

        val faces = meshFaces
        val order = IntArray(faces.size)
        val depth = FloatArray(faces.size)
        val shades = FloatArray(faces.size)
        val lx = 0.36f
        val ly = 0.44f
        val lz = 0.82f
        val camY = -st
        val camZ = ct
        var visibleCount = 0

        for (k in faces.indices) {
            val f = faces[k]
            val nxRoll = f.nx * cr - f.nz * sr
            val nzRoll = f.nx * sr + f.nz * cr
            val nxr = nxRoll * cp + f.ny * sp
            val nyr = -nxRoll * sp + f.ny * cp

            val facing = nyr * camY + nzRoll * camZ
            if (facing <= 0.005f) continue

            var dSum = 0f
            var i = 0
            val vCount = f.pts.size / 3
            while (i < f.pts.size) {
                val px0 = f.pts[i]
                val py0 = f.pts[i + 1]
                val pz0 = f.pts[i + 2]
                val rx = px0 * cr - pz0 * sr
                val rz = px0 * sr + pz0 * cr
                val wy = -rx * sp + py0 * cp
                dSum += wy * camY + rz * camZ
                i += 3
            }
            depth[k] = dSum / vCount
            val lit = max(0f, nxr * lx + nyr * ly + nzRoll * lz)
            shades[k] = if (f.isTaillight && braking) 1.15f else (0.52f + 0.48f * lit)
            order[visibleCount++] = k
        }

        for (a in 1 until visibleCount) {
            val key = order[a]
            var b = a - 1
            while (b >= 0 && depth[order[b]] > depth[key]) {
                order[b + 1] = order[b]
                b--
            }
            order[b + 1] = key
        }

        val facePath = Path()
        val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = 1.1f
            strokeJoin = Paint.Join.ROUND
        }

        for (o in 0 until visibleCount) {
            val idx = order[o]
            val f = faces[idx]
            facePath.reset()
            var i = 0
            while (i < f.pts.size) {
                val px0 = f.pts[i]
                val py0 = f.pts[i + 1]
                val pz0 = f.pts[i + 2]
                val rx = px0 * cr - pz0 * sr
                val rz = px0 * sr + pz0 * cr
                val wx = rx * cp + py0 * sp
                val wy = -rx * sp + py0 * cp
                val sx = cx + wx * scale
                val sy = cy - (wy * ct + rz * st) * scale
                if (i == 0) facePath.moveTo(sx, sy) else facePath.lineTo(sx, sy)
                i += 3
            }
            facePath.close()
            val baseCol = if (f.isTaillight && braking) Color.parseColor("#FF1744") else f.color
            facePaint.color = shadeColor(baseCol, shades[idx])
            canvas.drawPath(facePath, facePaint)
        }

        if (braking && abs(relativeHeadingDeg) < 75f) {
            val brakeGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(95, 255, 23, 68)
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx - scale * 0.28f, cy + scale * 0.48f, scale * 0.22f, brakeGlow)
            canvas.drawCircle(cx + scale * 0.28f, cy + scale * 0.48f, scale * 0.22f, brakeGlow)
        }

        return bmp
    }

    private fun shadeColor(color: Int, factor: Float): Int {
        val r = ((color shr 16 and 0xff) * factor).toInt().coerceIn(0, 255)
        val g = ((color shr 8 and 0xff) * factor).toInt().coerceIn(0, 255)
        val b = ((color and 0xff) * factor).toInt().coerceIn(0, 255)
        return (color and 0xff000000.toInt()) or (r shl 16) or (g shl 8) or b
    }
}
