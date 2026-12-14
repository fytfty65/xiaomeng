package com.omniroute.app.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withSave
import com.omniroute.app.ui.LaunchMotion.phase
import kotlin.math.sin
import kotlin.random.Random

/** A miniature, engraved night landscape below the compass. Everything is built once per launch. */
internal class LaunchSky(accent: Int) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val brass = 0xffffd59b.toInt()
    private val night = 0xff041023.toInt()
    private val haze = RadialGradient(0f, 0f, 1f, 0xff27517c.toInt(), 0x0027517c, Shader.TileMode.CLAMP)
    private val horizon = RadialGradient(0f, 0f, 1f, accent, accent and 0xffffff, Shader.TileMode.CLAMP)
    private val sunset = RadialGradient(0f, 0f, 1f, brass, brass and 0xffffff, Shader.TileMode.CLAMP)
    private val random = Random(71)
    private val stars = List(112) {
        Star(random.nextFloat(), random.nextFloat() * .9f, .24f + random.nextFloat() * .62f)
    }
    private data class Star(val x: Float, val y: Float, val r: Float)

    // Each ridge runs outside the viewport, leaving room for the parallax drift.
    private class Ridge(val ink: Int, val outline: Path) {
        val body = Path(outline).apply { lineTo(445f, 182f); lineTo(-45f, 182f); close() }
    }
    private val ridges = listOf(
        Ridge(ColorUtils.blendARGB(0xff17324c.toInt(), accent, .19f), Path().apply {
            moveTo(-45f, 50f)
            cubicTo(12f, 49f, 28f, 70f, 91f, 51f)
            cubicTo(116f, 42f, 122f, 64f, 149f, 64f)
            cubicTo(171f, 64f, 172f, 56f, 189f, 64f)
            cubicTo(225f, 84f, 246f, 52f, 274f, 54f)
            cubicTo(321f, 60f, 333f, 11f, 360f, 30f)
            quadTo(391f, 56f, 445f, 20f)
        }),
        Ridge(ColorUtils.blendARGB(0xff102238.toInt(), accent, .09f), Path().apply {
            moveTo(-45f, 27f)
            cubicTo(14f, 10f, 29f, 25f, 48f, 39f)
            cubicTo(69f, 56f, 77f, 46f, 107f, 63f)
            cubicTo(141f, 83f, 163f, 67f, 187f, 74f)
            cubicTo(225f, 87f, 257f, 58f, 288f, 66f)
            cubicTo(340f, 74f, 361f, 25f, 445f, 36f)
        }),
        Ridge(night, Path().apply {
            moveTo(-45f, 40f)
            cubicTo(38f, 35f, 49f, 86f, 139f, 85f)
            cubicTo(174f, 85f, 193f, 80f, 227f, 87f)
            cubicTo(260f, 93f, 272f, 81f, 307f, 80f)
            cubicTo(369f, 78f, 400f, 44f, 445f, 56f)
        }),
    )
    private val river = Path().apply {
        moveTo(212f, 85f)
        cubicTo(154f, 89f, 177f, 95f, 221f, 96f)
        cubicTo(318f, 100f, 264f, 113f, 162f, 117f)
        cubicTo(44f, 122f, 1f, 144f, 50f, 164f)
        cubicTo(31f, 143f, 85f, 126f, 170f, 121f)
        cubicTo(293f, 112f, 316f, 99f, 224f, 95f)
        cubicTo(182f, 94f, 155f, 90f, 212f, 85f)
        close()
    }
    // A second point of light retraces the path in the landscape as the cabin opens.
    private val course = PathMeasure(Path().apply {
        moveTo(46f, 164f)
        cubicTo(13f, 143f, 65f, 124f, 166f, 119f)
        cubicTo(278f, 113f, 305f, 100f, 222f, 95.5f)
        cubicTo(174f, 95f, 157f, 90f, 212f, 85f)
    }, false)
    private val point = FloatArray(2)
    private val reflection = Path()

    private fun paint(color: Int, alpha: Float) = ink.apply {
        shader = null
        style = Paint.Style.FILL
        this.color = color
        this.alpha = (255 * alpha).toInt().coerceIn(0, 255)
    }

    private fun Canvas.halo(shader: Shader, x: Float, y: Float, rx: Float, ry: Float, a: Float) {
        withSave {
            translate(x, y)
            scale(rx, ry)
            drawCircle(0f, 0f, 1f, paint(Color.WHITE, a).apply { this.shader = shader })
        }
    }

    fun draw(c: Canvas, w: Float, h: Float, time: Float, a: Float) {
        if (a <= 0) return
        val u = minOf(w / 400f, h / 650f)
        c.halo(haze, w * .5f, h * .415f, w * .84f, h * .54f, a * .64f)
        for ((i, star) in stars.withIndex()) {
            val r = star.r * u
            val x = star.x * w
            val y = star.y * h - r * time * .017f
            val blink = .53f + .34f * sin(time * .008f + i * 2.1f)
            val color = if (i % 3 == 0) brass else Color.WHITE
            c.drawCircle(x, y, r, paint(color, blink * a))
            if (i % 13 == 0) {
                c.halo(sunset, x, y, r * 7f, r * 7f, blink * a * .55f)
                c.drawCircle(x, y, r * 1.26f, paint(Color.WHITE, a))
            }
        }
        val lift = phase(time, 62, 522)
        c.withSave {
            translate(0f, h - 146f * u + (1f - lift) * u * 28f)
            scale(w / 400f, u)
            halo(horizon, 210f, 76f, 284f, 94f, .29f * a)
            for ((depth, ridge) in ridges.withIndex()) {
                withSave {
                    val dx = (1f - lift) * (if (depth == 1) -19f else 12f)
                    translate(dx, (1f - lift) * 8f * depth)
                    drawPath(ridge.body, paint(ridge.ink, a))
                    drawPath(ridge.outline, paint(brass, a * (.25f + depth * .08f)).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = .52f
                    })
                }
            }
            drawPath(river, paint(brass, a * .31f))
            val travel = phase(time, 150, 624)
            val distance = travel * course.length
            course.getPosTan(distance, point, null)
            reflection.rewind()
            course.getSegment((distance - 49f).coerceAtLeast(0f), distance, reflection, true)
            drawPath(reflection, paint(brass, a * .68f * (1f - travel)).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.35f
            })
            halo(sunset, 212f, 85f, 73f, 14f, a * (.19f + .19f * travel))
            halo(sunset, point[0], point[1], 11f, 8f, a * .86f)
            drawCircle(point[0], point[1], 1.1f, paint(Color.WHITE, a))
        }
    }
}
