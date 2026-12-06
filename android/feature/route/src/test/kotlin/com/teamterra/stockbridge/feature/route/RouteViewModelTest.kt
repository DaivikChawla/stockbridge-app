package com.teamterra.stockbridge.feature.route

import app.cash.turbine.test
import com.teamterra.stockbridge.core.network.realtime.StreamState
import com.teamterra.stockbridge.feature.route.data.RouteAccess
import com.teamterra.stockbridge.feature.route.data.RouteLoad
import com.teamterra.stockbridge.feature.route.data.RouteState
import com.teamterra.stockbridge.feature.route.ui.RouteUi
import com.teamterra.stockbridge.feature.route.ui.RouteViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The route view model's state: the day, the picked visit (list and map in step) and the connection. */
class RouteViewModelTest {
    private val ready = RouteState(access = RouteAccess.Ok, routeId = "route-1", load = RouteLoad.Ready, plan = Plans.plan())

    @Test
    fun focusIsThePickedVisitElseTheNextStop() {
        assertEquals("sharma:pick_up", RouteUi(ready).focusKey)
        assertEquals("sethi:drop", RouteUi(ready, selectedKey = "sethi:drop").focusKey)
        // A picked visit that a re-plan took off the route falls back to the next stop.
        assertEquals("sharma:pick_up", RouteUi(ready, selectedKey = "gone:drop").focusKey)
        assertNull(RouteUi(RouteState(access = RouteAccess.Ok, load = RouteLoad.Ready)).focusKey)
    }

    @Test
    fun uiFollowsTheDayTheSelectionAndTheStream() = runTest {
        val route = MutableStateFlow(RouteState(access = RouteAccess.Ok, load = RouteLoad.Loading))
        val selected = MutableStateFlow<String?>(null)
        val stream = MutableStateFlow<StreamState>(StreamState.Connecting(0))
        val online = MutableStateFlow(true)
        RouteViewModel.combineUi(route, selected, stream, online, MutableStateFlow(false)).test {
            assertEquals(RouteLoad.Loading, awaitItem().route.load)
            route.value = ready
            assertEquals("sharma:pick_up", awaitItem().focusKey)
            selected.value = "bansal:drop" // a pin tapped on the map
            assertEquals("bansal:drop", awaitItem().focusKey)
            stream.value = StreamState.Live(12)
            assertEquals(StreamState.Live(12), awaitItem().stream)
            online.value = false
            assertEquals(false, awaitItem().online)
        }
    }
}
