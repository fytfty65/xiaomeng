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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.omniroute.app.R
import com.omniroute.app.core.ui.theme.JourneySeason
import kotlin.math.*

internal object SplashMarker {
    private var claimed = false
    fun claim(): Boolean = (!claimed).also { claimed = true }
}

internal val LocalLaunchTime = staticCompositionLocalOf<() -> Float> { { 1100f } }

internal fun Modifier.launchIsland(start: Int): Modifier = composed {
    val elapsed = LocalLaunchTime.current
    graphicsLayer {
        val p = phase(elapsed(), start, start + 145)
        alpha = p
        translationY = 16.dp.toPx() * (1f - p)
    }
}

private fun phase(t: Float, start: Int, end: Int): Float {
    val x = ((t - start) / (end - start)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private enum class Edition(val caption: String, val tint: Int, val x: Float, val y: Float, val radius: Float) {
    Spring("SPRING  ·  觅花而行", 0xffffbdcd.toInt(), 118f, 127f, 77f),
    Summer("SUMMER  ·  逐浪而行", 0xff8ce8eb.toInt(), 107f, 274f, 67f),
    Autumn("AUTUMN  ·  拾叶而行", 0xffffb16b.toInt(), 277f, 294f, 60f),
    Winter("WINTER  ·  寻雪而行", 0xffcadaff.toInt(), 246f, 115f, 40f),
}

@Composable
internal fun OmniRouteSplash(season: JourneySeason, simple: Boolean, handoff: Boolean, iconBounds: RectF?,
                             elapsed: MutableFloatState, onFinished: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val art = remember { CompassArt(BitmapFactory.decodeResource(context.resources, R.drawable.splash_compass)) }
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
        compositingStrategy = if (!simple && elapsed.floatValue >= 695f)
            CompositingStrategy.Offscreen else CompositingStrategy.Auto
        if (simple) alpha = 1f - phase(elapsed.floatValue, 0, 220)
    }.pointerInput(Unit) { awaitPointerEventScope {
        while (true) awaitPointerEvent().changes.forEach { it.consume() }
    } }) {
        val entry = when (season) {
            JourneySeason.Spring -> Edition.Spring
            JourneySeason.Summer -> Edition.Summer
            JourneySeason.Autumn -> Edition.Autumn
            JourneySeason.Winter -> Edition.Winter
        }
        art.draw(drawContext.canvas.nativeCanvas, size.width, size.height, density.density,
            iconBounds, entry, if (simple) 0f else elapsed.floatValue)
    }
}

/** All paths use the 400-unit registration grid of the original compass artwork. */
private class CompassArt(private val master: Bitmap) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val plate = RectF(0f, 0f, 400f, 400f)
    private val dial = RectF(46f, 49f, 354f, 362f)
    private val bezel = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addOval(dial, Path.Direction.CW)
        addOval(RectF(56f, 59f, 344f, 352f), Path.Direction.CW)
    }
    private val star = Path().apply {
        moveTo(0f,-1f); quadTo(.12f,-.15f,.76f,0f); quadTo(.15f,.1f,0f,1f)
        quadTo(-.12f,.12f,-.76f,0f); quadTo(-.12f,-.14f,0f,-1f); close()
    }
    private val ribbon = PathMeasure(Path().apply {
        moveTo(147f,301f)
        cubicTo(133f,273f,177f,279f,190f,263f)
        cubicTo(209f,238f,259f,259f,270f,223f)
        cubicTo(276f,202f,316f,197f,284f,186f)
        cubicTo(243f,179f,317f,163f,308f,151f)
        cubicTo(301f,141f,259f,150f,280f,132f)
        cubicTo(293f,122f,321f,121f,328f,106f)
        quadTo(330f,100f,338f,94f)
    }, false)
    private val segment = Path()
    private val tip = FloatArray(2)
    private val eraser = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    private val featherMask = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    private val gradient = RadialGradient(0f, 0f, 1f, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
    private val halo = RadialGradient(0f, 0f, 1f,
        intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, 0x85ffedc7.toInt(), Color.TRANSPARENT),
        floatArrayOf(0f, .77f, .87f, 1f), Shader.TileMode.CLAMP)
    private val hole = RadialGradient(0f,0f,1f, intArrayOf(Color.WHITE,Color.WHITE,Color.TRANSPARENT),
        floatArrayOf(0f,.82f,1f),Shader.TileMode.CLAMP)
    private val display = Typeface.create("serif",Typeface.NORMAL)
    private val serif = Typeface.create("serif",Typeface.NORMAL)

    private fun paint(color: Int, opacity: Float = 1f) = ink.apply {
        shader = null; xfermode = null; colorFilter = null; style = Paint.Style.FILL
        this.color = color; alpha = (255 * opacity.coerceIn(0f,1f)).roundToInt()
    }

    private fun glow(c: Canvas,x: Float,y: Float,r: Float,color: Int,opacity: Float) {
        if (r <= 0f || opacity <= 0f) return
        c.save(); c.translate(x,y); c.scale(r,r)
        val p = paint(Color.WHITE,opacity)
        p.shader = gradient
        p.colorFilter = PorterDuffColorFilter(color,PorterDuff.Mode.SRC_IN)
        c.drawCircle(0f,0f,1f,p); c.restore()
    }

    fun draw(c: Canvas,w: Float,h: Float,dp: Float,bounds: RectF?,season: Edition,t: Float) {
        val wake = phase(t,80,440)
        val depart = phase(t,700,1000)
        val initialSide = 288f * dp * .62f
        val side = initialSide + (min(w * .83f,320f * dp) - initialSide) * wake
        val scale = side / 400f * (1f + .28f * depart)
        val cx = (bounds?.centerX() ?: w/2) * (1-wake) + w/2 * wake
        val cy = (bounds?.centerY() ?: h/2) * (1-wake) + (h*.46f) * wake
        val originX = cx + 25f * side/400f
        val originY = cy + 31f * side/400f
        c.drawColor(0xff061830.toInt())
        c.save()
        c.translate(originX,originY); c.scale(scale,scale); c.translate(-225f,-231f)
        // Fade the case independently, then rotate only the annulus of engraved ticks.
        val fade = 1f - depart
        c.drawBitmap(master,null,plate,paint(Color.WHITE,(1-wake)*fade))
        c.save()
        c.clipPath(dialClip)
        c.drawBitmap(master,null,plate,paint(Color.WHITE,fade))
        c.restore()
        c.save(); c.clipPath(bezel)
        c.rotate(-12f * sin(wake * PI).toFloat(),200f,205f)
        c.drawBitmap(master,null,plate,paint(Color.WHITE,fade)); c.restore()
        if (wake > 0f && fade > 0f) {
            val shine = paint(0xfffff0bf.toInt(), sin(wake * PI).toFloat() * fade)
            shine.style = Paint.Style.STROKE
            shine.strokeWidth = 1.4f
            c.drawArc(dial, 205f + 95f * wake, 25f, false, shine)
        }
        for (q in Edition.entries) {
            if (q != season) glow(c,q.x,q.y,q.radius*1.25f,0xff061830.toInt(),.90f*wake*fade)
        }
        if (wake > 0f && fade > 0f) {
            // Magnify the seasonal engraving inside a feathered mask; the rim stays registered.
            val r = season.radius
            c.save()
            c.clipPath(dialClip)
            c.translate(season.x, season.y)
            c.clipRect(-r, -r, r, r)
            c.saveLayer(-r, -r, r, r, null)
            c.save()
            val lift = 1f + .12f * wake
            c.scale(lift, lift)
            c.translate(-season.x, -season.y)
            c.drawBitmap(master, null, plate, paint(Color.WHITE, fade))
            c.restore()
            c.scale(r, r)
            val mask = paint(Color.WHITE)
            mask.shader = hole
            mask.xfermode = featherMask
            c.drawRect(-1f, -1f, 1f, 1f, mask)
            c.restore()
            c.restore()
        }
        glow(c,season.x,season.y,season.radius*1.45f,season.tint,.64f*wake*fade)
        val lamp = phase(t,300,500)*fade
        glow(c,225f,231f,28f,0xffffbd58.toInt(),lamp)
        glow(c,225f,231f,6f,Color.WHITE,lamp)
        val path = phase(t,310,680)
        if (path > 0 && fade > 0) {
            segment.reset(); ribbon.getSegment(0f,ribbon.length*path,segment,true)
            val p = paint(0xffffebab.toInt(),fade)
            p.style = Paint.Style.STROKE; p.strokeWidth = 3.2f; p.strokeCap = Paint.Cap.ROUND
            c.drawPath(segment,p); ribbon.getPosTan(ribbon.length*path,tip,null)
            glow(c,tip[0],tip[1],17f,0xffffcd7b.toInt(),fade)
            c.save(); c.translate(tip[0],tip[1]); c.scale(10f,10f); c.drawPath(star,paint(Color.WHITE,fade)); c.restore()
        }
        particles(c,season,t,fade)
        c.restore()
        val brand = phase(t,345,520)*(1-phase(t,685,845))
        val by = cy + side*.49f + 30f*dp + (1-brand)*6*dp
        if (brand > 0) {
            val p = paint(Color.WHITE,brand)
            p.typeface = display; p.textSize = 23f*dp; p.textAlign = Paint.Align.LEFT
            val word = "OMNIROUTE"; val spacing = 3.6f*dp
            var x = (w-p.measureText(word)-spacing*(word.length-1))/2
            for (i in word.indices) { c.drawText(word,i,i+1,x,by,p); x += p.measureText(word,i,i+1)+spacing }
            paint(season.tint,phase(t,405,570)*(1-phase(t,685,845)))
            p.typeface = serif; p.textSize = 13f*dp; p.textAlign = Paint.Align.CENTER
            c.drawText(season.caption,w/2,by+25f*dp,p)
        }
        val reveal = phase(t,695,1050)
        if (reveal > 0) {
            val r = hypot(max(originX,w-originX),max(originY,h-originY))*1.24f*reveal
            c.save(); c.translate(originX,originY); c.scale(r,r)
            val rim = paint(Color.WHITE, (1f - reveal) * .85f)
            rim.shader = halo
            c.drawCircle(0f, 0f, 1f, rim)
            val p = paint(Color.WHITE); p.shader = hole; p.xfermode = eraser
            c.drawCircle(0f,0f,1f,p); c.restore()
        }
    }

    private val dialClip = Path().apply { addOval(dial,Path.Direction.CW) }

    private fun particles(c: Canvas,q: Edition,t: Float,fade: Float) {
        val direction = if (q.x < 200) -1 else 1
        repeat(6) { i ->
            val p = phase(t,140+i*35,690+i*16)
            if (p > 0 && p < 1) {
                val x = q.x + direction*(18+i*6+70*p) + sin(p*5+i)*9
                val y = q.y - 52 + i*13 + (if(q == Edition.Summer) -58 else 32)*p
                val a = sin(PI*p).toFloat()*fade
                c.save(); c.translate(x,y); c.rotate(i*43+p*70)
                when(q) {
                    Edition.Spring -> c.drawOval(-3.7f,-1.8f,3.7f,1.8f,paint(q.tint,a))
                    Edition.Summer -> c.drawCircle(0f,0f,2.2f,paint(q.tint,a))
                    Edition.Autumn -> c.drawPath(leaf,paint(q.tint,a))
                    Edition.Winter -> { c.scale(3f,3f); c.drawPath(star,paint(q.tint,a)) }
                }
                c.restore()
            }
        }
    }
    private val leaf = Path().apply { moveTo(-4f,2f); quadTo(-3f,-4f,5f,-2f); quadTo(3f,3f,-4f,2f); close() }
}
