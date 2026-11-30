package com.omniroute.app.core.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

internal val LocalLaunchOverlayVisible = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
internal fun SystemBarIcons(darkIcons: Boolean, darkNavigationIcons: Boolean = darkIcons) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = (view.context as? Activity)?.window ?: return

    // Animated navigation keeps both screens composed for a moment.
    val launchVisible = LocalLaunchOverlayVisible.current
    LifecycleResumeEffect(window, darkIcons && !launchVisible, darkNavigationIcons && !launchVisible) {
        val controller = WindowCompat.getInsetsController(window, view)
        val previousStatus = controller.isAppearanceLightStatusBars
        val previousNavigation = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = darkIcons && !launchVisible
        controller.isAppearanceLightNavigationBars = darkNavigationIcons && !launchVisible
        onPauseOrDispose {
            controller.isAppearanceLightStatusBars = previousStatus
            controller.isAppearanceLightNavigationBars = previousNavigation
        }
    }
}
