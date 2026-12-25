package mx.com.informadorweb.mxnews

import mx.com.informadorweb.mxnews.lanzador.Elemento
import mx.com.informadorweb.mxnews.lanzador.Escritorio
import mx.com.informadorweb.mxnews.lanzador.Tipo
import mx.com.informadorweb.mxnews.lanzador.sinAcentos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EscritorioTest {
    private fun app(n: String) = Elemento(0, Tipo.APP, 0, 0, 0, destino = "com.$n/.Main", titulo = n)
    private fun widget(a: Int, h: Int) = Elemento(0, Tipo.WIDGET, 0, 0, 0, a, h, destino = "com.w/.W", widgetId = 7)
    private val base = Escritorio(listOf(Elemento(1, Tipo.RELOJ, 0, 0, 0, 4, 1)) + (0..3).map { app("a$it").copy(id = 2L + it, x = it, y = 5) })

    @Test fun elWidgetGrandeCabeEnElPrimerEscritorio() {
        val e = base.agregar(widget(4, 4))
        assertEquals(1, e.paginas)
        assertEquals(1, e.elementos.last().y)
    }

    @Test fun losDosWidgetsAbrenOtraPaginaSinEncimarse() {
        val e = base.agregar(widget(4, 4)).agregar(widget(4, 2))
        assertEquals(2, e.paginas)
        for (a in e.elementos) assertTrue(e.cabe(a.pagina, a.x, a.y, a.ancho, a.alto, a.id))
        assertEquals(e.elementos.size, e.elementos.map { it.id }.toSet().size)
    }

    @Test fun moverSoloSiCabe() {
        val e = base.agregar(widget(4, 2)); val w = e.elementos.last()
        assertEquals(3, e.mover(w.id, 0, 0, 3).elementos.last().y)
        assertEquals(e, e.mover(w.id, 0, 0, 4))
        assertEquals(e, e.mover(w.id, 0, 1, 2))
    }

    @Test fun otraPaginaYDeRegreso() {
        val e = base.moverAPagina(2, 1)
        assertEquals(2, e.paginas)
        val r = e.moverAPagina(2, 0)
        assertEquals(1, r.paginas)
        assertEquals(base.elementos.size, r.elementos.size)
    }

    @Test fun quitarCierraLaPaginaVacia() {
        val e = base.moverAPagina(2, 1).quitar(2)
        assertEquals(1, e.paginas); assertEquals(4, e.elementos.size)
    }

    @Test fun desinstalarLimpiaElEscritorioYElDock() {
        val e = base.agregarAlDock(app("a1")).depurar { p, _ -> p != "com.a1" }
        assertTrue(e.dock.isEmpty()); assertFalse(e.elementos.any { it.titulo == "a1" }); assertEquals(4, e.elementos.size)
    }

    @Test fun elDockTieneCuatroLugaresYNoRepite() {
        var e = Escritorio()
        listOf("a", "a", "b", "c", "d", "e").forEach { e = e.agregarAlDock(app(it)) }
        assertEquals(listOf("a", "b", "c", "d"), e.dock.map { it.titulo })
    }

    @Test fun seGuardaYSeLeeIgual() {
        val e = base.agregar(widget(4, 2)).agregarAlDock(app("ñandú")).agregar(Elemento(0, Tipo.ATAJO, 0, 0, 0, destino = "com.x", atajo = "id-1", titulo = "Atajo"))
        assertEquals(e, Escritorio.deJson(e.aJson()))
    }

    @Test fun celdasDeWidgets() {
        assertEquals(4 to 2, Escritorio.celdas(250, 110)); assertEquals(4 to 4, Escritorio.celdas(250, 250))
        assertEquals(1 to 1, Escritorio.celdas(40, 40)); assertEquals(4 to 6, Escritorio.celdas(900, 900)); assertEquals(3 to 1, Escritorio.celdas(40, 40, 3, 1))
    }

    @Test fun buscarSinAcentos() { assertEquals("camara", sinAcentos("Cámara")) }
}
