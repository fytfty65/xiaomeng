package com.omniroute.app.core.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.omniroute.app.R
import com.omniroute.app.core.planning.RouteNode
import com.omniroute.app.core.ui.theme.LocalAppPalette

internal data class PlaceLookup(
    val name: String?,
    val city: String?,
    val longitude: Double?,
    val latitude: Double?,
    val sourceUrl: String?,
) {
    private val located get() = longitude != null && latitude != null &&
        longitude in -180.0..180.0 && latitude in -90.0..90.0 && (longitude != 0.0 || latitude != 0.0)
    private val query get() = listOf(city, name).mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
        .distinct().joinToString(" ")

    private fun detailUri(domain: String): Uri? {
        val uri = sourceUrl?.let(Uri::parse) ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (uri.scheme !in setOf("https", "http") || (host != domain && !host.endsWith(".$domain"))) return null
        val parts = uri.pathSegments
        if (parts.size != 2) return null
        val isDetail = when (domain) {
            "amap.com" -> parts[0] == "place" && amapId.matches(parts[1])
            else -> parts[0] == "poi" && guideId.matches(parts[1])
        }
        return if (isDetail) uri.buildUpon().scheme("https").build() else null
    }

    fun openMap(context: Context): Boolean {
        val detail = detailUri("amap.com")
        if (detail != null) {
            if (located) {
                val native = Uri.parse("amapuri://poi/detail").buildUpon()
                    .appendQueryParameter("poiid", detail.lastPathSegment)
                    .appendQueryParameter("poiname", name)
                    .appendQueryParameter("lat", latitude.toString())
                    .appendQueryParameter("lon", longitude.toString()).build()
                if (open(context, native, "com.autonavi.minimap")) return true
            }
            if (openWeb(context, detail, "com.autonavi.minimap")) return true
        }
        val native = Uri.parse(if (located) "androidamap://viewMap" else "androidamap://poi").buildUpon()
            .appendQueryParameter("sourceApplication", "OmniRoute").appendQueryParameter("dev", "0")
        val web = Uri.parse(if (located) "https://uri.amap.com/marker" else "https://uri.amap.com/search").buildUpon()
        if (located) {
            native.appendQueryParameter("poiname", name).appendQueryParameter("lat", latitude.toString())
                .appendQueryParameter("lon", longitude.toString())
            web.appendQueryParameter("position", "$longitude,$latitude").appendQueryParameter("name", name)
        } else {
            native.appendQueryParameter("keywords", query)
            web.appendQueryParameter("keyword", name)
            if (!city.isNullOrBlank()) web.appendQueryParameter("city", city)
        }
        return open(context, native.build(), "com.autonavi.minimap") ||
            openWeb(context, web.appendQueryParameter("src", "OmniRoute").build(), "com.autonavi.minimap")
    }

    fun directions(context: Context): Boolean {
        if (!located) return openMap(context)
        val native = Uri.parse("androidamap://route").buildUpon()
            .appendQueryParameter("sourceApplication", "OmniRoute")
            .appendQueryParameter("dlat", latitude.toString())
            .appendQueryParameter("dlon", longitude.toString())
            .appendQueryParameter("dname", name)
            .appendQueryParameter("dev", "0")
            .appendQueryParameter("t", "4").build()
        if (open(context, native, "com.autonavi.minimap")) return true
        val web = Uri.parse("https://uri.amap.com/navigation").buildUpon()
            .appendQueryParameter("to", "$longitude,$latitude," + name.orEmpty().replace(',', '，'))
            .appendQueryParameter("mode", "walk")
            .appendQueryParameter("src", "OmniRoute")
            .appendQueryParameter("callnative", "0")
            .appendQueryParameter("coordinate", "gaode").build()
        return openWeb(context, web, "com.autonavi.minimap")
    }

    fun openGuide(context: Context): Boolean = openWeb(context,
        detailUri("mafengwo.cn") ?: Uri.parse("https://www.mafengwo.cn/search/q.php").buildUpon()
            .appendQueryParameter("q", "$query 旅游攻略").build(), "com.mfw.roadbook")

    private fun openWeb(context: Context, uri: Uri, app: String): Boolean {
        if (open(context, uri, app)) return true
        if (runCatching { android.webkit.WebView.getCurrentWebViewPackage() }.getOrNull() != null &&
            uri.userInfo == null && uri.port in listOf(-1, 443)) {
            val opened = runCatching {
                context.startActivity(Intent(context, PlaceWebActivity::class.java).setData(uri))
            }.isSuccess
            if (opened) return true
        }
        return open(context, uri)
    }

    private companion object {
        val amapId = Regex("B[A-Za-z0-9]{9}")
        val guideId = Regex("""[0-9]+\.html""")
    }

    private fun open(context: Context, uri: Uri, target: String? = null): Boolean {
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(target))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}

internal fun RouteNode.placeLookup(city: String?) = PlaceLookup(name, city,
    lng.takeIf { hasCoordinate() }, lat.takeIf { hasCoordinate() }, officialUrl)

@Composable
internal fun PlaceLinks(place: PlaceLookup, ink: Color = LocalAppPalette.current.ink) {
    if (place.name.isNullOrBlank()) return
    val context = LocalContext.current
    fun showFailure(opened: Boolean) {
        if (!opened) Toast.makeText(context, R.string.place_link_unavailable, Toast.LENGTH_SHORT).show()
    }
    Row {
        TextButton(onClick = { showFailure(place.openMap(context)) }) {
            Text(stringResource(R.string.place_amap), color = ink)
        }
        TextButton(onClick = { showFailure(place.openGuide(context)) }) {
            Text(stringResource(R.string.place_guide), color = ink)
        }
    }
}

internal fun RouteNode.navigate(context: Context, city: String?) {
    if (!placeLookup(city).directions(context)) {
        Toast.makeText(context, R.string.place_link_unavailable, Toast.LENGTH_SHORT).show()
    }
}
