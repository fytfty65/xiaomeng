package com.omniroute.app.ui

import android.content.Context
import android.view.ViewTreeObserver
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.omniroute.app.BuildConfig
import com.omniroute.app.R

/**
 * 冷启动启动动画（一镜入画精简实现）。
 *
 * - 首次安装或版本升级后：完整版 1200ms，徽章放大 → 旋转淡出 → 全屏渐隐露出首页。
 * - 日常冷启动：精简版 520ms，只保留徽章放大与淡出，不拖慢启动。
 *
 * 播放结束后通过 [onFinished] 通知调用方移除遮罩；同一进程内只播一次（由调用方保证）。
 */
@Composable
fun OmniRouteSplash(onFinished: () -> Unit) {
    val context = LocalContext.current
    // 在首帧一次性决定用完整版还是精简版，并把「本次是完整版」记下来，播完再落盘。
    val full = remember { SplashMarker.shouldPlayFull(context) }
    val durationMs = if (full) 1200 else 520

    val progress = remember { Animatable(0f) }

    // 系统启动窗口（Android 12+ SplashScreen）收起前窗口没有焦点，
    // 此时若开始计时，动画会在系统启动图后面偷偷播完。等窗口真正可见再启动。
    val view = LocalView.current
    var hasWindowFocus by remember { mutableStateOf(view.hasWindowFocus()) }
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { hasWindowFocus = it }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }

    LaunchedEffect(hasWindowFocus) {
        if (!hasWindowFocus) return@LaunchedEffect
        progress.animateTo(1f, tween(durationMillis = durationMs, easing = LinearEasing))
        if (full) SplashMarker.recordFullPlayed(context)
        onFinished()
    }

    val p = progress.value
    val maxScale = if (full) 0.25f else 0.16f
    val maxRotation = if (full) 15f else 8f

    val scale = 1f + maxScale * smooth(slice(p, 0f, 0.38f))
    val rotation = maxRotation * smooth(slice(p, 0.30f, 0.85f))
    val badgeAlpha = 1f - smooth(slice(p, 0.62f, 1f))
    val veilAlpha = 1f - smooth(slice(p, 0.80f, 1f))

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // 与图标底座同色的径向渐变暗幕，衔接系统启动画面，避免白屏闪一下。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(veilAlpha)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF1D2238), Color(0xFF161526), Color(0xFF0E1420)),
                    ),
                ),
        )
        Image(
            painter = painterResource(R.drawable.splash_medallion),
            contentDescription = null,
            modifier = Modifier
                .size(300.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    rotationZ = rotation
                    alpha = badgeAlpha
                },
        )
    }
}

/** 把全局进度 [p] 映射到 [start]..[end] 区间内的 0..1 子进度。 */
private fun slice(p: Float, start: Float, end: Float): Float =
    ((p - start) / (end - start)).coerceIn(0f, 1f)

/** smoothstep，避免线性插值的生硬感。 */
private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

/**
 * 冷启动动画的进程级与安装级状态：
 * - 进程级：同一个进程（一次冷启动）只播一次，切后台回来不重播；
 * - 安装级：记录已播过完整版的版本号，首次安装/版本升级才播完整版。
 */
internal object SplashMarker {

    private const val PREFS = "omniroute_splash"
    private const val KEY_FULL_VERSION = "full_played_version"

    /** 本次进程是否已经播过启动动画（切后台回来、旋转屏幕都不重播）。 */
    private var playedThisProcess = false

    fun shouldPlayThisProcess(): Boolean = !playedThisProcess

    fun markProcessPlayed() {
        playedThisProcess = true
    }

    fun shouldPlayFull(context: Context): Boolean =
        prefs(context).getString(KEY_FULL_VERSION, null) != BuildConfig.VERSION_NAME

    fun recordFullPlayed(context: Context) {
        prefs(context).edit().putString(KEY_FULL_VERSION, BuildConfig.VERSION_NAME).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
