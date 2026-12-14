package com.omniroute.app.core.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.omniroute.app.core.ui.SystemBarIcons
import com.omniroute.app.core.data.SettingsStore
import com.omniroute.app.core.ui.theme.JourneySeason
import com.omniroute.app.core.ui.theme.LocalJourneySeason

/** Only the two public place providers can navigate inside this non-exported viewer. */
private fun Uri.provider(): String? {
    if (scheme != "https" || userInfo != null || port !in listOf(-1, 443)) return null
    val domain = host?.lowercase() ?: return null
    return listOf("amap.com", "mafengwo.cn").firstOrNull {
        domain == it || domain.endsWith("." + it)
    }
}

class PlaceWebActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = intent.data ?: return finish()
        val provider = target.provider() ?: return finish()
        enableEdgeToEdge()
        val season = JourneySeason.fromKey(SettingsStore(applicationContext).journeySeason)
        setContent {
            CompositionLocalProvider(LocalJourneySeason provides season) {
                Viewer(target, provider)
            }
        }
    }

    @Composable
    private fun Viewer(target: Uri, provider: String) {
        SystemBarIcons(true)
        var web by remember { mutableStateOf<WebView?>(null) }
        var failed by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(true) }
        fun back() {
            val page = web
            if (page != null && page.canGoBack()) page.goBack() else finish()
        }
        BackHandler { back() }
        Column(Modifier.fillMaxSize().background(sea.mist).safeDrawingPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SeaCircle("back", "返回", action = ::back)
                Caption(if (provider == "amap.com") "高德地图" else "马蜂窝攻略", ink = SeaInk, size = 16)
                TextButton(onClick = {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, target))
                    } catch (_: RuntimeException) {
                        Toast.makeText(this@PlaceWebActivity, "暂无可用的浏览器", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("浏览器 ↗", color = SeaMuted) }
            }
            if (loading && !failed) LinearProgressIndicator(Modifier.fillMaxWidth(), color = SeaMuted)
            if (failed) {
                Column(
                    Modifier.fillMaxWidth().weight(1f).padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Caption("暂时打不开这个地点，请检查网络或用浏览器查看。")
                    Spacer(Modifier.height(16.dp))
                    SeaButton("重新加载", Modifier.width(150.dp)) {
                        failed = false
                        loading = true
                    }
                }
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        WebView(context).apply {
                            web = this
                            settings.apply {
                                allowFileAccess = false
                                allowContentAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                javaScriptCanOpenWindowsAutomatically = false
                                setGeolocationEnabled(false)
                                domStorageEnabled = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                // Interactive public maps require JS. No native bridge or session is injected.
                                javaScriptEnabled = true
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean =
                                    req.url.provider() != provider

                                override fun onPageFinished(view: WebView, url: String) {
                                    if (view === web) loading = false
                                }

                                override fun onReceivedError(view: WebView, req: WebResourceRequest, error: WebResourceError) {
                                    if (req.isForMainFrame && view === web) failed = true
                                }

                                override fun onReceivedHttpError(view: WebView, req: WebResourceRequest, response: WebResourceResponse) {
                                    if (req.isForMainFrame && view === web) failed = true
                                }

                                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                    if (view === web) failed = true
                                    return true
                                }
                            }
                            loadUrl(target.toString())
                        }
                    },
                    onRelease = { view ->
                        if (view === web) web = null
                        view.destroy()
                    },
                )
            }
        }
    }
}
