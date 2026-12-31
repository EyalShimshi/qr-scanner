package io.github.eyalshimshi.qrscanner.map

import android.content.Context
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * MapLibre, set up once before the first map (SPEC.md D-42), with an HTTP client that tries each
 * request again ([MapRetry]) before MapLibre hears it failed: on mobile data a download can break off
 * (a reset stream, a lost connection), and MapLibre would leave that tile empty.
 */
object MapNetwork {
    @Volatile
    private var installed = false

    fun install(context: Context) {
        MapLibre.getInstance(context.applicationContext)
        if (installed) return
        synchronized(this) {
            if (installed) return
            HttpRequestUtil.setOkHttpClient(
                OkHttpClient.Builder()
                    // A map asks for its tiles, fonts and icons together, all from one host.
                    .dispatcher(Dispatcher().apply { maxRequestsPerHost = 20 })
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .addInterceptor(Retrying)
                    .build(),
            )
            installed = true
        }
    }

    private object Retrying : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            var attempt = 1
            while (true) {
                val response = try {
                    chain.proceed(chain.request())
                } catch (e: IOException) {
                    // MapLibre cancels tiles it no longer needs: those aren't asked again.
                    if (chain.call().isCanceled() || !MapRetry.again(attempt, null)) throw e
                    null
                }
                if (response != null) {
                    if (!MapRetry.again(attempt, response.code)) return response
                    response.close()
                }
                try {
                    Thread.sleep(MapRetry.pause(attempt))
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("Interrupted", e)
                }
                if (chain.call().isCanceled()) throw IOException("Canceled")
                attempt++
            }
        }
    }
}
