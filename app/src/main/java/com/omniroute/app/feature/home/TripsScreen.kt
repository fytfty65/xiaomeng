package com.omniroute.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omniroute.app.R
import com.omniroute.app.core.ui.ContentMaxWidth
import com.omniroute.app.core.ui.theme.FolioDigits
import com.omniroute.app.core.ui.theme.FolioSerif
import com.omniroute.app.core.ui.theme.LocalJourneySeason
import com.omniroute.app.core.ui.theme.world
import com.omniroute.app.core.ui.wheelScroll
import com.omniroute.app.ui.DockContentPadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripsScreen(model: HomeViewModel, onOpenTrip: (String) -> Unit, onStartPlanning: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val season = LocalJourneySeason.current
    val style = season.world
    val scroll = rememberLazyListState()
    LifecycleResumeEffect(model) {
        model.loadTrips()
        onPauseOrDispose { }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(style.shadow.copy(alpha = .66f),
        Color.Transparent, style.shadow.copy(alpha = .45f)))).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        PullToRefreshBox(state.refreshing, model::refresh, Modifier.widthIn(max = ContentMaxWidth).fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize().wheelScroll(scroll), state = scroll,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 30.dp, bottom = DockContentPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Column(Modifier.padding(start = 4.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(season.tagRes), fontFamily = FolioDigits, fontSize = 11.sp,
                            letterSpacing = 1.5.sp, color = style.light)
                        Text(stringResource(R.string.home_my_trips), fontFamily = FolioSerif, fontSize = 32.sp, color = Color.White)
                        if (state.trips.isNotEmpty()) {
                            val cities = state.trips.mapNotNull { it.destCity?.trim()?.takeIf(String::isNotEmpty) }.distinct().size
                            Text(stringResource(R.string.trips_destination_count, state.trips.size, cities), color = style.light, fontSize = 13.sp)
                        }
                    }
                }
                val error = state.tripsError
                when {
                    error != null -> item { TripsErrorCard(error, model::loadTrips) }
                    state.loadingTrips && state.trips.isEmpty() -> item { TripsLoadingCard() }
                    state.trips.isEmpty() -> item { ModernEmptyTripsCard(onStartPlanning) }
                }
                items(state.trips, key = { it.id ?: it.hashCode() }) { trip ->
                    ModernTripCard(trip) { trip.id?.takeIf(String::isNotBlank)?.let(onOpenTrip) }
                }
            }
        }
    }
}
