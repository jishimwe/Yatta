package com.jpishimwe.yatta.data.metadata.remote

import okhttp3.Interceptor
import okhttp3.Response

private const val USER_AGENT = "Yatta-Android (https://github.com/jpishimwe/yatta)"
private const val MAX_RETRIES = 3
private const val BASE_BACKOFF_MS = 1_000L

/** MangaDex etiquette requires a descriptive User-Agent identifying the client. */
class MangaDexUserAgentInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request =
            chain
                .request()
                .newBuilder()
                .header("User-Agent", USER_AGENT)
                .build()
        return chain.proceed(request)
    }
}

/**
 * Bounded exponential backoff on HTTP 429 — MangaDex's global limit is ~5 req/s/IP. Honors a
 * `Retry-After` header when present, otherwise backs off 1s/2s/4s before giving up.
 */
class MangaDexRateLimitInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        var response = chain.proceed(chain.request())
        var attempt = 0
        while (response.code == 429 && attempt < MAX_RETRIES) {
            val retryAfterSeconds = response.header("Retry-After")?.toLongOrNull()
            val backoffMs = retryAfterSeconds?.times(1_000) ?: (BASE_BACKOFF_MS shl attempt)
            response.close()
            Thread.sleep(backoffMs)
            attempt++
            response = chain.proceed(chain.request())
        }
        return response
    }
}
