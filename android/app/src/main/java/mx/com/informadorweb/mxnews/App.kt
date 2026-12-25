package mx.com.informadorweb.mxnews

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import mx.com.informadorweb.mxnews.datos.Api
import mx.com.informadorweb.mxnews.datos.Metricas
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class App : Application(), SingletonImageLoader.Factory {
    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(40, TimeUnit.SECONDS)
            .addInterceptor { c ->
                c.proceed(c.request().newBuilder().header("User-Agent", "MXNews-Android/${BuildConfig.VERSION_NAME}").build())
            }
            .build()
    }
    val api: Api by lazy { Api(File(filesDir, "api"), BuildConfig.API, http) }
    val metricas: Metricas by lazy { Metricas(this, http) }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context).crossfade(true).build()
}

val Context.app: App get() = applicationContext as App
