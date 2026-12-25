package mx.com.informadorweb.mxnews.noticias

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import mx.com.informadorweb.mxnews.app
import mx.com.informadorweb.mxnews.datos.Anuncio
import mx.com.informadorweb.mxnews.datos.Item
import mx.com.informadorweb.mxnews.datos.Noticia
import mx.com.informadorweb.mxnews.datos.fechaLarga
import mx.com.informadorweb.mxnews.datos.saludo
import mx.com.informadorweb.mxnews.ui.Marino
import mx.com.informadorweb.mxnews.ui.Rojo
import mx.com.informadorweb.mxnews.ui.c
import mx.com.informadorweb.mxnews.ui.texto
import mx.com.informadorweb.mxnews.ui.titular
import java.time.ZonedDateTime

val SECCIONES = listOf("Internacional", "Ciencia", "Finanzas", "Deportes", "Nacional", "Viajes")
private const val VIGENCIA = 10 * 60_000L

/** La página a la izquierda del escritorio. `visible` es true cuando el usuario la tiene abierta. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenosUno(visible: Boolean, clima: String?, ahora: ZonedDateTime, abrir: (String) -> Unit) {
    val ctx = LocalContext.current
    val ambito = rememberCoroutineScope()
    val lista = rememberLazyListState()
    var items by remember { mutableStateOf(ctx.app.api.feedGuardado(24) ?: emptyList<Item>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var deCache by remember { mutableStateOf(false) }
    var cargando by remember { mutableStateOf(false) }
    var ultima by remember { mutableLongStateOf(0L) }

    suspend fun cargar() {
        if (cargando) return
        cargando = true
        try {
            val r = ctx.app.api.feed(24)
            items = r.datos; deCache = r.deCache; error = null
            if (!r.deCache) ultima = System.currentTimeMillis()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = mensajeError(e)
        } finally { cargando = false }
    }

    LaunchedEffect(Unit) { cargar() }
    LaunchedEffect(visible) {
        if (visible) {
            ctx.app.metricas.apertura("pantalla-1")
            if (System.currentTimeMillis() - ultima > VIGENCIA) cargar()
        }
    }

    PullToRefreshBox(cargando && visible && items.isNotEmpty(), { ambito.launch { cargar() } }, Modifier.fillMaxSize().background(c.fondo)) {
        LazyColumn(
            state = lista,
            contentPadding = PaddingValues(
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 10.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp,
            ),
        ) {
            item(key = "cabeza") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween, androidx.compose.ui.Alignment.CenterVertically) {
                        Marca(28.sp, c.marca); EnVivo(Rojo, activo = visible)
                    }
                    Text(saludo(ahora.hour), Modifier.padding(top = 14.dp), color = c.tinta, style = titular(31.sp, FontWeight.SemiBold))
                    Text(fechaLarga(ahora) + (clima?.let { "   $it" } ?: ""), Modifier.padding(top = 4.dp), color = c.gris, style = texto(14.sp))
                }
            }
            item(key = "secciones") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                    Arrangement.spacedBy(6.dp),
                ) {
                    SECCIONES.forEach { s ->
                        Text(
                            s,
                            Modifier.clip(CircleShape).background(c.papel).border(1.dp, c.linea, CircleShape).clickable { abrir("portal/$s") }
                                .padding(horizontal = 13.dp, vertical = 9.dp),
                            color = c.tinta, style = texto(13.sp, FontWeight.SemiBold),
                        )
                    }
                }
            }
            if (deCache) item(key = "cache") { SinConexion() }
            if (items.isEmpty()) {
                if (error != null) item(key = "error") { Aviso(error!!, Modifier.padding(12.dp), "Reintentar") { ambito.launch { cargar() } } }
                else items(3) {
                    Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().aspectRatio(1.25f).background(c.linea, RoundedCornerShape(22.dp)))
                }
            }
            itemsIndexed(items) { _, it ->
                Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
                    when (it) {
                        is Noticia -> TarjetaNota(it) { abrir("nota/${it.id}") }
                        is Anuncio -> TarjetaPauta(it, visible)
                    }
                }
            }
            if (items.isNotEmpty()) item(key = "pie") {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    Text(
                        "Ver todas las noticias en MX News",
                        Modifier.padding(top = 16.dp).fillMaxWidth().clip(CircleShape).background(Marino).clickable { abrir("portal") }.padding(14.dp),
                        color = Color.White, textAlign = TextAlign.Center, style = texto(14.sp, FontWeight.Bold),
                    )
                    Text(PIE, Modifier.padding(top = 18.dp), color = c.gris2, textAlign = TextAlign.Center, style = texto(11.5.sp, interlinea = 1.5f))
                }
            }
        }
        // Las notas pasan por debajo de la hora y de los botones del sistema sin encimarse.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(c.fondo.copy(alpha = .95f)))
        Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars).background(c.fondo.copy(alpha = .92f)))
    }
}

@Composable
private fun TarjetaNota(n: Noticia, alTocar: () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.papel).clickable(onClick = alTocar),
) {
    Foto(n.imagen, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp), Arrangement.spacedBy(6.dp)) {
        Antetitulo(n)
        Text(n.titulo, color = c.tinta, style = texto(18.sp, FontWeight.Bold), maxLines = 3, overflow = TextOverflow.Ellipsis)
        Meta(n)
    }
}

@Composable
private fun TarjetaPauta(a: Anuncio, visible: Boolean) {
    val ctx = LocalContext.current
    val forma = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().contarImpresion(a, "pantalla-1", visible).clip(forma).background(c.patro).border(1.dp, c.patroBorde, forma)
            .clickable { ctx.abrirWeb(a.enlace("pantalla-1")) },
    ) {
        Foto(a.imagen, a.marca, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp), Arrangement.spacedBy(6.dp)) {
            EtiquetaAnuncio(a)
            Text(a.titular, color = c.tinta, style = texto(18.sp, FontWeight.Bold))
            Text(a.marca, color = c.gris, style = texto(12.sp))
        }
    }
}
