package mx.com.informadorweb.mxnews.datos

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

val ES_MX: Locale = Locale("es", "MX")

fun hace(publicado: Long?, ahora: Long = System.currentTimeMillis(), zona: ZoneId = ZoneId.systemDefault()): String {
    if (publicado == null) return ""
    val m = ((ahora - publicado) / 60000.0).roundToLong()
    if (m < 1) return "ahora"
    if (m < 60) return "hace $m min"
    val h = (m / 60.0).roundToLong()
    if (h < 24) return "hace $h h"
    return DateTimeFormatter.ofPattern("d MMM", ES_MX).format(Instant.ofEpochMilli(publicado).atZone(zona)).replace(".", "")
}

fun saludo(hora: Int) = when {
    hora < 5 -> "Buenas noches"
    hora < 12 -> "Buenos días"
    hora < 19 -> "Buenas tardes"
    else -> "Buenas noches"
}

fun fechaLarga(t: ZonedDateTime): String = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", ES_MX).format(t)

fun Noticia.meta(): String = listOf(
    "Xinhua",
    hace(publicadoAt),
    if (fotos > 1) "$fotos fotos" else "$lecturaMin min",
).filter { it.isNotEmpty() }.joinToString(" · ")

data class Bloque(val esTitulo: Boolean, val html: String)

private val DESCARTAR = Regex("""(?is)<(script|style|iframe|figure|form|svg)\b.*?</\1>|<!--.*?-->|<img\b[^>]*>""")
private val BLOQUE = Regex("""(?is)<(p|h[1-6]|li|blockquote)\b[^>]*>(.*?)</\1>""")
private val ETIQUETA_AJENA = Regex("""(?is)</?(?!(?:b|strong|i|em|a)\b)[a-z][^>]*>""")

/** Parte el cuerpo de la nota en párrafos y subtítulos, y deja solo negritas, cursivas y enlaces. */
fun bloques(html: String): List<Bloque> {
    val limpio = html.replace(DESCARTAR, "")
    val lista = BLOQUE.findAll(limpio).map {
        Bloque(it.groupValues[1].startsWith("h", ignoreCase = true), it.groupValues[2].replace(ETIQUETA_AJENA, " ").trim())
    }.filter { it.html.replace("&nbsp;", " ").isNotBlank() }.toList()
    if (lista.isNotEmpty()) return lista
    return limpio.split(Regex("""\n\s*\n|(?i)<br\s*/?>\s*(?:<br\s*/?>)+"""))
        .map { it.replace(ETIQUETA_AJENA, " ").trim() }.filter { it.isNotEmpty() }.map { Bloque(false, it) }
}
