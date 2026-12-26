package com.redmiwatch.navcopilot.routing

import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.data.resolver.ResolvedDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZeroApiRoutingEngineTest {

    @Test
    fun buildsTwoWheelerModeLUriForCoordinatesAndVietnameseQuery() {
        val coordUri = ZeroApiRoutingEngine.buildGoogleNavigationUriString(
            resolved = ResolvedDestination.Coordinates(10.7725, 106.6980, "Chợ Bến Thành"),
            mode = TravelMode.TWO_WHEELER
        )
        assertEquals("google.navigation:q=10.7725,106.698&mode=l", coordUri)

        val queryUri = ZeroApiRoutingEngine.buildGoogleNavigationUriString(
            resolved = ResolvedDestination.SearchQuery("Phở Hòa Pasteur"),
            mode = TravelMode.TWO_WHEELER,
            avoidTolls = true,
            avoidHighways = true
        )
        assertTrue(queryUri.startsWith("google.navigation:q=Ph%E1%BB%9F+H%C3%B2a+Pasteur"))
        assertTrue(queryUri.contains("&mode=l"))
        assertTrue(queryUri.endsWith("&avoid=th"))
    }

    @Test
    fun buildsWebFallbackAndWazeUris() {
        val webUrl = ZeroApiRoutingEngine.buildWebMapsFallbackUrl(
            resolved = ResolvedDestination.Coordinates(10.7505, 106.6664),
            mode = TravelMode.TWO_WHEELER
        )
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=10.7505,106.6664&travelmode=two-wheeler",
            webUrl
        )

        val wazeCoord = ZeroApiRoutingEngine.buildWazeUriString(
            ResolvedDestination.Coordinates(10.7505, 106.6664)
        )
        assertEquals("waze://?ll=10.7505,106.6664&navigate=yes", wazeCoord)

        val wazeQuery = ZeroApiRoutingEngine.buildWazeUriString(
            ResolvedDestination.SearchQuery("Võ Văn Kiệt")
        )
        assertTrue(wazeQuery.startsWith("waze://?q=V%C3%B5+V%C4%83n+Ki%E1%BB%87t&navigate=yes"))
    }
}
