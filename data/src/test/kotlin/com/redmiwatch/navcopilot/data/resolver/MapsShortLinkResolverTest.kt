package com.redmiwatch.navcopilot.data.resolver

import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapsShortLinkResolverTest {

    private fun fakeRedirectClient(redirects: Map<String, String>): OkHttpClient =
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                val next = redirects[url]
                if (next != null) {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(302)
                        .message("Found")
                        .header("Location", next)
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                }
            })
            .build()

    @Test
    fun pin3d4dCoordinatesTakePriorityOverViewportAtCoordinates() = runTest {
        val resolver = MapsShortLinkResolver()
        val url =
            "https://www.google.com/maps/place/Ch%E1%BB%A3+B%E1%BA%BFn+Th%C3%A0nh/@10.7700,106.6900,17z/data=!3m1!4b1!4m6!3m5!1s0x31752f!8m2!3d10.7725!4d106.6980"

        val result = resolver.resolveInput(url)
        assertTrue(result is ResolvedDestination.Coordinates)
        val coords = result as ResolvedDestination.Coordinates
        assertEquals(10.7725, coords.lat, 0.0001)
        assertEquals(106.6980, coords.lng, 0.0001)
        assertEquals("Chợ Bến Thành", coords.label)
    }

    @Test
    fun expandsMultiHopShortLinkFromZaloMessage() = runTest {
        val hop1 = "https://maps.app.goo.gl/AbCdEf123"
        val hop2 = "https://goo.gl/maps/intermediate"
        val target =
            "https://www.google.com/maps/place/Ch%E1%BB%A3+B%E1%BA%BFn+Th%C3%A0nh/@10.7700,106.6900,17z/data=!3d10.7725!4d106.6980"

        val resolver = MapsShortLinkResolver(
            httpClient = fakeRedirectClient(
                mapOf(
                    hop1 to hop2,
                    hop2 to target
                )
            )
        )

        val message = "Hẹn gặp nhau ở đây nha $hop1, chạy xe máy tới nhé"
        val result = resolver.resolveInput(message)
        assertTrue(result is ResolvedDestination.Coordinates)
        val coords = result as ResolvedDestination.Coordinates
        assertEquals(10.7725, coords.lat, 0.0001)
        assertEquals(106.6980, coords.lng, 0.0001)
        assertEquals("Chợ Bến Thành", coords.label)
    }

    @Test
    fun parsesGeoUrisRawCoordsAndVietnameseAddressFallback() = runTest {
        val resolver = MapsShortLinkResolver()

        val geoCoords = resolver.resolveInput("geo:10.7725,106.6980") as ResolvedDestination.Coordinates
        assertEquals(10.7725, geoCoords.lat, 0.0001)
        assertEquals(106.6980, geoCoords.lng, 0.0001)

        val geoQuery = resolver.resolveInput("geo:0,0?q=B%E1%BA%BFn+Th%C3%A0nh") as ResolvedDestination.SearchQuery
        assertEquals("Bến Thành", geoQuery.query)

        val rawCoords = resolver.resolveInput("10.7769, 106.7009") as ResolvedDestination.Coordinates
        assertEquals(10.7769, rawCoords.lat, 0.0001)
        assertEquals(106.7009, rawCoords.lng, 0.0001)

        val fallback = resolver.resolveInput("Phở Hòa Pasteur, Quận 3") as ResolvedDestination.SearchQuery
        assertEquals("Phở Hòa Pasteur, Quận 3", fallback.query)
    }
}
