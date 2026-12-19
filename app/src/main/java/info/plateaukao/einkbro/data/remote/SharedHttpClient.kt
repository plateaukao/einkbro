package info.plateaukao.einkbro.data.remote

import okhttp3.OkHttpClient

/**
 * Process-wide base [OkHttpClient] so every feature shares a single connection pool,
 * dispatcher thread pool, and TLS session cache. Callers requiring custom timeouts
 * or interceptors should derive from [default] via [OkHttpClient.newBuilder].
 */
object SharedHttpClient {
    val default: OkHttpClient by lazy { OkHttpClient() }
}
