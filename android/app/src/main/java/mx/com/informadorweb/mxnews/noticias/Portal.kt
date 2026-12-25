package mx.com.informadorweb.mxnews.noticias

import android.content.Context
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.compose.LifecycleStartEffect
import mx.com.informadorweb.mxnews.R
import mx.com.informadorweb.mxnews.app
import mx.com.informadorweb.mxnews.datos.Anuncio
import mx.com.informadorweb.mxnews.datos.ES_MX
import mx.com.informadorweb.mxnews.datos.Item
import mx.com.informadorweb.mxnews.datos.Noticia
import mx.com.informadorweb.mxnews.ui.Marino
import mx.com.informadorweb.mxnews.ui.Rojo
import mx.com.informadorweb.mxnews.ui.c
import mx.com.informadorweb.mxnews.ui.texto
import mx.com.informadorweb.mxnews.ui.titular

private val PESTANAS = listOf("Portada", "Internacional", "Finanzas", "Ciencia", "Deportes", "Cultura y Espectáculos", "Nacional", "Viajes")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Portal(categoria: String?, esInicio: Boolean, abrir: (String) -> Unit, activarInicio: () -> Unit, agregarWidget: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val limite = if (categoria == null) 40 else 30
    var items by remember(categoria) { mutableStateOf(ctx.app.api.feedGuardado(limite, categoria)) }
    var error by remember(categoria) { mutableStateOf<String?>(null) }
    var deCache by remember(categoria) { mutableStateOf(false) }
    var cargando by remember(categoria) { mutableStateOf(true) }
    var intento by remember { mutableIntStateOf(0) }
    var pegajosoCerrado by rememberSaveable { mutableStateOf(false) }
    val prefs = remember { ctx.getSharedPreferences("mxnews", Context.MODE_PRIVATE) }
    var ocultarGuia by remember { mutableStateOf(prefs.getBoolean("guia_oculta", false)) }

    LaunchedEffect(categoria, intento) {
        cargando = true
        try {
            val r = ctx.app.api.feed(limite, categoria)
            items = r.datos; deCache = r.deCache; error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { error = mensajeError(e) }
        cargando = false
    }
    LaunchedEffect(Unit) { ctx.app.metricas.apertura("portal") }

    val notas = items.orEmpty().filterIsInstance<Noticia>()
    val anuncios = items.orEmpty().filterIsInstance<Anuncio>()
    val abrirNota = { n: Noticia -> abrir("nota/${n.id}") }

    Column(Modifier.fillMaxSize().background(c.fondo)) {
        Cabecera(categoria ?: "Portada", abrir, activarInicio, agregarWidget)
        Box(Modifier.weight(1f)) {
            PullToRefreshBox(cargando && items != null, { intento++ }, Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp)) {
                    if (deCache) item { SinConexion() }
                    if (categoria == null && !esInicio && !ocultarGuia) item {
                        Guia(activarInicio) { ocultarGuia = true; prefs.edit().putBoolean("guia_oculta", true).apply() }
                    }
                    when {
                        notas.isNotEmpty() -> contenido(notas, anuncios, abrirNota)
                        error != null -> item { Aviso(error!!, Modifier.padding(14.dp), "Reintentar") { intento++ } }
                        cargando -> items(4) { i ->
                            Box(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp).fillMaxWidth().height(if (i == 0) 240.dp else 90.dp).background(c.linea, RoundedCornerShape(14.dp)))
                        }
                        else -> item { Aviso("Aún no hay notas con foto en esta sección.", Modifier.padding(14.dp)) }
                    }
                }
            }
            val fijo = anuncios.lastOrNull()
            if (!pegajosoCerrado && fijo != null) AnuncioFijo(fijo, Modifier.align(Alignment.BottomCenter)) { pegajosoCerrado = true }
        }
    }
}

@Composable
private fun Cabecera(activa: String, abrir: (String) -> Unit, activarInicio: () -> Unit, agregarWidget: (Boolean) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) { onStopOrDispose { menu = false } } // al volver a la app el menú no sigue abierto encima
    Column(Modifier.fillMaxWidth().background(Marino).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Marca(25.sp, Color.White, Modifier.weight(1f))
            EnVivo(Color.White, Color(0xFFFF4D57))
            Box {
                Icon(painterResource(R.drawable.ic_menu), "Más opciones", Modifier.clip(CircleShape).clickable { menu = true }.padding(12.dp).size(24.dp), tint = Color.White)
                DropdownMenu(menu, { menu = false }, containerColor = c.papel) {
                    listOf<Pair<String, () -> Unit>>(
                        "Activar pantalla menos uno" to activarInicio,
                        "Agregar widget 4×2" to { agregarWidget(false) },
                        "Agregar widget 4×4" to { agregarWidget(true) },
                    ).forEach { (t, f) -> DropdownMenuItem({ Text(t, color = c.tinta, style = texto(16.sp)) }, { menu = false; f() }) }
                }
            }
        }
        val rollo = rememberScrollState()
        Row(Modifier.fillMaxWidth().horizontalScroll(rollo).padding(horizontal = 8.dp)) {
            PESTANAS.forEach { p ->
                val on = p == activa
                Text(
                    p,
                    Modifier.clickable { abrir(if (p == "Portada") "portal" else "portal/$p") }
                        .drawBehind { if (on) drawRect(Rojo, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) }
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    color = if (on) Color.White else Color.White.copy(alpha = .72f), style = texto(14.sp, FontWeight.SemiBold),
                )
            }
        }
    }
}

@Composable
private fun Guia(activar: () -> Unit, cerrar: () -> Unit) = Column(
    Modifier.padding(14.dp).fillMaxWidth().background(c.papel, RoundedCornerShape(14.dp)).border(1.dp, c.linea, RoundedCornerShape(14.dp)).padding(16.dp),
    Arrangement.spacedBy(10.dp),
) {
    Text("Activa la pantalla menos uno", color = c.tinta, style = titular(23.sp))
    Text(
        "Pon MX News como pantalla de inicio. Tus apps siguen ahí y, al deslizar a la derecha, aparecen las noticias. Puedes regresar a tu pantalla anterior cuando quieras.",
        color = c.gris, style = texto(14.5.sp, interlinea = 1.4f),
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Boton("Activar", activar, fondo = Rojo)
        Text("Ahora no", Modifier.clip(CircleShape).clickable(onClick = cerrar).padding(horizontal = 16.dp, vertical = 12.dp), color = c.tinta, style = texto(14.5.sp, FontWeight.Bold))
    }
}

@Composable
private fun TituloSeccion(t: String) = Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Box(Modifier.size(4.dp, 18.dp).background(Rojo, RoundedCornerShape(2.dp)))
    Text(t.uppercase(ES_MX), color = c.tinta, style = titular(21.sp))
}

private fun LazyListScope.contenido(notas: List<Noticia>, anuncios: List<Anuncio>, abrir: (Noticia) -> Unit) {
    item(key = "franja") {
        Row(Modifier.fillMaxWidth().background(Rojo).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text("ÚLTIMA HORA", Modifier.border(1.dp, Color.White.copy(alpha = .6f), RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, style = texto(11.sp, FontWeight.Bold))
            Text(
                notas.take(5).joinToString("  •  ") { it.titulo }, Modifier.weight(1f).then(if (sinAnimaciones()) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE, velocity = 45.dp)),
                color = Color.White, style = texto(13.5.sp, FontWeight.SemiBold), maxLines = 1,
            )
        }
    }
    item(key = "principal") {
        val n = notas[0]
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 18.dp).clip(RoundedCornerShape(14.dp)).background(c.papel).clickable { abrir(n) }) {
            Foto(n.imagen, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp), Arrangement.spacedBy(6.dp)) {
                Antetitulo(n)
                Text(n.titulo, color = c.tinta, style = titular(25.sp))
                if (n.resumen.isNotEmpty()) Text(n.resumen, color = c.gris, style = texto(14.5.sp, interlinea = 1.4f), maxLines = 5, overflow = TextOverflow.Ellipsis)
                Meta(n)
            }
        }
    }
    val duo = notas.drop(1).take(2)
    if (duo.isNotEmpty()) item(key = "duo") {
        Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp), Arrangement.spacedBy(10.dp)) {
            duo.forEach { TarjetaVertical(it, Modifier.weight(1f), 4f / 3f, 3, abrir) }
            if (duo.size == 1) Box(Modifier.weight(1f))
        }
    }
    anuncios.firstOrNull()?.let { a -> item(key = "anuncio-1") { TarjetaAnuncio(a, "portal-1", Modifier.padding(start = 14.dp, end = 14.dp, top = 18.dp)) } }
    val resto = notas.drop(3)
    val recientes = resto.take(6)
    if (recientes.isNotEmpty()) item(key = "recientes") {
        TituloSeccion("Lo más reciente")
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(recientes, key = { it.id }) { TarjetaVertical(it, Modifier.width(270.dp), 1.6f, 2, abrir) }
        }
    }
    val top = resto.drop(6).take(5)
    if (top.isNotEmpty()) item(key = "top") {
        TituloSeccion("Más titulares")
        Column(Modifier.padding(horizontal = 14.dp).clip(RoundedCornerShape(14.dp)).background(c.papel)) {
            top.forEachIndexed { i, n ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.linea))
                Row(Modifier.fillMaxWidth().clickable { abrir(n) }.padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(18.dp), color = Rojo, style = titular(28.sp, interlinea = 1f))
                    Text(n.titulo, color = c.tinta, style = texto(15.sp, FontWeight.SemiBold))
                }
            }
        }
    }
    val lista = resto.drop(11)
    if (lista.isNotEmpty()) {
        item(key = "mas") { TituloSeccion("Más noticias") }
        val mezcla = ArrayList<Item>()
        var k = 1
        lista.forEachIndexed { i, n ->
            mezcla.add(n)
            if ((i + 1) % 5 == 0) anuncios.getOrNull(k++)?.let(mezcla::add)
        }
        items(mezcla) {
            Box(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
                when (it) {
                    is Noticia -> NotaChica(it, abrir)
                    is Anuncio -> TarjetaAnuncio(it, "portal-lista")
                }
            }
        }
    }
    item(key = "pie") { Text(PIE, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp), color = c.gris2, textAlign = TextAlign.Center, style = texto(11.5.sp, interlinea = 1.5f)) }
}

@Composable
private fun TarjetaVertical(n: Noticia, modifier: Modifier, razon: Float, lineas: Int, abrir: (Noticia) -> Unit) = Column(
    modifier.clip(RoundedCornerShape(14.dp)).background(c.papel).clickable { abrir(n) },
) {
    Foto(n.miniatura ?: n.imagen, null, Modifier.fillMaxWidth().aspectRatio(razon))
    Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp), Arrangement.spacedBy(4.dp)) {
        Antetitulo(n)
        Text(n.titulo, color = c.tinta, style = texto(14.sp, FontWeight.Bold), minLines = lineas, maxLines = lineas, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AnuncioFijo(a: Anuncio, modifier: Modifier, cerrar: () -> Unit) {
    val ctx = LocalContext.current
    Column(modifier.fillMaxWidth().contarImpresion(a, "portal-sticky").background(c.papel)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.linea))
        Row(
            Modifier.fillMaxWidth().clickable { ctx.abrirWeb(a.enlace("portal-sticky")) }.navigationBarsPadding().padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Foto(a.imagen, a.marca, Modifier.size(76.dp, 44.dp).clip(RoundedCornerShape(6.dp)))
            Column(Modifier.weight(1f)) {
                EtiquetaAnuncio(a)
                Text("${a.marca} · ${a.titular}", color = c.tinta, style = texto(13.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(painterResource(R.drawable.ic_cerrar), "Cerrar anuncio", Modifier.clip(CircleShape).clickable(onClick = cerrar).padding(14.dp).size(20.dp), tint = c.gris)
        }
    }
}
