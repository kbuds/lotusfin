package com.dn0ne.player.app.data.remote.jellyfin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JellyfinApiTest {
    private val api = JellyfinApi("device-1", "Pixel \"9\"", "1.2.0")
    private val session = JellyfinSession("https://jf.example.com/base", "user", "Greg", "secret")

    @Test
    fun privateHostsMayFallBackToHttp() {
        listOf("192.168.1.10:8096", "10.0.0.11", "172.20.0.2", "100.101.2.3", "nas", "nas.local:8096", "[fd00::1]:8096")
            .forEach {
                assertEquals(listOf("https://$it", "http://$it"), JellyfinApi.serverCandidates(it))
            }
    }

    @Test
    fun publicHostsNeverFallBackToHttp() {
        listOf("jf.example.com", "172.32.0.1", "8.8.8.8:8096").forEach {
            assertEquals(listOf("https://$it"), JellyfinApi.serverCandidates(it))
        }
    }

    @Test
    fun typedAddressIsCleanedUp() {
        assertEquals(listOf("http://jf.example.com/base"), JellyfinApi.serverCandidates(" HTTP://jf.example.com/base/web/ "))
        assertEquals(emptyList<String>(), JellyfinApi.serverCandidates("ftp://nas"))
        assertEquals(emptyList<String>(), JellyfinApi.serverCandidates("my server"))
        assertEquals(emptyList<String>(), JellyfinApi.serverCandidates(" "))
    }

    @Test
    fun streamUrlFollowsQualityAndHidesToken() {
        val original = api.streamUrl(session, "abc", StreamQuality.Original)
        assertTrue(original.startsWith("https://jf.example.com/base/Audio/abc/universal?"))
        assertTrue("audioBitRate=320000" in original)
        assertTrue("maxStreamingBitrate=128000&" in api.streamUrl(session, "abc", StreamQuality.Low))
        assertFalse("secret" in original)
    }

    @Test
    fun authorizationHeaderCannotBeBroken() {
        assertEquals(
            "MediaBrowser Client=\"Lotus Jellyfin\", Device=\"Pixel 9\", DeviceId=\"device-1\", " +
                    "Version=\"1.2.0\", Token=\"secret\"",
            api.authorization("secret")
        )
    }
}
