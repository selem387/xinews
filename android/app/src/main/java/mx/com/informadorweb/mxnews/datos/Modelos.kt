package mx.com.informadorweb.mxnews.datos

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

sealed interface Item

data class Noticia(
    val id: Long,
    val titulo: String,
    val resumen: String,
    val categoria: String,
    val ubicacion: String?,
    val publicadoAt: Long?,
    val url: String?,
    val imagen: String?,
    val miniatura: String?,
    val hd: Boolean,
    val credito: String,
    val fotos: Int,
    val lecturaMin: Int,
) : Item {
    /** Lo que va arriba del titular: el lugar si la nota lo trae, si no la sección. */
    val antetitulo: String get() = ubicacion ?: categoria
}

data class Anuncio(
    val id: Long,
    val marca: String,
    val titular: String,
    val etiqueta: String,
    val imagen: String?,
    val cta: String,
) : Item {
    /** La API cuenta el clic y redirige al anunciante; `s` dice en qué superficie ocurrió. */
    fun enlace(superficie: String) = "$cta?s=$superficie"
}

data class Foto(val imagen: String?, val pie: String?, val credito: String)
data class Portada(val destacada: Noticia?, val titulares: List<Noticia>, val anuncio: Anuncio?)
data class Detalle(val noticia: Noticia, val cuerpoHtml: String, val galeria: List<Foto>, val anuncio: Anuncio?)

object Lector {
    private fun JSONObject.txt(k: String): String? =
        if (!has(k) || isNull(k)) null else optString(k).trim().ifEmpty { null }

    private fun https(u: String?): String? = when {
        u == null -> null
        u.startsWith("http://") -> "https://" + u.removePrefix("http://")
        u.startsWith("https://") -> u
        else -> null
    }

    fun noticia(j: JSONObject) = Noticia(
        id = j.getLong("id"),
        titulo = j.txt("titulo") ?: "",
        resumen = j.txt("resumen") ?: "",
        categoria = limpiaCategoria(j.txt("categoria")),
        ubicacion = j.txt("ubicacion"),
        publicadoAt = j.txt("publicado_at")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
        url = https(j.txt("url")),
        imagen = https(j.txt("imagen")),
        miniatura = https(j.txt("miniatura")),
        hd = j.optBoolean("imagen_hd"),
        credito = j.txt("credito") ?: "Xinhua",
        fotos = j.optInt("fotos", 1),
        lecturaMin = j.optInt("lectura_min", 1),
    )

    fun anuncio(j: JSONObject): Anuncio? {
        val cta = https(j.txt("cta_url")) ?: return null
        val marca = j.txt("marca") ?: return null
        return Anuncio(
            id = j.getLong("id"),
            marca = marca,
            titular = j.txt("titular") ?: j.txt("producto") ?: marca,
            // Sin etiqueta en la API se asume que es de muestra: nunca pasa por campaña contratada.
            etiqueta = j.txt("etiqueta") ?: "Ejemplo de pauta",
            imagen = https(j.txt("imagen")),
            cta = cta,
        )
    }

    private fun <T> JSONArray?.lista(f: (JSONObject) -> T?): List<T> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { i ->
            optJSONObject(i)?.let { o -> runCatching { f(o) }.getOrNull() }
        }

    fun feed(s: String): List<Item> = JSONObject(s).optJSONArray("items").lista {
        if (it.optString("tipo") == "anuncio") anuncio(it) else noticia(it)
    }

    fun portada(s: String): Portada = JSONObject(s).let { j ->
        Portada(
            destacada = j.optJSONObject("destacada")?.let(::noticia),
            titulares = j.optJSONArray("titulares").lista(::noticia),
            anuncio = j.optJSONObject("anuncio")?.let(::anuncio),
        )
    }

    fun detalle(s: String): Detalle = JSONObject(s).let { j ->
        Detalle(
            noticia = noticia(j),
            cuerpoHtml = j.txt("cuerpo_html") ?: "",
            galeria = j.optJSONArray("galeria").lista {
                Foto(https(it.txt("imagen")), it.txt("pie"), it.txt("credito") ?: "Xinhua")
            },
            anuncio = j.optJSONObject("anuncio")?.let(::anuncio),
        )
    }

    /** Algunas notas llegan con la sección entre comillas y con acentos sin decodificar ("Espectu00e1culos"). */
    fun limpiaCategoria(c: String?): String {
        if (c == null) return "Internacional"
        return c.trim('"', ' ').replace(Regex("""\\?u00([0-9a-fA-F]{2})""")) { it.groupValues[1].toInt(16).toChar().toString() }
    }
}
