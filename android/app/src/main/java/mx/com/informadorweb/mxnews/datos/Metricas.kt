package mx.com.informadorweb.mxnews.datos

import android.content.Context
import android.provider.Settings
import mx.com.informadorweb.mxnews.BuildConfig
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

/** Impresiones y aperturas a /v1/events. Los clics en anuncios los cuenta la API al redirigir. */
class Metricas(private val ctx: Context, private val http: OkHttpClient) {
    private val vistas = HashSet<String>()

    private val sesion: String by lazy {
        val p = ctx.getSharedPreferences("mxnews", Context.MODE_PRIVATE)
        p.getString("sesion", null) ?: UUID.randomUUID().toString().take(13).also { p.edit().putString("sesion", it).apply() }
    }

    /** Las pruebas automáticas ponen este ajuste por adb para no ensuciar las métricas de la demo. */
    private val apagadas: Boolean by lazy {
        runCatching { Settings.Global.getInt(ctx.contentResolver, "mxnews_sin_metricas", 0) == 1 }.getOrDefault(false)
    }

    /** Una impresión por anuncio y superficie mientras la app siga viva, igual que en la versión web. */
    fun impresion(anuncio: Long, superficie: String) {
        if (synchronized(vistas) { vistas.add("$anuncio:$superficie") }) enviar("impresion", superficie, anuncio = anuncio)
    }

    fun apertura(superficie: String) = enviar("apertura", superficie)
    fun vistaNota(id: Long) = enviar("vista_nota", "nota", noticia = id)
    fun impresionWidget(anuncio: Long, superficie: String) = enviar("impresion", superficie, anuncio = anuncio)

    private fun enviar(tipo: String, superficie: String, anuncio: Long? = null, noticia: Long? = null) {
        if (apagadas) return
        val j = JSONObject().put("tipo", tipo).put("superficie", superficie).put("sesion", sesion)
        anuncio?.let { j.put("anuncio_id", it) }
        noticia?.let { j.put("noticia_id", it) }
        val pedido = Request.Builder().url(BuildConfig.API + "/v1/events")
            .post(j.toString().toRequestBody("application/json".toMediaType())).build()
        http.newCall(pedido).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = Unit
            override fun onResponse(call: Call, response: Response) = response.close()
        })
    }
}
