package info.plateaukao.einkbro.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.JavascriptInterface
import android.widget.Toast
import info.plateaukao.einkbro.userscript.UserScriptManager
import info.plateaukao.einkbro.view.EBWebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import info.plateaukao.einkbro.data.remote.SharedHttpClient
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Native side of the GM_* API. Registered on the WebView as `window.einkbroGM`.
 * All @JavascriptInterface methods run on the WebView's private JS-bridge thread
 * (never the main thread), so synchronous Room access here is safe.
 *
 * Each call requires a per-injection token, an enabled script matching the current
 * page URL, and an explicit @grant for that API. Tokens are cleared on navigation.
 * The shim keeps API closures private to each userscript instead of publishing them
 * on window. Scripts still run in the page's JavaScript world; this is capability
 * enforcement, not an isolated JavaScript sandbox.
 */
class UserScriptBridge(
    private val webView: EBWebView,
) : KoinComponent {
    private val userScriptManager: UserScriptManager by inject()
    private val coroutineScope: CoroutineScope by inject()
    private val httpClient = SharedHttpClient.default.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .build()

    // region capability tokens

    /** token -> script id, populated as shims are injected, cleared on each navigation. */
    private val tokens = ConcurrentHashMap<String, Long>()

    /** "$token:$reqId" -> in-flight OkHttp call for GM_xmlhttpRequest abort() and cleanup. */
    private val activeCalls = ConcurrentHashMap<String, Call>()

    fun registerToken(token: String, scriptId: Long) {
        tokens[token] = scriptId
    }

    fun clearTokens() {
        tokens.clear()
        val pending = activeCalls.values.toList()
        activeCalls.clear()
        pending.forEach { runCatching { it.cancel() } }
    }

    /**
     * Resolve a caller-presented token to the script id it authorizes, or null when the
     * token is unknown, its script no longer matches the page, or the API is not granted. The
     * re-match guard stops a token from being reused after the JS context outlived the
     * navigation it was minted for (e.g. a lingering timer firing after the page changed).
     */
    private fun scriptIdFor(token: String?, api: String): Long? {
        val scriptId = token?.let { tokens[it] } ?: return null
        val pageUrl = webView.currentPageUrl ?: return null
        return if (userScriptManager.isApiAllowed(scriptId, pageUrl, api)) scriptId else null
    }

    // endregion

    // region GM value storage (synchronous)

    @JavascriptInterface
    fun gmGetValue(token: String, key: String): String? {
        val scriptId = scriptIdFor(token, "getValue") ?: return null
        return userScriptManager.gmGetValue(scriptId, key)
    }

    @JavascriptInterface
    fun gmSetValue(token: String, key: String, value: String) {
        val scriptId = scriptIdFor(token, "setValue") ?: return
        userScriptManager.gmSetValue(scriptId, key, value)
    }

    @JavascriptInterface
    fun gmDeleteValue(token: String, key: String) {
        val scriptId = scriptIdFor(token, "deleteValue") ?: return
        userScriptManager.gmDeleteValue(scriptId, key)
    }

    @JavascriptInterface
    fun gmListValues(token: String): String {
        val scriptId = scriptIdFor(token, "listValues") ?: return "[]"
        val keys = userScriptManager.gmListValues(scriptId)
        val arr = org.json.JSONArray()
        keys.forEach { arr.put(it) }
        return arr.toString()
    }

    // endregion

    // region GM_xmlhttpRequest

    @JavascriptInterface
    fun gmXhr(token: String, reqId: String, detailsJson: String) {
        val scriptId = scriptIdFor(token, "xmlhttpRequest")
        if (scriptId == null) {
            Log.w(TAG, "gmXhr rejected: missing script or API permission")
            return
        }
        coroutineScope.launch(Dispatchers.IO) {
            if (scriptIdFor(token, "xmlhttpRequest") == null) return@launch
            try {
                val details = JSONObject(detailsJson)
                val url = details.getString("url")

                if (!isConnectAllowed(scriptId, url)) {
                    Log.w(TAG, "gmXhr blocked (not in @connect): $url")
                    deliverXhrError(token, reqId, "url not in @connect allow-list: $url")
                    return@launch
                }

                val method = details.optString("method", "GET").uppercase()
                val headers = details.optJSONObject("headers")
                val data = if (details.isNull("data")) null else details.optString("data")
                val timeoutMs = details.optLong("timeout", 0L)

                val builder = Request.Builder().url(url)
                var contentType: String? = null
                headers?.keys()?.forEach { name ->
                    val v = headers.getString(name)
                    if (name.equals("Content-Type", ignoreCase = true)) contentType = v
                    builder.header(name, v)
                }

                if (method == "GET" || method == "HEAD") {
                    builder.method(method, null)
                } else {
                    val body = (data ?: "").toRequestBody(contentType?.toMediaTypeOrNull())
                    builder.method(method, body)
                }

                // Honor the script's per-request timeout (Tampermonkey semantics). When it
                // fires, deliver a distinct "timeout" event so the script's ontimeout runs
                // instead of leaving the request pending forever.
                val client = if (timeoutMs > 0) {
                    httpClient.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
                } else {
                    httpClient
                }

                val callKey = "$token:$reqId"
                try {
                    val result = executeWithValidatedRedirects(
                        client = client,
                        initialRequest = builder.build(),
                        isAllowed = { targetUrl ->
                            isWebUrl(targetUrl) && isConnectAllowed(scriptId, targetUrl)
                        },
                        onCallCreated = { call -> activeCalls[callKey] = call },
                    )
                    val payload = JSONObject().apply {
                        put("readyState", 4)
                        put("status", result.status)
                        put("statusText", result.statusText)
                        put("responseText", result.bodyText)
                        put("response", result.bodyText)
                        put("responseHeaders", result.headersText)
                        put("finalUrl", result.finalUrl)
                    }
                    deliverXhr(token, reqId, "load", payload.toString())
                } finally {
                    activeCalls.remove(callKey)
                }
            } catch (e: java.io.InterruptedIOException) {
                Log.w(TAG, "gmXhr timeout: ${e.message}")
                deliverXhr(token, reqId, "timeout", JSONObject().apply {
                    put("readyState", 4); put("status", 0); put("statusText", "timeout")
                }.toString())
            } catch (e: Exception) {
                Log.w(TAG, "gmXhr failed: ${e.message}")
                deliverXhrError(token, reqId, e.message ?: "request failed")
            }
        }
    }

    @JavascriptInterface
    fun gmAbortXhr(token: String, reqId: String) {
        if (scriptIdFor(token, "xmlhttpRequest") == null) return
        activeCalls.remove("$token:$reqId")?.cancel()
    }

    private fun isConnectAllowed(scriptId: Long, url: String): Boolean {
        val connects = userScriptManager.getById(scriptId)?.metadata?.connects ?: return false
        if (connects.any { it == "*" }) return true
        val host = try {
            URI(url).host?.lowercase() ?: return false
        } catch (e: Exception) {
            return false
        }
        // page's own host is always allowed
        val pageHost = try {
            Uri.parse(webView.currentPageUrl ?: "").host?.lowercase()
        } catch (e: Exception) {
            null
        }
        if (pageHost != null && host == pageHost) return true
        return connects.any { entry ->
            val e = entry.lowercase()
            e == host || host == e.removePrefix("*.") || host.endsWith(".$e") ||
                (e.startsWith("*.") && host.endsWith(e.substring(1)))
        }
    }

    private fun deliverXhrError(token: String, reqId: String, message: String) {
        val payload = JSONObject().apply {
            put("readyState", 4)
            put("status", 0)
            put("statusText", "error")
            put("error", message)
        }
        deliverXhr(token, reqId, "error", payload.toString())
    }

    private fun deliverXhr(token: String, reqId: String, event: String, payloadJson: String) {
        val js = "window.__einkbroGM && window.__einkbroGM.handleXhr(" +
            "${JSONObject.quote(reqId)}, ${JSONObject.quote(event)}, ${JSONObject.quote(payloadJson)});"
        coroutineScope.launch(Dispatchers.Main) {
            if (scriptIdFor(token, "xmlhttpRequest") != null && webView.isAttachedToWindow) {
                webView.evaluateJavascript(js, null)
            }
        }
    }

    // endregion

    // region menu / misc

    @JavascriptInterface
    fun gmRegisterMenuCommand(token: String, caption: String, fnId: String) {
        if (scriptIdFor(token, "registerMenuCommand") == null) return
        if (!SAFE_MENU_FN_ID_REGEX.matches(fnId)) {
            Timber.w("gmRegisterMenuCommand rejected: invalid fnId")
            return
        }
        coroutineScope.launch(Dispatchers.Main) {
            if (scriptIdFor(token, "registerMenuCommand") == null) return@launch
            webView.registerUserScriptMenuCommand(caption, fnId)
        }
    }

    @JavascriptInterface
    fun gmUnregisterMenuCommand(token: String, fnId: String) {
        if (scriptIdFor(token, "unregisterMenuCommand") == null) return
        if (!SAFE_MENU_FN_ID_REGEX.matches(fnId)) return
        coroutineScope.launch(Dispatchers.Main) {
            if (scriptIdFor(token, "unregisterMenuCommand") == null) return@launch
            webView.unregisterUserScriptMenuCommand(fnId)
        }
    }

    @JavascriptInterface
    fun gmOpenInTab(token: String, url: String, active: Boolean) {
        if (scriptIdFor(token, "openInTab") == null) return
        // A userscript only ever opens web pages. Refusing every other scheme keeps the
        // bridge from becoming a way to navigate a tab to file:, content: or intent:
        // targets that Chromium would never let page JS reach on its own.
        if (!isWebUrl(url)) return
        coroutineScope.launch(Dispatchers.Main) {
            if (scriptIdFor(token, "openInTab") == null) return@launch
            webView.openInNewTab(url)
        }
    }

    @JavascriptInterface
    fun gmSetClipboard(token: String, text: String) {
        if (scriptIdFor(token, "setClipboard") == null) return
        coroutineScope.launch(Dispatchers.Main) {
            if (scriptIdFor(token, "setClipboard") == null) return@launch
            val cm = webView.context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("userscript", text))
        }
    }

    @JavascriptInterface
    fun gmNotification(token: String, text: String) {
        if (scriptIdFor(token, "notification") == null) return
        coroutineScope.launch(Dispatchers.Main) {
            if (scriptIdFor(token, "notification") == null) return@launch
            Toast.makeText(webView.context, text, Toast.LENGTH_SHORT).show()
        }
    }

    @JavascriptInterface
    fun gmLog(token: String, message: String) {
        if (scriptIdFor(token, "log") == null) return
        Log.d(TAG, "userscript: $message")
    }

    // endregion

    companion object {
        private const val TAG = "UserScriptBridge"
        private const val MAX_XHR_REDIRECTS = 10
        internal const val MAX_XHR_RESPONSE_BYTES = 20L * 1024 * 1024
        internal val SAFE_MENU_FN_ID_REGEX = Regex("^[A-Za-z0-9_:.-]{1,128}$")

        internal data class XhrResult(
            val status: Int,
            val statusText: String,
            val bodyText: String,
            val headersText: String,
            val finalUrl: String,
        )

        /**
         * Executes [initialRequest] while manually following HTTP redirects and re-checking
         * [isAllowed] on every hop so a redirect cannot bypass `@connect`. Also strips
         * `Authorization` and `Cookie` on cross-origin redirects and caps response size.
         */
        internal fun executeWithValidatedRedirects(
            client: OkHttpClient,
            initialRequest: Request,
            isAllowed: (String) -> Boolean,
            maxResponseBytes: Long = MAX_XHR_RESPONSE_BYTES,
            onCallCreated: (Call) -> Unit = {},
        ): XhrResult {
            var currentRequest = initialRequest
            var hops = 0
            while (true) {
                val call = client.newCall(currentRequest)
                onCallCreated(call)
                var nextRequest: Request? = null
                var finalResult: XhrResult? = null
                call.execute().use { resp ->
                    val code = resp.code
                    val location = resp.header("Location")
                    if (location != null && code in setOf(301, 302, 303, 307, 308)) {
                        if (hops >= MAX_XHR_REDIRECTS) {
                            throw IOException("Too many redirects ($MAX_XHR_REDIRECTS)")
                        }
                        val nextHttpUrl = resp.request.url.resolve(location)
                            ?: throw IOException("Invalid redirect location: $location")
                        val nextUrlStr = nextHttpUrl.toString()
                        if (!isAllowed(nextUrlStr)) {
                            throw SecurityException("redirect target not in @connect allow-list: $nextUrlStr")
                        }
                        val prevUrl = resp.request.url
                        val sameOrigin = prevUrl.scheme == nextHttpUrl.scheme &&
                            prevUrl.host == nextHttpUrl.host &&
                            prevUrl.port == nextHttpUrl.port

                        val nextBuilder = currentRequest.newBuilder().url(nextHttpUrl)
                        if (!sameOrigin) {
                            nextBuilder.removeHeader("Authorization")
                            nextBuilder.removeHeader("Cookie")
                        }
                        val preserveMethod = code == 307 || code == 308
                        if (!preserveMethod && currentRequest.method != "GET" && currentRequest.method != "HEAD") {
                            nextBuilder.method("GET", null)
                            nextBuilder.removeHeader("Transfer-Encoding")
                            nextBuilder.removeHeader("Content-Length")
                            nextBuilder.removeHeader("Content-Type")
                        }
                        nextRequest = nextBuilder.build()
                    } else {
                        val bodyText = readBoundedResponseText(resp, maxResponseBytes)
                        val headerText = resp.headers.joinToString("\r\n") { "${it.first}: ${it.second}" }
                        finalResult = XhrResult(
                            status = code,
                            statusText = resp.message,
                            bodyText = bodyText,
                            headersText = headerText,
                            finalUrl = resp.request.url.toString(),
                        )
                    }
                }
                if (finalResult != null) return finalResult!!
                currentRequest = nextRequest!!
                hops++
            }
        }

        private fun readBoundedResponseText(resp: okhttp3.Response, maxBytes: Long): String {
            val body = resp.body ?: return ""
            val contentLength = body.contentLength()
            if (contentLength > maxBytes) {
                throw IOException("Response exceeded size limit ($maxBytes bytes)")
            }
            val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            body.byteStream().use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) {
                        throw IOException("Response exceeded size limit ($maxBytes bytes)")
                    }
                    out.write(buf, 0, n)
                }
            }
            return out.toString(charset.name())
        }

        /** True only for absolute http(s) URLs — the sole targets GM_openInTab may open. */
        fun isWebUrl(url: String): Boolean {
            val scheme = runCatching { URI(url.trim()).scheme }.getOrNull() ?: return false
            return scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true)
        }
    }
}
