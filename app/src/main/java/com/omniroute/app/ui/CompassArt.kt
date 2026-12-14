package com.omniroute.app.ui

import android.graphics.*
import androidx.core.graphics.withSave
import com.omniroute.app.core.ui.theme.JourneySeason
import com.omniroute.app.ui.LaunchMotion.phase
import kotlin.math.*

private const val CX = 199f
private const val CY = 205.5f
private const val LAMP_X = 225.5f
private const val LAMP_Y = 231f
private val gold = 0xfff2c484.toInt()
private val ivory = 0xfffff6e1.toInt()
private val amber = 0xffffa438.toInt()

private enum class Edition(
    val caption: String, val tint: Int, val light: Int, val x: Float, val y: Float, val bearing: Float,
) {
    Spring("SPRING  ·  觅花而行", 0xffff729d.toInt(), 0xffffcada.toInt(), 109f, 129f, -139f),
    Summer("SUMMER  ·  逐浪而行", 0xff25d8ea.toInt(), 0xffa2f6f9.toInt(), 100f, 276f, 145f),
    Autumn("AUTUMN  ·  拾叶而行", 0xffff7b29.toInt(), 0xffffcf8b.toInt(), 285f, 290f, 45f),
    Winter("WINTER  ·  寻雪而行", 0xff7c9dff.toInt(), 0xffd1e1ff.toInt(), 245f, 116f, -62f),
}

/**
 * The launcher enamel is a single 900px original. Keep every layer in its 400-unit
 * coordinate system so the engraving, moving reflections and window stay registered.
 */
internal class CompassArt(
    private val master: Bitmap,
    private val titleFont: Typeface,
    season: JourneySeason,
    private val midnight: Int,
) {
    private val edition = when (season) {
        JourneySeason.Spring -> Edition.Spring
        JourneySeason.Summer -> Edition.Summer
        JourneySeason.Autumn -> Edition.Autumn
        JourneySeason.Winter -> Edition.Winter
    }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val sky = LaunchSky(edition.tint)
    private val plate = RectF(0f, 0f, 400f, 400f)
    private val face = Path().apply {
        addOval(41f, 45f, 357f, 366f, Path.Direction.CW)
        // The tip of the path projects beyond the north-east bezel.
        addOval(311f, 105f, 332f, 117f, Path.Direction.CW)
    }
    private val bezel = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addOval(41f, 45f, 357f, 366f, Path.Direction.CW)
        addOval(47f, 51f, 351f, 360f, Path.Direction.CW)
    }
    private val ticks = Path().apply {
        for (i in 0 until 120) {
            val a = i * PI / 60
            val dx = cos(a).toFloat()
            val dy = sin(a).toFloat()
            val inner = when { i % 30 == 0 -> 165f; i % 5 == 0 -> 168f; else -> 171.5f }
            moveTo(dx * inner, dy * inner)
            lineTo(dx * 174f, dy * 174f)
        }
    }
    private val index = Path().apply {
        moveTo(163f, 0f); lineTo(177f, -3.7f); lineTo(185f, 0f); lineTo(177f, 3.7f); close()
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

    // Follow the actual centreline, including the narrow switchback just above the cabin.
    private val route = PathMeasure(Path().apply {
        moveTo(140f, 302f)
        cubicTo(140f, 277f, 184f, 284f, 194f, 268f)
        cubicTo(211f, 237f, 257f, 263f, 271f, 220f)
        quadTo(275f, 210f, 295f, 207f)
        quadTo(270f, 207f, 297f, 196f)
        cubicTo(317f, 184f, 303f, 179f, 285f, 178f)
        cubicTo(245f, 177f, 311f, 159f, 310f, 151f)
        cubicTo(310f, 139f, 256f, 143f, 289f, 133f)
        cubicTo(317f, 124f, 304f, 114f, 330f, 108f)
        quadTo(344f, 101f, 351f, 88f)
    }, false)
    private val trail = Path()
    private val tip = FloatArray(2)
    private val glow = RadialGradient(0f, 0f, 1f,
        intArrayOf(-1, 0x88ffffff.toInt(), 0x22ffffff, 0x00ffffff),
        floatArrayOf(0f, .27f, .65f, 1f), Shader.TileMode.CLAMP)
    private val screen = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    private val erase = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    private val filters = intArrayOf(edition.tint, edition.light, midnight, gold, amber, ivory, Color.BLACK)
        .associateWith { PorterDuffColorFilter(it, PorterDuff.Mode.SRC_IN) }
    private val glint = SweepGradient(0f, 0f, intArrayOf(0x00fff5c2, 0x22ffe6a2, 0xfffffbe4.toInt(),
        0x00fff5c2, 0x00fff5c2), floatArrayOf(0f, .10f, .19f, .205f, 1f))
    private val portal = RadialGradient(0f, 0f, 1f, intArrayOf(-1, -1, 0x7fffffff, 0x00ffffff),
        floatArrayOf(0f, LaunchMotion.FEATHER_START, .865f, 1f), Shader.TileMode.CLAMP)
    private val portalLight = RadialGradient(0f, 0f, 1f,
        intArrayOf(0x00ffe2a1, 0x00ffe2a1, 0xfffff6d8.toInt(), 0x3affcc86, 0x00ffe2a1),
        floatArrayOf(0f, .72f, .84f, .94f, 1f), Shader.TileMode.CLAMP)
    private val wordFont = Typeface.create("serif", Typeface.NORMAL)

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
        strokeJoin = Paint.Join.ROUND
    }

    private fun light(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, color: Int, opacity: Float) {
        if (opacity <= 0f || rx <= 0f || ry <= 0f) return
        c.withSave {
            translate(x, y)
            scale(rx, ry)
            val p = paint(Color.WHITE, opacity)
            p.shader = glow
            p.colorFilter = filters.getValue(color)
            if (color != midnight && color != Color.BLACK) p.xfermode = screen
            drawCircle(0f, 0f, 1f, p)
        }
    }

    fun draw(c: Canvas, w: Float, h: Float, dp: Float, bounds: RectF?, t: Float) {
        if (t >= LaunchMotion.CLEAR) return
        c.drawColor(midnight)
        val initial = LaunchMotion.iconSide(dp)
        val startX = bounds?.centerX() ?: w * .5f
        val startY = bounds?.centerY() ?: h * .5f
        if (t <= 0f) {
            c.withSave {
                translate(startX - initial * .5f, startY - initial * .5f)
                scale(initial / 400, initial / 400)
                drawBitmap(master, null, plate, paint(Color.WHITE, 1f))
            }
            return
        }
        val settle = phase(t, 0, 353)
        val opening = LaunchMotion.opening(t)
        val presence = 1f - phase(t, 698, 947)
        val side = initial + (LaunchMotion.plateSide(w, h, dp) - initial) * settle
        val cx = startX + (w * .5f - startX) * settle
        val cy = startY + (h * .413f - startY) * settle
        val windowX = cx + (LAMP_X - 200f) * side / 400
        val windowY = cy + (LAMP_Y - 200f) * side / 400

        sky.draw(c, w, h, t, phase(t, 30, 396))
        if (presence > 0f) c.withSave {
            translate(windowX, windowY)
            val scale = side / 400 * (1f + 1.18f * opening)
            scale(scale, scale)
            translate(-LAMP_X, -LAMP_Y)
            val awake = phase(t, 60, 330) * presence
            val pulse = phase(t, 182, 463) * presence
            light(this, CX, 236f, 218f, 208f, Color.BLACK, .95f * awake)
            light(this, edition.x, edition.y, 202f, 204f, edition.tint, .66f * pulse)
            drawRings(this, t, awake)
            val shell = 1f - phase(t, 25, 215)
            if (shell > 0) drawBitmap(master, null, plate, paint(Color.WHITE, shell))
            withSave {
                clipPath(face)
                drawBitmap(master, null, plate, paint(Color.WHITE, presence))
                drawCircle(CX, CY, 155f, paint(midnight, .18f * awake))
                for (other in Edition.entries) if (other != edition)
                    light(this, other.x, other.y, 100f, 88f, midnight, .58f * pulse)
                light(this, edition.x, edition.y, 114f, 108f, edition.tint, .70f * pulse)
                light(this, edition.x, edition.y, 53f, 53f, edition.light, .76f * pulse)
            }
            // Rotate only the metal ring. Keep the landscape and the route anchored.
            withSave {
                clipPath(bezel)
                rotate(-16f * sin(PI * settle).toFloat(), CX, CY)
                drawBitmap(master, null, plate, paint(Color.WHITE, presence))
                translate(CX, CY)
                rotate(edition.bearing - 68f - 138f * (1f - phase(t, 52, 492)))
                drawCircle(0f, 0f, 163f, paint(ivory, awake).apply { shader = glint })
            }
            drawTrail(this, t, presence)
            drawWeather(this, edition, t, presence)
        }
        drawTitle(c, w, h, dp, cy + side * .467f, t)
        if (opening > 0f) {
            val radius = LaunchMotion.radius(w, h, windowX, windowY, opening)
            c.withSave {
                translate(windowX, windowY)
                scale(radius, radius)
                drawCircle(0f, 0f, 1f, paint(ivory, 1f - opening).apply { shader = portalLight })
                drawCircle(0f, 0f, 1f, paint(Color.WHITE, phase(t, 700, 753)).apply {
                    shader = portal
                    xfermode = erase
                })
            }
        }
    }

    private fun drawRings(c: Canvas, t: Float, a: Float) {
        if (a <= 0f) return
        val sweep = phase(t, 58, 475)
        val angle = edition.bearing - 138f * (1f - sweep) + 3f * sin(PI * sweep).toFloat()
        c.withSave {
            translate(CX, CY)
            drawCircle(0f, 0f, 165f, stroke(gold, a * .65f, .63f))
            drawCircle(0f, 0f, 178f, stroke(gold, a * .5f, .52f))
            withSave {
                rotate(18f * (1f - sweep))
                drawPath(ticks, stroke(ivory, a * .64f, .68f))
            }
            drawArc(-178f, -178f, 178f, 178f, angle - 42f, 42f, false, stroke(edition.light, a * .75f, 1f))
            rotate(angle)
            light(this, 163f, 0f, 73f, 89f, edition.tint, a * .80f)
            light(this, 173f, 0f, 24f, 33f, edition.light, a)
            drawPath(index, paint(ivory, a))
            drawPath(index, stroke(gold, a, .65f))
            drawCircle(176f, 0f, 1.55f, paint(midnight, a))
        }
    }

    private fun spark(c: Canvas, x: Float, y: Float, r: Float, a: Float) {
        light(c, x, y, r * 2.7f, r * 2.7f, gold, .64f * a)
        light(c, x, y, r * 3.2f, r * .25f, ivory, .68f * a)
        c.withSave {
            translate(x, y)
            scale(r, r)
            drawPath(star, paint(Color.WHITE, a))
            rotate(45f)
            scale(.44f, .44f)
            drawPath(star, paint(ivory, .80f * a))
        }
    }

    private fun drawTrail(c: Canvas, t: Float, a: Float) {
        val progress = phase(t, 132, 525)
        if (progress <= 0f) return
        val head = route.length * progress
        trail.rewind()
        route.getSegment(0f, head, trail, true)
        c.drawPath(trail, stroke(gold, a * .38f, 7.2f).apply { xfermode = screen })
        c.drawPath(trail, stroke(ivory, a * .86f, 2.7f))
        val tail = head - 105f * (1f - phase(t, 530, 698))
        trail.rewind()
        route.getSegment(max(0f, tail), head, trail, true)
        c.drawPath(trail, stroke(gold, a * .5f, 11f).apply { xfermode = screen })
        c.drawPath(trail, stroke(Color.WHITE, a, 3.4f))
        route.getPosTan(head, tip, null)
        val flare = 5.4f + 12.5f * sin(PI * phase(t, 454, 752)).toFloat()
        light(c, tip[0], tip[1], 23f, 25f, amber, a)
        spark(c, tip[0], tip[1], flare, a)

        val lamp = phase(t, 210, 391) * a
        val bloom = phase(t, 614, 788)
        val width = 48f + 166f * bloom
        light(c, LAMP_X, LAMP_Y, width, width * .94f, amber, lamp)
        light(c, LAMP_X, LAMP_Y, width * .61f, width * .50f, ivory, lamp)
        c.drawRoundRect(222.7f, 226f, 229.4f, 236f, 1f, 1f, paint(ivory, lamp))
        if (bloom > 0f) spark(c, LAMP_X, LAMP_Y, 49f * bloom, lamp)
    }

    private fun drawWeather(c: Canvas, season: Edition, time: Float, alpha: Float) {
        for (i in 0 until 17) {
            val p = phase(time, 100 + i * 16, 795 + i * 11)
            if (p <= 0f || p >= 1f) continue
            val wave = sin(i * 1.7f + p * 4f)
            val x = season.x + (if (season.x < CX) -1 else 1) * (8 + i % 4 * 9 + 66 * p) + wave * 14f
            val outward = if (season.y < CY) -1 else 1
            val drift = if (season == Edition.Summer) -64f else 62f
            val y = season.y + (i * 47 % 158) - 79f + outward * (if (season.y < CY) 109f else 57f) * p +
                drift * p * p
            val a = sin(PI * p).toFloat() * alpha
            val radius = 1.7f + i % 4
            c.withSave {
                if (i % 3 == 0) light(this, x, y, radius * 3f, radius * 3f, season.light, a * .66f)
                translate(x, y)
                rotate(i * 27 + 80 * p)
                scale(radius, radius)
                when (season) {
                    Edition.Spring, Edition.Autumn -> {
                        scale(1.2f, .7f + abs(wave) * .4f)
                        drawPath(if (season == Edition.Spring) petal else maple, paint(season.light, a))
                        if (season == Edition.Autumn) drawLine(-.6f, .24f, .62f, -.24f, stroke(gold, a, .12f))
                    }
                    Edition.Summer -> {
                        drawCircle(0f, 0f, 1f, stroke(season.light, a * .66f, .15f))
                        drawCircle(-.25f, -.28f, .28f, paint(ivory, a * .83f))
                    }
                    Edition.Winter -> drawPath(crystal, stroke(season.light, a, .20f))
                }
            }
        }
    }

    private fun drawTitle(c: Canvas, w: Float, h: Float, dp: Float, bottom: Float, t: Float) {
        val arrive = phase(t, 126, 360)
        val fade = 1f - phase(t, 707, 890)
        if (arrive <= 0f || fade <= 0f) return
        val unit = minOf(dp, h / 650f, w / 330f)
        val baseline = min(bottom + .073f * h, h - 95f * unit) + 8f * (1f - arrive) * unit
        val word = "OMNIROUTE"
        val p = paint(ivory, arrive * fade)
        p.typeface = wordFont
        p.textAlign = Paint.Align.CENTER
        p.textSize = 27f * unit
        p.letterSpacing = .19f + .10f * (1f - arrive)
        c.drawText(word, w * .5f, baseline, p)

        val subtitle = phase(t, 208, 426)
        val a = subtitle * fade
        val y = baseline + (29f + 5f * (1 - subtitle)) * unit
        paint(edition.light, a)
        p.typeface = titleFont
        p.textSize = 14f * unit
        p.letterSpacing = .09f
        c.drawText(edition.caption, w * .5f, y, p)
        val offset = p.measureText(edition.caption) * .5f + 12f * unit
        for (i in -1..1 step 2) {
            val x = w * .5f + offset * i
            val end = x + 24f * unit * i * subtitle
            val cy = y - 4.5f * unit
            c.drawLine(x, cy, end, cy, stroke(gold, .63f * a, .62f * unit))
            c.drawCircle(end, cy, 1.35f * unit, paint(gold, a))
        }
    }
}
