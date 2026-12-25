package mx.com.informadorweb.mxnews

import kotlinx.coroutines.runBlocking
import mx.com.informadorweb.mxnews.datos.Anuncio
import mx.com.informadorweb.mxnews.datos.Api
import mx.com.informadorweb.mxnews.datos.Lector
import mx.com.informadorweb.mxnews.datos.Noticia
import mx.com.informadorweb.mxnews.datos.Portada
import mx.com.informadorweb.mxnews.datos.bloques
import mx.com.informadorweb.mxnews.datos.hace
import mx.com.informadorweb.mxnews.datos.meta
import mx.com.informadorweb.mxnews.datos.saludo
import mx.com.informadorweb.mxnews.widget.Reparto
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant
import java.time.ZoneId

class DatosTest {
    @get:Rule val carpeta = TemporaryFolder()
    private val feed = javaClass.getResource("/feed.json")!!.readText()

    @Test fun leeElFeedYDescartaLoRoto() {
        val l = Lector.feed(feed)
        assertEquals(3, l.size)
        val n = l[0] as Noticia
        assertEquals("Ciencia", n.antetitulo)
        assertEquals("https://informadorweb.com.mx/1.png", n.miniatura)
        val m = l[1] as Noticia
        assertEquals("Cultura y Espectáculos", m.categoria)
        assertEquals("Perú", m.antetitulo)
        assertNull(m.imagen)
        assertEquals("Xinhua · 6 fotos", m.meta())
    }

    @Test fun elAnuncioConservaSuEtiquetaYCuentaElClicPorSuperficie() {
        val a = Lector.feed(feed)[2] as Anuncio
        assertEquals("Ejemplo de pauta", a.etiqueta)
        assertEquals("https://api.xinews.informadorweb.com.mx/v1/click/1?s=widget42", a.enlace("widget42"))
    }

    @Test fun unAnuncioSinEtiquetaNuncaPareceCampanaReal() {
        val a = Lector.feed(feed.replace("\"etiqueta\":\"Ejemplo de pauta\",", ""))[2] as Anuncio
        assertEquals("Ejemplo de pauta", a.etiqueta)
    }

    @Test fun tiempoTranscurrido() {
        val t = Instant.parse("2026-12-25T12:00:00Z").toEpochMilli(); val z = ZoneId.of("America/Mexico_City")
        assertEquals("ahora", hace(t, t, z))
        assertEquals("hace 5 min", hace(t - 5 * 60_000, t, z))
        assertEquals("hace 3 h", hace(t - 3 * 3_600_000, t, z))
        assertEquals("23 dic", hace(t - 48L * 3_600_000, t, z))
        assertEquals("", hace(null))
    }

    @Test fun saludos() {
        assertEquals("Buenos días", saludo(8)); assertEquals("Buenas tardes", saludo(13)); assertEquals("Buenas noches", saludo(21)); assertEquals("Buenas noches", saludo(2))
    }

    @Test fun cuerpoDeLaNota() {
        val b = bloques("""<p><strong>Entrada.</strong></p><h2 class="x">Subtítulo</h2><p>Texto con <a href="https://a.mx">liga</a> y <span>otra cosa</span>.</p><script>alert(1)</script><figure><img src="x"><figcaption>f</figcaption></figure><p>&nbsp;</p>""")
        assertEquals(3, b.size)
        assertEquals("<strong>Entrada.</strong>", b[0].html)
        assertTrue(b[1].esTitulo)
        assertTrue(b[2].html.contains("<a href=\"https://a.mx\">liga</a>"))
        assertFalse(b.any { it.html.contains("script") || it.html.contains("<span") })
        assertEquals(1, bloques("Texto suelto sin etiquetas").size)
        assertTrue(bloques("").isEmpty())
    }

    @Test fun sinRedMuestraLoGuardadoYUnaRespuestaRotaNoLoPisa() = runBlocking {
        val s = MockWebServer().apply { start() }
        val api = Api(carpeta.newFolder(), s.url("").toString().trimEnd('/'), OkHttpClient())
        s.enqueue(MockResponse().setBody(feed))
        assertFalse(api.feed(24).deCache)
        assertEquals("/v1/feed?limit=24", s.takeRequest().path)
        s.enqueue(MockResponse().setBody("<html>error del servidor</html>"))
        val roto = api.feed(24)
        assertTrue(roto.deCache); assertEquals(3, roto.datos.size)
        s.shutdown()
        val caido = api.feed(24)
        assertTrue(caido.deCache); assertEquals(3, caido.datos.size)
        assertEquals(3, api.feedGuardado(24)!!.size)
        try { api.feed(30, "Cultura y Espectáculos"); fail("sin copia guardada debe avisar el error") } catch (_: Exception) { }
    }

    @Test fun laSeccionViajaCodificada() = runBlocking {
        val s = MockWebServer().apply { start() }
        s.enqueue(MockResponse().setBody(feed))
        Api(carpeta.newFolder(), s.url("").toString().trimEnd('/'), OkHttpClient()).feed(30, "Cultura y Espectáculos")
        assertEquals("/v1/feed?limit=30&categoria=Cultura%20y%20Espect%C3%A1culos", s.takeRequest().path)
        s.shutdown()
    }

    @Test fun repartoDelWidgetGrande() {
        val l = Lector.feed(feed); val n = l[0] as Noticia; val a = l[2] as Anuncio
        val p = Portada(n, List(5) { n.copy(id = it.toLong()) }, a)
        assertEquals(4, Reparto.filas(p, 440).size)
        assertTrue(Reparto.filas(p, 440)[2] is Anuncio)
        assertTrue(Reparto.filas(p, 330).last() is Anuncio)
        assertTrue(Reparto.filas(p, 150).isEmpty())
        assertTrue(Reparto.conChips(480, 4)); assertFalse(Reparto.conChips(440, 4))
        assertEquals(3, Reparto.filas(p.copy(anuncio = null), 440).size)
    }
}
