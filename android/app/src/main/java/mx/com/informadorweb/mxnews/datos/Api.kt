package mx.com.informadorweb.mxnews.datos

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.URLEncoder

/** `deCache` es true cuando no hubo conexión y se está mostrando lo último guardado. */
data class Respuesta<T>(val datos: T, val deCache: Boolean)

class Api(private val carpeta: File, private val base: String, private val http: OkHttpClient) {

    suspend fun portada() = pedir("/v1/widget", Lector::portada)
    suspend fun feed(limite: Int, categoria: String? = null) = pedir(rutaFeed(limite, categoria), Lector::feed)
    suspend fun nota(id: Long) = pedir("/v1/news/$id", Lector::detalle)

    fun portadaGuardada() = guardado("/v1/widget", Lector::portada)
    fun feedGuardado(limite: Int, categoria: String? = null) = guardado(rutaFeed(limite, categoria), Lector::feed)

    private fun rutaFeed(limite: Int, categoria: String?) =
        "/v1/feed?limit=$limite" + (categoria?.let { "&categoria=" + URLEncoder.encode(it, "UTF-8").replace("+", "%20") } ?: "")

    private suspend fun <T> pedir(ruta: String, leer: (String) -> T): Respuesta<T> = withContext(Dispatchers.IO) {
        try {
            val texto = http.newCall(Request.Builder().url(base + ruta).build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                r.body!!.string()
            }
            // Se interpreta antes de guardar: una respuesta dañada no debe pisar la última buena.
            val datos = leer(texto)
            guardar(ruta, texto)
            Respuesta(datos, false)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            guardado(ruta, leer)?.let { Respuesta(it, true) } ?: throw e
        }
    }

    private fun archivo(ruta: String) = File(carpeta, ruta.replace(Regex("[^A-Za-z0-9]"), "_") + ".json")

    private fun <T> guardado(ruta: String, leer: (String) -> T): T? =
        runCatching { archivo(ruta).takeIf { it.exists() }?.readText()?.let(leer) }.getOrNull()

    private fun guardar(ruta: String, texto: String) = runCatching {
        carpeta.mkdirs()
        val destino = archivo(ruta)
        val temporal = File.createTempFile("api", ".tmp", carpeta)
        temporal.writeText(texto)
        if (!temporal.renameTo(destino)) temporal.delete()
        carpeta.listFiles()?.takeIf { it.size > MAX_ARCHIVOS }
            ?.sortedBy { it.lastModified() }?.take(MAX_ARCHIVOS / 2)?.forEach { it.delete() }
    }

    private companion object { const val MAX_ARCHIVOS = 120 }
}
