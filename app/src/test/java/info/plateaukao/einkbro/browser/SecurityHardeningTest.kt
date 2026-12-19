package info.plateaukao.einkbro.browser

import info.plateaukao.einkbro.unit.BackupUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class SecurityHardeningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun resolveSafeChildAllowsNormalRelativeFiles() {
        val base = tempFolder.newFolder("shared_prefs")
        val resolved = BackupUnit.resolveSafeChild(base, "prefs.xml")
        assertNotNull(resolved)
        assertEquals(base.canonicalFile, resolved!!.parentFile)

        val nested = BackupUnit.resolveSafeChild(base, "sub/file.xml")
        assertNotNull(nested)
        assertTrue(nested!!.path.startsWith(base.canonicalPath))
    }

    @Test
    fun resolveSafeChildRejectsZipSlipTraversal() {
        val base = tempFolder.newFolder("shared_prefs")
        assertNull(BackupUnit.resolveSafeChild(base, "../databases/einkbro_db"))
        assertNull(BackupUnit.resolveSafeChild(base, "sub/../../evil.xml"))
        assertNull(BackupUnit.resolveSafeChild(base, ""))
        assertNull(BackupUnit.resolveSafeChild(base, "   "))
        assertNull(BackupUnit.resolveSafeChild(base, "."))
    }

    @Test
    fun blockedBlobDownloadFilesRejectExecutablesAndAllowNormalFiles() {
        assertTrue(isBlockedBlobDownloadFile("update.apk", "application/octet-stream"))
        assertTrue(isBlockedBlobDownloadFile("bundle.XAPK", ""))
        assertTrue(isBlockedBlobDownloadFile("script.sh", "text/plain"))
        assertTrue(isBlockedBlobDownloadFile("file.bin", "application/vnd.android.package-archive"))

        assertFalse(isBlockedBlobDownloadFile("article.pdf", "application/pdf"))
        assertFalse(isBlockedBlobDownloadFile("book.epub", "application/epub+zip"))
        assertFalse(isBlockedBlobDownloadFile("export.csv", "text/csv"))
        assertFalse(isBlockedBlobDownloadFile("photo.png", "image/png"))
    }

    @Test
    fun safeMenuFnIdRegexRejectsJsInjection() {
        assertTrue(UserScriptBridge.SAFE_MENU_FN_ID_REGEX.matches("1:menu:42"))
        assertTrue(UserScriptBridge.SAFE_MENU_FN_ID_REGEX.matches("script_1.cmd-2"))
        assertFalse(UserScriptBridge.SAFE_MENU_FN_ID_REGEX.matches("1'); alert(1); //"))
        assertFalse(UserScriptBridge.SAFE_MENU_FN_ID_REGEX.matches(""))
    }

    @Test
    fun gmXhrAllowsValidRedirects() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/final"))
            server.enqueue(MockResponse().setResponseCode(200).setBody("hello-ok"))

            val client = OkHttpClient.Builder().followRedirects(false).build()
            val req = Request.Builder().url(server.url("/start")).build()
            val result = UserScriptBridge.executeWithValidatedRedirects(
                client = client,
                initialRequest = req,
                isAllowed = { true },
            )
            assertEquals(200, result.status)
            assertEquals("hello-ok", result.bodyText)
            assertTrue(result.finalUrl.endsWith("/final"))
        }
    }

    @Test(expected = SecurityException::class)
    fun gmXhrBlocksRedirectOutsideConnectAllowList() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "http://127.0.0.1:9999/secret")
            )

            val client = OkHttpClient.Builder().followRedirects(false).build()
            val req = Request.Builder().url(server.url("/start")).build()
            UserScriptBridge.executeWithValidatedRedirects(
                client = client,
                initialRequest = req,
                isAllowed = { url -> !url.contains("127.0.0.1:9999") },
            )
        }
    }

    @Test
    fun gmXhrStripsSensitiveHeadersOnCrossOriginRedirect() {
        MockWebServer().use { originA ->
            MockWebServer().use { originB ->
                originA.start()
                originB.start()
                originA.enqueue(
                    MockResponse()
                        .setResponseCode(302)
                        .addHeader("Location", originB.url("/target").toString())
                )
                originB.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

                val client = OkHttpClient.Builder().followRedirects(false).build()
                val req = Request.Builder()
                    .url(originA.url("/start"))
                    .header("Authorization", "Bearer secret-token")
                    .header("Cookie", "sid=123")
                    .header("X-Custom", "keep")
                    .build()

                val result = UserScriptBridge.executeWithValidatedRedirects(
                    client = client,
                    initialRequest = req,
                    isAllowed = { true },
                )
                assertEquals(200, result.status)
                val secondReq = originB.takeRequest()
                assertNull(secondReq.getHeader("Authorization"))
                assertNull(secondReq.getHeader("Cookie"))
                assertEquals("keep", secondReq.getHeader("X-Custom"))
            }
        }
    }

    @Test(expected = IOException::class)
    fun gmXhrEnforcesResponseSizeCap() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setResponseCode(200).setBody("0123456789ABCDEF"))

            val client = OkHttpClient.Builder().followRedirects(false).build()
            val req = Request.Builder().url(server.url("/large")).build()
            UserScriptBridge.executeWithValidatedRedirects(
                client = client,
                initialRequest = req,
                isAllowed = { true },
                maxResponseBytes = 8L,
            )
        }
    }
}
