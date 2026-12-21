package app.shufang.reader.shufang.feature.webbookmark

import android.content.Context
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import app.shufang.reader.shufang.net.SsrfGuard
import app.shufang.reader.shufang.net.SsrfRedirectInterceptor
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.OkHttpClient

/**
 * Coil image loader used exclusively by web bookmark cards. Unlike Coil's default singleton
 * loader it resolves through [SsrfGuard] at connection time, refuses redirects to private
 * hosts, and does not retry blindly. Keeps the default memory/disk cache behavior.
 */
internal object WebBookmarkImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader = instance ?: synchronized(this) {
        instance ?: ImageLoader.Builder(context.applicationContext)
            .components { add(OkHttpNetworkFetcherFactory(guardedClient(SsrfGuard()))) }
            .build()
            .also { instance = it }
    }

    internal fun guardedClient(guard: SsrfGuard): OkHttpClient =
        app.shufang.reader.shufang.feature.diagnostics.ShufangLogCenter
            .attachNetworkInterceptor(OkHttpClient.Builder())
            .dns(Dns { hostname -> guard.resolveForConnection(hostname) })
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor(SsrfRedirectInterceptor(guard))
            .build()

    private const val CONNECT_TIMEOUT_SECONDS = 6L
    private const val READ_TIMEOUT_SECONDS = 10L
    private const val CALL_TIMEOUT_SECONDS = 15L
}
