package mx.com.informadorweb.mxnews.lanzador

import org.json.JSONArray
import org.json.JSONObject

enum class Tipo { RELOJ, APP, ATAJO, WIDGET }

/** Un elemento del escritorio: ocupa `ancho`×`alto` celdas desde la columna `x`, fila `y` de su página. */
data class Elemento(
    val id: Long, val tipo: Tipo, val pagina: Int, val x: Int, val y: Int, val ancho: Int = 1, val alto: Int = 1,
    /** Componente de la app o del widget; para atajos, el paquete que lo creó. */
    val destino: String = "",
    val usuario: Long = 0,
    val atajo: String = "",
    val titulo: String = "",
    val widgetId: Int = 0,
)

data class Escritorio(val elementos: List<Elemento> = emptyList(), val dock: List<Elemento> = emptyList()) {

    val paginas: Int get() = (elementos.maxOfOrNull { it.pagina } ?: 0) + 1
    private fun nuevoId() = ((elementos + dock).maxOfOrNull { it.id } ?: 0) + 1

    fun cabe(pagina: Int, x: Int, y: Int, ancho: Int, alto: Int, ignorar: Long = -1): Boolean =
        x >= 0 && y >= 0 && x + ancho <= COLUMNAS && y + alto <= FILAS && elementos.none { e ->
            e.id != ignorar && e.pagina == pagina &&
                x < e.x + e.ancho && e.x < x + ancho && y < e.y + e.alto && e.y < y + alto
        }

    /** Primer lugar libre desde `desde`; si no hay en ninguna página, abre una nueva. */
    fun hueco(ancho: Int, alto: Int, desde: Int = 0, ignorar: Long = -1): Triple<Int, Int, Int> {
        if (desde >= paginas) return Triple(paginas, 0, 0)
        for (p in (desde until paginas) + (0 until desde)) {
            for (y in 0..FILAS - alto) for (x in 0..COLUMNAS - ancho) if (cabe(p, x, y, ancho, alto, ignorar)) return Triple(p, x, y)
        }
        return Triple(paginas, 0, 0)
    }

    fun agregar(e: Elemento, desde: Int = 0): Escritorio {
        val a = e.ancho.coerceIn(1, COLUMNAS); val h = e.alto.coerceIn(1, FILAS)
        val (p, x, y) = hueco(a, h, desde)
        return copy(elementos = elementos + e.copy(id = nuevoId(), pagina = p, x = x, y = y, ancho = a, alto = h))
    }

    fun agregarAlDock(e: Elemento): Escritorio =
        if (dock.size >= COLUMNAS || dock.any { it.destino == e.destino && it.usuario == e.usuario }) this
        else copy(dock = dock + e.copy(id = nuevoId()))

    fun quitar(id: Long) = copy(elementos = elementos.filter { it.id != id }, dock = dock.filter { it.id != id }).compactar()

    fun mover(id: Long, pagina: Int, x: Int, y: Int): Escritorio {
        val e = elementos.find { it.id == id } ?: return this
        if (!cabe(pagina, x, y, e.ancho, e.alto, id)) return this
        return copy(elementos = elementos.map { if (it.id == id) it.copy(pagina = pagina, x = x, y = y) else it }).compactar()
    }

    fun moverAPagina(id: Long, pagina: Int): Escritorio {
        val e = elementos.find { it.id == id } ?: return this
        if (pagina < 0) return this
        val (p, x, y) = hueco(e.ancho, e.alto, pagina, id)
        return copy(elementos = elementos.map { if (it.id == id) it.copy(pagina = p, x = x, y = y) else it }).compactar()
    }

    /** Quita del escritorio lo que ya no está instalado. `vigente` recibe el paquete y el usuario. */
    fun depurar(vigente: (String, Long) -> Boolean): Escritorio {
        val ok = { e: Elemento -> e.tipo == Tipo.RELOJ || vigente(e.destino.substringBefore('/'), e.usuario) }
        return copy(elementos = elementos.filter(ok), dock = dock.filter(ok)).compactar()
    }

    /** Sin páginas vacías en medio. */
    private fun compactar(): Escritorio {
        val usadas = (elementos.map { it.pagina } + 0).distinct().sorted()
        return copy(elementos = elementos.map { it.copy(pagina = usadas.indexOf(it.pagina)) })
    }

    fun aJson(): String = JSONObject().put("version", 1).put("elementos", lista(elementos)).put("dock", lista(dock)).toString()

    private fun lista(l: List<Elemento>) = JSONArray().apply {
        l.forEach {
            put(
                JSONObject().put("id", it.id).put("tipo", it.tipo.name).put("pagina", it.pagina).put("x", it.x).put("y", it.y)
                    .put("ancho", it.ancho).put("alto", it.alto).put("destino", it.destino).put("usuario", it.usuario)
                    .put("atajo", it.atajo).put("titulo", it.titulo).put("widgetId", it.widgetId),
            )
        }
    }

    companion object {
        const val COLUMNAS = 4
        const val FILAS = 6

        fun deJson(s: String): Escritorio {
            val j = JSONObject(s)
            fun leer(k: String) = (j.optJSONArray(k) ?: JSONArray()).let { a ->
                (0 until a.length()).map { a.getJSONObject(it) }.map {
                    Elemento(
                        it.getLong("id"), Tipo.valueOf(it.getString("tipo")), it.getInt("pagina"), it.getInt("x"), it.getInt("y"),
                        it.getInt("ancho"), it.getInt("alto"), it.optString("destino"), it.optLong("usuario"), it.optString("atajo"),
                        it.optString("titulo"), it.optInt("widgetId"),
                    )
                }
            }
            return Escritorio(leer("elementos"), leer("dock"))
        }

        /** Celdas que pide un widget. Android recomienda n = (dp + 30) / 70; en una rejilla de 4 columnas las celdas son más altas que 70 dp. */
        fun celdas(anchoDp: Int, altoDp: Int, celdasAncho: Int = 0, celdasAlto: Int = 0): Pair<Int, Int> {
            val a = if (celdasAncho > 0) celdasAncho else (anchoDp + 30 + 69) / 70
            val h = if (celdasAlto > 0) celdasAlto else (altoDp + 30 + 69) / 70
            return a.coerceIn(1, COLUMNAS) to h.coerceIn(1, FILAS)
        }
    }
}
