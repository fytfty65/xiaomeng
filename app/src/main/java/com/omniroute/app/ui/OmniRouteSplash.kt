package com.omniroute.app.ui

import android.graphics.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withSave
import com.omniroute.app.R
import com.omniroute.app.core.ui.theme.JourneySeason
import com.omniroute.app.core.ui.theme.portalArt
import kotlin.math.*

internal object SplashMarker {
    private var claimed = false
    fun claim(): Boolean = (!claimed).also { claimed = true }
}

internal val LocalLaunchTime = staticCompositionLocalOf<() -> Float> { { 1100f } }

internal fun Modifier.launchIsland(start: Int): Modifier = composed {
    val elapsed = LocalLaunchTime.current
    graphicsLayer {
        val progress = phase(elapsed(), start, start + 145)
        alpha = progress
        translationY = 16.dp.toPx() * (1f - progress)
    }
}

private fun phase(time: Float, start: Int, end: Int): Float {
    val x = ((time - start) / (end - start)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private enum class Edition(val chapter: String, val title: String, val tint: Int,
                           val x: Float, val y: Float, val bearing: Float) {
    Spring("01   /   SPRING", "觅花而行", 0xffffbfcf.toInt(), 116f, 129f, -137f),
    Summer("02   /   SUMMER", "逐浪而行", 0xff88e4da.toInt(), 106f, 273f, 141f),
    Autumn("03   /   AUTUMN", "拾叶而行", 0xffffbc75.toInt(), 281f, 289f, 46f),
    Winter("04   /   WINTER", "寻雪而行", 0xffbfcfff.toInt(), 246f, 115f, -62f),
}

@Composable
internal fun OmniRouteSplash(season: JourneySeason, simple: Boolean, handoff: Boolean, iconBounds: RectF?,
                             elapsed: MutableFloatState, onFinished: () -> Unit) {
    val resources = LocalContext.current.resources
    val openingSeason = remember { season }
    val edition = remember {
        when (openingSeason) {
            JourneySeason.Spring -> Edition.Spring
            JourneySeason.Summer -> Edition.Summer
            JourneySeason.Autumn -> Edition.Autumn
            JourneySeason.Winter -> Edition.Winter
        }
    }
    val art = remember(resources, simple) {
        val landscape = if (simple) null else BitmapFactory.decodeResource(resources, openingSeason.portalArt.landscape,
            BitmapFactory.Options().apply { inSampleSize = 2 })
        CompassArt(BitmapFactory.decodeResource(resources, R.drawable.splash_compass), landscape,
            if (simple) Typeface.SERIF else resources.getFont(R.font.folio_serif))
    }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(handoff) {
        if (!handoff) return@LaunchedEffect
        val start = withFrameNanos { it }
        val duration = if (simple) 220f else 1100f
        do {
            val time = withFrameNanos { (it - start) / 1_000_000f }
            elapsed.floatValue = min(time, duration)
        } while (time < duration)
        finish()
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer {
        compositingStrategy = if (!simple)
            CompositingStrategy.Offscreen else CompositingStrategy.Auto
        if (simple) alpha = 1f - phase(elapsed.floatValue, 0, 220)
    }.pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
    }) {
        art.draw(drawContext.canvas.nativeCanvas, size.width, size.height, density, iconBounds, edition,
            if (simple) 0f else elapsed.floatValue)
    }
}

private const val REVEAL_START = 705
private val midnight = 0xff061830.toInt()
private val brass = 0xffe3c490.toInt()
private val ivory = 0xfffff3da.toInt()

/** The master engraving is registered on a 400-unit square, with the window at (225,231). */
private class CompassArt(private val master: Bitmap, private val landscape: Bitmap?, private val titleFont: Typeface) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val plate = RectF(0f, 0f, 400f, 400f)
    private val dial = RectF(46f, 49f, 354f, 362f)
    private val face = Path().apply { addOval(dial, Path.Direction.CW) }
    private val rim = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addOval(dial, Path.Direction.CW)
        addOval(RectF(54f, 57f, 346f, 354f), Path.Direction.CW)
    }
    private val ticks = Path().apply {
        for (i in 0 until 96) {
            val a = 2 * PI * i / 96
            val dx = cos(a).toFloat()
            val dy = sin(a).toFloat()
            val inner = when { i % 24 == 0 -> 166f; i % 4 == 0 -> 171f; else -> 174f }
            moveTo(dx * inner, dy * inner)
            lineTo(dx * 176f, dy * 176f)
        }
    }
    private val index = Path().apply {
        moveTo(164f, 0f); lineTo(177f, -3.4f); lineTo(182f, 0f); lineTo(177f, 3.4f); close()
    }
    private val star = Path().apply {
        moveTo(0f,-1f); quadTo(.10f,-.12f,.70f,0f); quadTo(.10f,.12f,0f,1f)
        quadTo(-.10f,.12f,-.70f,0f); quadTo(-.10f,-.12f,0f,-1f); close()
    }
    private val petal = Path().apply {
        moveTo(-1f, .25f)
        cubicTo(-.80f, -.72f, .36f, -1.08f, .70f, -.52f)
        lineTo(.54f, -.22f)
        quadTo(1.39f, -.26f, .82f, .19f)
        quadTo(.12f, .99f, -1f, .25f)
        close()
    }
    private val maple = Path().apply {
        moveTo(-.14f, .92f); lineTo(-.22f, .38f); lineTo(-.92f, .10f)
        lineTo(-.60f, -.04f); lineTo(-.76f, -.58f); lineTo(-.29f, -.35f)
        lineTo(0f, -1f); lineTo(.29f, -.35f); lineTo(.78f, -.61f)
        lineTo(.60f, -.04f); lineTo(.95f, .10f); lineTo(.10f, .48f); close()
    }
    private val crystal = Path().apply {
        for (arm in 0 until 6) {
            val a = arm * PI / 3
            val x = cos(a).toFloat(); val y = sin(a).toFloat()
            moveTo(0f, 0f); lineTo(x, y)
            moveTo(.58f*x, .58f*y); lineTo(.76f*x-.17f*y, .76f*y+.17f*x)
            moveTo(.58f*x, .58f*y); lineTo(.76f*x+.17f*y, .76f*y-.17f*x)
        }
    }
    private val route = PathMeasure(Path().apply {
        moveTo(147f,301f)
        cubicTo(133f,273f,177f,279f,190f,263f)
        cubicTo(209f,238f,259f,259f,270f,223f)
        cubicTo(276f,202f,316f,197f,284f,186f)
        cubicTo(243f,179f,317f,163f,308f,151f)
        cubicTo(301f,141f,259f,150f,280f,132f)
        cubicTo(293f,122f,321f,121f,328f,106f)
        quadTo(331f,98f,342f,92f)
    }, false)
    private val trail = Path()
    private val tip = FloatArray(2)
    private val glow = RadialGradient(0f, 0f, 1f, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
    private val filters = (Edition.entries.map { it.tint } + listOf(midnight, brass, ivory, Color.BLACK))
        .associateWith { PorterDuffColorFilter(it, PorterDuff.Mode.SRC_IN) }
    private val portal = RadialGradient(0f, 0f, 1f, intArrayOf(-1, -1, Color.TRANSPARENT),
        floatArrayOf(0f, .76f, 1f), Shader.TileMode.CLAMP)
    private val portalLight = RadialGradient(0f, 0f, 1f,
        intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, 0xaaffe2a1.toInt(), Color.TRANSPARENT),
        floatArrayOf(0f, .72f, .87f, 1f), Shader.TileMode.CLAMP)
    private val erase = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    private val wash = LinearGradient(0f, 0f, 0f, 1f, intArrayOf(0x9903182d.toInt(), 0x10061727,
        0x30051725, 0xc0041122.toInt(), 0xe6041020.toInt()), floatArrayOf(0f, .32f, .53f, .79f, 1f), Shader.TileMode.CLAMP)
    private val skyRect = RectF()
    private val serif = Typeface.create("serif", Typeface.NORMAL)
    private val mono = Typeface.create("monospace", Typeface.NORMAL)

    private fun paint(color: Int, opacity: Float) = ink.apply {
        shader = null
        colorFilter = null
        xfermode = null
        style = Paint.Style.FILL
        this.color = color
        alpha = (opacity.coerceIn(0f, 1f) * 255).roundToInt()
    }

    private fun stroke(color: Int, opacity: Float, width: Float) = paint(color, opacity).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
    }

    private fun light(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, color: Int, opacity: Float) {
        if (opacity <= 0 || rx <= 0 || ry <= 0) return
        c.withSave {
            translate(x, y)
            scale(rx, ry)
            val p = paint(Color.WHITE, opacity)
            p.shader = glow
            p.colorFilter = filters.getValue(color)
            drawCircle(0f, 0f, 1f, p)
        }
    }

    fun draw(c: Canvas, w: Float, h: Float, dp: Float, bounds: RectF?, season: Edition, t: Float) {
        c.drawColor(midnight)
        val startSide = 288f * dp * .62f
        val startX = bounds?.centerX() ?: w * .5f
        val startY = bounds?.centerY() ?: h * .5f
        if (t <= 0f) {
            c.withSave {
                translate(startX - startSide / 2, startY - startSide / 2)
                scale(startSide / 400, startSide / 400)
                drawBitmap(master, null, plate, paint(Color.WHITE, 1f))
            }
            return
        }
        val settle = phase(t, 0, 360)
        val release = phase(t, REVEAL_START, 1030)
        val presence = 1f - release
        val side = startSide + (minOf(w * 1.04f, h * .60f, dp * 398f) - startSide) * settle
        val cx = startX + (w * .5f - startX) * settle
        val cy = startY + (h * .43f - startY) * settle
        val windowX = cx + 25 * side / 400
        val windowY = cy + 31 * side / 400

        drawLandscape(c, w, h, phase(t, 35, 470), release)
        c.withSave {
            translate(windowX, windowY)
            val zoom = side / 400 * (1f + .72f * release)
            scale(zoom, zoom)
            translate(-225f, -231f)
            val a = phase(t, 62, 380) * presence
            light(this, 200f, 222f, 226f, 198f, Color.BLACK, .82f * a)
            light(this, season.x, season.y, 169f, 155f, season.tint, .30f * a)
            drawBezel(this, season, t, a)
            val shell = 1f - phase(t, 45, 245)
            if (shell > 0) drawBitmap(master, null, plate, paint(Color.WHITE, shell * presence))
            withSave {
                clipPath(face)
                drawBitmap(master, null, plate, paint(Color.WHITE, presence))
            }
            withSave {
                clipPath(rim)
                rotate(-18f * sin(PI * settle).toFloat(), 200f, 205f)
                drawBitmap(master, null, plate, paint(Color.WHITE, presence))
            }
            for (other in Edition.entries) if (other != season)
                light(this, other.x, other.y, 81f, 76f, midnight, .76f * a)
            light(this, season.x, season.y, 78f, 78f, season.tint, .57f * a)
            drawTrail(this, season, t, presence)
            drawWeather(this, season, t, presence)
        }
        drawTitle(c, w, h, dp, cy + side * .485f, season, t)
        if (t > REVEAL_START) {
            val r = hypot(max(windowX, w-windowX), max(windowY, h-windowY)) * 1.34f * phase(t, REVEAL_START, 1040)
            c.withSave {
                translate(windowX, windowY)
                scale(r, r)
                val p = paint(Color.WHITE, presence)
                p.shader = portalLight
                drawCircle(0f, 0f, 1f, p)
                paint(Color.WHITE, 1f).apply { shader = portal; xfermode = erase }
                drawCircle(0f, 0f, 1f, ink)
            }
        }
    }

    private fun drawLandscape(c: Canvas, w: Float, h: Float, arrived: Float, release: Float) {
        val picture = landscape ?: return
        val scale = max(w / picture.width, h / picture.height) * (1.12f - .07f * arrived + .08f * release)
        val width = picture.width * scale
        val height = picture.height * scale
        val left = (w - width) * (.34f + .16f * arrived)
        val top = (h - height) * .47f
        skyRect.set(left, top, left + width, top + height)
        c.drawBitmap(picture, null, skyRect, paint(Color.WHITE, .79f * arrived))
        c.withSave {
            scale(w, h)
            val p = paint(Color.WHITE, arrived)
            p.shader = wash
            drawRect(0f, 0f, 1f, 1f, p)
        }
    }

    private fun drawBezel(c: Canvas, season: Edition, t: Float, opacity: Float) {
        if (opacity <= 0f) return
        c.withSave {
            translate(200f, 205f)
            val sweep = phase(t, 70, 455)
            val angle = season.bearing - 91f * (1f - sweep) + 3f * sin(PI * sweep).toFloat()
            drawCircle(0f, 0f, 162f, stroke(brass, opacity * .44f, .68f))
            drawCircle(0f, 0f, 179f, stroke(ivory, opacity * .29f, .5f))
            drawPath(ticks, stroke(ivory, opacity * .73f, .75f))
            drawArc(-162f, -162f, 162f, 162f, angle - 50f, 50f, false, stroke(brass, opacity * .85f, 1.35f))
            rotate(angle)
            light(this, 175f, 0f, 15f, 15f, season.tint, opacity)
            drawPath(index, paint(ivory, opacity))
        }
    }

    private fun drawTrail(c: Canvas, season: Edition, t: Float, alpha: Float) {
        val progress = phase(t, 205, 614)
        val lamp = phase(t, 230, 408) * alpha
        light(c, 225f, 231f, 25f, 19f, brass, lamp)
        c.drawRoundRect(222f, 227f, 229f, 235f, 1f, 1f, paint(ivory, .86f * lamp))
        if (progress <= 0f || alpha == 0f) return
        val head = route.length * progress
        trail.reset()
        route.getSegment(max(0f, head - 80f), head, trail, true)
        c.drawPath(trail, stroke(brass, alpha * .36f, 5.8f))
        c.drawPath(trail, stroke(ivory, alpha, 2f))
        route.getPosTan(head, tip, null)
        val flare = 4f + 10f * sin(PI * phase(t, 530, 790)).toFloat()
        light(c, tip[0], tip[1], 2.4f * flare, 2.4f * flare, season.tint, .82f * alpha)
        c.withSave {
            translate(tip[0], tip[1])
            scale(flare, flare)
            drawPath(star, paint(ivory, alpha))
        }
    }

    private fun drawWeather(c: Canvas, season: Edition, time: Float, alpha: Float) {
        for (i in 0 until 11) {
            val p = phase(time, 75 + i * 20, 603 + i * 19)
            if (p <= 0f || p >= 1f) continue
            val wave = sin(i * 1.7f + p * 4f)
            val x = season.x + (if (season.x < 200) -1 else 1) * (12 + i * 4 + 72 * p) + wave * 6f
            val y = season.y - 68f + i * 10 + (if (season == Edition.Summer) -45 else 36) * p
            val a = sin(PI * p).toFloat() * alpha
            val radius = 1.4f + i % 4
            c.withSave {
                translate(x, y)
                rotate(i * 27 + 80 * p)
                scale(radius, radius)
                when (season) {
                    Edition.Spring, Edition.Autumn -> {
                        scale(1.2f, .7f + abs(wave) * .4f)
                        drawPath(if (season == Edition.Spring) petal else maple, paint(season.tint, a))
                        if (season == Edition.Autumn) drawLine(-.6f, .24f, .62f, -.24f, stroke(brass, a, .12f))
                    }
                    Edition.Summer -> {
                        drawCircle(0f, 0f, 1f, stroke(season.tint, a * .66f, .15f))
                        drawCircle(-.25f, -.28f, .28f, paint(ivory, a * .83f))
                    }
                    Edition.Winter -> drawPath(crystal, stroke(season.tint, a, .20f))
                }
            }
        }
    }

    private fun drawTitle(c: Canvas, w: Float, h: Float, dp: Float, ringBottom: Float, season: Edition, t: Float) {
        val a = phase(t, 170, 390) * (1 - phase(t, 710, 910))
        if (a <= 0) return
        val unit = min(dp, h / 560f)
        val baseline = min(ringBottom + 30f * unit, h - 65f * unit)
        val p = paint(brass, a)
        p.textAlign = Paint.Align.CENTER
        p.typeface = mono
        p.textSize = 10.5f * unit
        val span = p.measureText(season.chapter) / 2 + 11 * unit
        c.drawText(season.chapter, w / 2, baseline, p)
        val line = stroke(brass, .75f * a, .7f * unit)
        c.drawLine(w / 2 - span - 22 * unit * a, baseline - 3 * unit, w / 2 - span, baseline - 3 * unit, line)
        c.drawLine(w / 2 + span, baseline - 3 * unit, w / 2 + span + 22 * unit * a, baseline - 3 * unit, line)
        val title = phase(t, 225, 438) * (1 - phase(t, 700, 858))
        paint(ivory, title).apply { typeface = titleFont; textAlign = Paint.Align.CENTER; textSize = 32f * unit }
        c.drawText(season.title, w / 2, baseline + (41f + 4f * (1 - title)) * unit, ink)
        paint(ivory, title * .84f).apply { typeface = serif; textAlign = Paint.Align.LEFT; textSize = 11f * unit }
        val word = "OMNIROUTE"
        val gap = 2.8f * unit
        var x = (w - ink.measureText(word) - gap * (word.length - 1)) / 2
        for (i in word.indices) {
            c.drawText(word, i, i + 1, x, baseline + 63f * unit, ink)
            x += ink.measureText(word, i, i + 1) + gap
        }
    }
}
