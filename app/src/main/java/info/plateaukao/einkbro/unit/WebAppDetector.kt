package info.plateaukao.einkbro.unit

import info.plateaukao.einkbro.browser.UserScriptBridge
import info.plateaukao.einkbro.data.remote.SharedHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * Detects whether a web page declares itself as an installable standalone Web App (PWA)
 * via legacy mobile web-app meta tags or a Web App Manifest with a standalone display mode.
 */
object WebAppDetector {
    private const val TIMEOUT_SECONDS = 2L
    private const val MAX_MANIFEST_BYTES = 128 * 1024
    private val STANDALONE_DISPLAY_MODES = setOf("standalone", "fullscreen", "minimal-ui")

    data class ProbeResult(
        val metaCapable: Boolean = false,
        val manifestUrl: String? = null,
    )

    fun parseProbe(rawJsResult: String?): ProbeResult {
        if (rawJsResult.isNullOrBlank() || rawJsResult == "null") return ProbeResult()
        return try {
            // evaluateJavascript returns a JSON-encoded string literal for JS string results.
            val unwrapped = JSONObject("""{"v":$rawJsResult}""").optString("v", "")
            val json = if (unwrapped.startsWith("{")) JSONObject(unwrapped) else JSONObject(rawJsResult)
            val metaCapable = json.optBoolean("metaCapable", false)
            val manifestUrl = if (json.isNull("manifestUrl")) null else json.optString("manifestUrl").takeIf { it.isNotBlank() }
            ProbeResult(metaCapable = metaCapable, manifestUrl = manifestUrl)
        } catch (_: Exception) {
            ProbeResult()
        }
    }

    fun isStandaloneManifest(manifestJson: String): Boolean {
        return try {
            val display = JSONObject(manifestJson).optString("display", "").trim().lowercase()
            display in STANDALONE_DISPLAY_MODES
        } catch (_: Exception) {
            false
        }
    }

    suspend fun isWebApp(
        probe: ProbeResult,
        baseClient: OkHttpClient = SharedHttpClient.default,
    ): Boolean {
        if (probe.metaCapable) return true
        val manifestUrl = probe.manifestUrl ?: return false
        if (!UserScriptBridge.isWebUrl(manifestUrl)) return false

        return withContext(Dispatchers.IO) {
            try {
                val client = baseClient.newBuilder()
                    .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder()
                    .url(manifestUrl)
                    .header("Accept", "application/manifest+json, application/json;q=0.9, */*;q=0.1")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext false
                    val body = resp.body ?: return@withContext false
                    if (body.contentLength() > MAX_MANIFEST_BYTES) return@withContext false
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    var total = 0
                    body.byteStream().use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_MANIFEST_BYTES) return@withContext false
                            out.write(buf, 0, n)
                        }
                    }
                    isStandaloneManifest(out.toString(Charsets.UTF_8.name()))
                }
            } catch (_: Exception) {
                false
            }
        }
    }
}
