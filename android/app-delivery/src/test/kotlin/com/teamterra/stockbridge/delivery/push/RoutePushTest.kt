package com.teamterra.stockbridge.delivery.push

import com.teamterra.stockbridge.core.testing.testSession
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePushTest {
    private val driver = testSession(
        "https://api.test",
        userId = "imran"
    ).copy(role = "DELIVERY_PARTNER", shopIds = emptyList(), routeIds = listOf("route-1"))
    private val push = mapOf("type" to "route.updated", "user_id" to "imran", "route_id" to "route-1", "seq" to "9")

    @Test
    fun aRouteChangeForTheDriverSignedInNowIsShown() = assertTrue(RoutePush.shows(push, driver))

    @Test
    fun aPushForAnotherLoginOrRouteOrKindIsDropped() {
        assertFalse(RoutePush.shows(push, null))
        assertFalse(RoutePush.shows(push, driver.copy(userId = "someone")))
        assertFalse(RoutePush.shows(push + ("route_id" to "route-2"), driver))
        assertFalse(RoutePush.shows(push + ("type" to "delivery.updated"), driver))
        assertFalse(RoutePush.shows(push, driver.copy(role = "SHOP_OWNER")))
    }
}
