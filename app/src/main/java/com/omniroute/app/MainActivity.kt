package com.omniroute.app

import android.Manifest
import com.omniroute.app.core.auth.TravelVault
import com.omniroute.app.feature.trip.OfflineLibrary
import com.omniroute.app.core.network.dto.TripPlanDto
import android.animation.ValueAnimator
import android.app.ActivityManager
import android.graphics.RectF
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import com.omniroute.app.core.ui.LocalLaunchOverlayVisible
import com.omniroute.app.ui.LocalLaunchTime
import com.omniroute.app.ui.LaunchMotion
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.omniroute.app.core.ui.theme.JourneySeason
import com.omniroute.app.core.ui.theme.OmniRouteTheme
import com.omniroute.app.ui.AppNavHost
import com.omniroute.app.ui.OmniRouteSplash
import com.omniroute.app.ui.SplashMarker

class MainActivity : ComponentActivity() {

    private val container by lazy { AppContainer(applicationContext) }

    private var pendingLaunchPermission = false

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("pendingLaunchPermission", pendingLaunchPermission)
    }

    private val localNetworkPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        val systemSplash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val cold = SplashMarker.claim()
        val animate = ValueAnimator.areAnimatorsEnabled()
        val reducedMotion = !animate || getSystemService(ActivityManager::class.java).isLowRamDevice
        pendingLaunchPermission = cold
        var handoff by mutableStateOf(false)
        var systemIcon by mutableStateOf<RectF?>(null)
        systemSplash.setOnExitAnimationListener { provider ->
            val icon = provider.iconView
            if (icon.width > 0 && icon.height > 0) {
                val xy = IntArray(2)
                icon.getLocationInWindow(xy)
                systemIcon = RectF(xy[0].toFloat(), xy[1].toFloat(),
                    (xy[0] + icon.width).toFloat(), (xy[1] + icon.height).toFloat())
            }
            handoff = true
            provider.remove()
        }
        if (!cold && (savedInstanceState == null || savedInstanceState.getBoolean("pendingLaunchPermission"))) requestLocalNetworkPermission()
        // Start the existing session check while Android is still displaying the system icon.
        var restoredSession by mutableStateOf<Boolean?>(null)
        var shelf by mutableStateOf<Pair<String, List<TripPlanDto>>?>(null)
        var checking by mutableStateOf(false)
        fun restore() {
            if (checking) return
            checking = true
            lifecycleScope.launch {
                val (online, copy) = withContext(Dispatchers.IO) {
                    val ok = container.authRepository.refreshSilent()
                    val owner = if (ok) null else container.authRepository.offlineOwner
                    val routes = owner?.let { TravelVault(applicationContext).trips(it) }.orEmpty()
                    ok to if (owner != null && routes.isNotEmpty()) owner to routes else null
                }
                shelf = copy
                restoredSession = online
                checking = false
            }
        }
        restore()
        enableEdgeToEdge()
        setContent {
            // 季节来自登录页的选择并持久化；未选过则按当前月份。
            var season by remember {
                mutableStateOf(JourneySeason.fromKey(container.settingsStore.journeySeason))
            }
            // 深浅色跟随系统；页面颜色统一由 AppPalette 语义色提供，不再固定浅色。
            OmniRouteTheme(
                season = season,
                dynamicColor = container.settingsStore.isDynamicColorEnabled(),
            ) {
                // 冷启动启动动画：遮罩覆盖在导航内容之上，App 在背后并行初始化。
                var showSplash by remember { mutableStateOf(cold) }
                val elapsed = remember { mutableFloatStateOf(if (cold) 0f else LaunchMotion.END) }
                Box {
                    CompositionLocalProvider(
                        LocalLaunchOverlayVisible provides showSplash,
                        LocalLaunchTime provides { if (reducedMotion) LaunchMotion.END else elapsed.floatValue },
                    ) {
                        val cache = shelf
                        if (cache != null) {
                            OfflineLibrary(cache.first, cache.second, checking, ::restore) {
                                shelf = null
                            }
                        } else AppNavHost(
                            container = container,
                            restoredSession = restoredSession,
                            season = season,
                            onSeasonChange = { picked ->
                                season = picked
                                container.settingsStore.journeySeason = picked.key
                            },
                        )
                    }
                    if (showSplash) {
                        OmniRouteSplash(
                            season = season, simple = reducedMotion, motionEnabled = animate,
                            handoff = handoff, iconBounds = systemIcon, elapsed = elapsed,
                            onFinished = {
                                elapsed.floatValue = LaunchMotion.END
                                pendingLaunchPermission = false
                                requestLocalNetworkPermission()
                                showSplash = false
                            },
                        )
                    }
                }
            }
        }
    }

    /** Android 16+ 默认拦截应用访问局域网（含模拟器 10.0.2.2），需显式申请才能连开发机 */
    private fun requestLocalNetworkPermission() {
        if (Build.VERSION.SDK_INT < 36) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_LOCAL_NETWORK,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            localNetworkPermission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
}
