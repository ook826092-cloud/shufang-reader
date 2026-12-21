package app.shufang.reader.shufang.net

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Manual redirect follower for OkHttp clients that must not let the HTTP stack follow a
 * `Location` header blindly (Coil image/favicon requests, external media). Every hop is
 * re-validated with [SsrfGuard] and the request body must be absent (GET/HEAD only).
 */
class SsrfRedirectInterceptor(
    private val guard: SsrfGuard,
    private val maxRedirects: Int = DEFAULT_MAX_REDIRECTS
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        var request = chain.request()
        var redirects = 0
        var response = chain.proceed(request)
        while (response.code in REDIRECT_CODES) {
            val location = response.header("Location")?.trim().orEmpty()
            if (location.isEmpty() || redirects >= maxRedirects) break
            val nextUrl = response.request.url.resolve(location)
            val schemeOk = nextUrl != null && (nextUrl.scheme == "https" || nextUrl.scheme == "http")
            val safety = nextUrl?.let { guard.validateHttpUrl(it, resolveDns = true) }
            if (nextUrl == null || !schemeOk || safety is SsrfUrlSafetyResult.Blocked) {
                response.close()
                throw IOException("Redirect blocked by SSRF guard")
            }
            response.close()
            request = request.newBuilder().url(nextUrl).build()
            redirects++
            response = chain.proceed(request)
        }
        return response
    }

    private companion object {
        const val DEFAULT_MAX_REDIRECTS = 3
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
