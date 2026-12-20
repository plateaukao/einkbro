package info.plateaukao.einkbro.unit

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebAppDetectorTest {

    @Test
    fun parseProbeHandlesWebViewQuotedJsonString() {
        val raw = "\"{\\\"metaCapable\\\":true,\\\"manifestUrl\\\":\\\"https://example.com/manifest.json\\\"}\""
        val result = WebAppDetector.parseProbe(raw)
        assertTrue(result.metaCapable)
        assertEquals("https://example.com/manifest.json", result.manifestUrl)
    }

    @Test
    fun parseProbeHandlesNullManifestAndInvalidInput() {
        val noManifest = WebAppDetector.parseProbe("\"{\\\"metaCapable\\\":false,\\\"manifestUrl\\\":null}\"")
        assertFalse(noManifest.metaCapable)
        assertNull(noManifest.manifestUrl)

        assertEquals(WebAppDetector.ProbeResult(), WebAppDetector.parseProbe(null))
        assertEquals(WebAppDetector.ProbeResult(), WebAppDetector.parseProbe("null"))
        assertEquals(WebAppDetector.ProbeResult(), WebAppDetector.parseProbe("not-json"))
    }

    @Test
    fun isStandaloneManifestMatchesStandardPwaDisplayModes() {
        assertTrue(WebAppDetector.isStandaloneManifest("""{"name":"App","display":"standalone"}"""))
        assertTrue(WebAppDetector.isStandaloneManifest("""{"display":"Fullscreen"}"""))
        assertTrue(WebAppDetector.isStandaloneManifest("""{"display":"minimal-ui"}"""))
        assertFalse(WebAppDetector.isStandaloneManifest("""{"display":"browser"}"""))
        assertFalse(WebAppDetector.isStandaloneManifest("""{"name":"Blog"}"""))
        assertFalse(WebAppDetector.isStandaloneManifest("not json"))
    }

    @Test
    fun isWebAppShortCircuitsOnMetaCapable() = runBlocking {
        val probe = WebAppDetector.ProbeResult(metaCapable = true, manifestUrl = null)
        assertTrue(WebAppDetector.isWebApp(probe))
    }

    @Test
    fun isWebAppFetchesManifestAndChecksDisplayMode() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"display":"standalone"}"""))
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"display":"browser"}"""))
            server.enqueue(MockResponse().setResponseCode(404))

            val client = OkHttpClient()
            val url = server.url("/manifest.webmanifest").toString()

            assertTrue(WebAppDetector.isWebApp(WebAppDetector.ProbeResult(false, url), client))
            assertFalse(WebAppDetector.isWebApp(WebAppDetector.ProbeResult(false, url), client))
            assertFalse(WebAppDetector.isWebApp(WebAppDetector.ProbeResult(false, url), client))
        }
    }
}
